package com.cloudy.music.ui

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloudy.music.BuildConfig
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.Player
import com.cloudy.music.UI
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 主力版专属的「液态玻璃」表面（参考 Apple iOS 26 Liquid Glass 与其开源复刻的思路）：
 *  - 静态玻璃（flowing=false）：半透明白霜玻璃体 + 左上柔光；AGSL RuntimeShader（API 33+）按圆角矩形
 *    SDF 法线计算镜面边缘光（左上最亮、右下弱反射）、指数衰减的折射内晕，以及 R/G/B 三通道带宽略异的轻微色散；
 *    API 31/32 用渐变描边近似。
 *  - 流动玻璃（flowing=true，迷你播放器 / 竖屏封面边框）：玻璃的**边框轮廓本身变成水**——沿圆角矩形
 *    外围采样并叠加多组行波位移，轮廓像水面一样起伏成波形；波幅与波峰包络由播放节拍能量驱动，
 *    相位随帧时间推进。暂停 / 动效关时波幅归零，轮廓回到静态圆角矩形。
 *    AGSL 只用于静态玻璃；流动玻璃用 Compose Path 逐帧重画波形轮廓（任何 API 级别都相同）。
 *  - 可在 设置 → 外观与动效 → 高级液态玻璃 开关；关闭后走经典渐变玻璃。
 * 兼容版（BuildConfig.APPLICATION_ID 不同）完全没有这个效果。
 */
object LiquidGlass {
    /** 是否为主力版（拥有高级液态玻璃能力）。 */
    val supported: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music"
    /** 当前是否启用高级液态玻璃（受设置开关控制）。 */
    val enabled: Boolean get() = supported && UI.liquidGlass
}

/** 全局的液态流动相位 / 能量（只由 [LiquidGlassFlowDriver] 一处更新，绘制阶段读取）。 */
object LiquidGlassFlow {
    var timeSec by mutableFloatStateOf(0f)
    var energy by mutableFloatStateOf(0f)
}

/**
 * 播放时驱动液态玻璃的流动：在 CloudyApp 根部调用一次即可。
 *  - 播放中：按播放位置生成 116BPM 的节拍包络 + 慢呼吸波作为能量（波幅），帧时间推进流动相位；
 *  - 暂停 / 切歌空档：能量平滑衰减到 0 后停止循环，水面回到平静；
 *  - 动效关闭或高级液态玻璃被关：立即归零。
 */
@Composable
fun LiquidGlassFlowDriver() {
    if (!LiquidGlass.supported) return
    val enabled = LiquidGlass.enabled
    val playing = Player.playing
    val motion = UI.motion
    LaunchedEffect(enabled, playing, motion) {
        if (!enabled || motion == MotionLevel.OFF) {
            LiquidGlassFlow.energy = 0f
            return@LaunchedEffect
        }
        var lastNs = 0L
        var e = LiquidGlassFlow.energy
        while (isActive && (playing || e > 0.012f)) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 0f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = ns
                LiquidGlassFlow.timeSec += dt
                val target = if (playing && Player.current != null) {
                    val posSec = Player.positionNow().coerceAtLeast(0L) / 1000f
                    val beat = (0.5f + 0.5f * sin(posSec * (116f / 60f) * 2f * PI.toFloat())).let { it * it * it }
                    val breathe = 0.5f + 0.5f * sin(posSec * 1.7f + LiquidGlassFlow.timeSec * 0.6f)
                    0.34f + 0.52f * beat + 0.14f * breathe
                } else 0f
                e += (target - e) * (1f - exp(-dt * 10f))
                LiquidGlassFlow.energy = e.coerceIn(0f, 1f)
            }
        }
        LiquidGlassFlow.energy = 0f
    }
}

private const val GLASS_AGSL = """
uniform float2 size;
uniform float radius;
uniform float rimWidth;
uniform float2 lightDir;
uniform float3 highlightColor;
uniform float intensity;
uniform float dispersion;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 gradRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    float2 m = max(q, 0.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return sign(p) * normalize(m);
    }
    if (q.x > q.y) {
        return float2(sign(p.x), 0.0);
    }
    return float2(0.0, sign(p.y));
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - size * 0.5;
    float2 halfSize = size * 0.5;
    float sd = sdRoundRect(p, halfSize, radius);
    float d = max(-sd, 0.0);
    float2 n = gradRoundRect(p, halfSize, radius);
    float ndl = dot(n, lightDir);
    float spec = smoothstep(0.0, 0.65, ndl);
    float opp = smoothstep(0.0, 0.9, -ndl);

    // 边缘折射带：越靠边越亮；三通道带宽略有差异 → 轻微色散
    float rimR = 1.0 - smoothstep(0.0, rimWidth * (1.0 + 0.35 * dispersion), d);
    float rimG = 1.0 - smoothstep(0.0, rimWidth, d);
    float rimB = 1.0 - smoothstep(0.0, rimWidth * (1.0 - 0.30 * dispersion), d);

    // 内壁折射内晕：指数衰减的柔光，受光侧更明显
    float glow = exp(-d / max(rimWidth * 5.0, 0.001)) * (0.25 + 0.75 * spec);

    float aR = rimR * (0.06 + 0.60 * spec + 0.08 * opp) + glow * 0.045;
    float aG = rimG * (0.08 + 0.90 * spec + 0.13 * opp) + glow * 0.060;
    float aB = rimB * (0.10 + 1.05 * spec + 0.18 * opp) + glow * 0.075;

    float3 ca = float3(aR, aG, aB) * intensity;
    float a = max(ca.r, max(ca.g, ca.b));
    if (a < 0.002) {
        return half4(0.0);
    }
    // 预乘输出：通道比例差异让边缘带出很淡的折光色
    return half4(highlightColor * ca, a);
}
"""

/**
 * 流动玻璃：边框轮廓像水一样起伏。
 * 沿圆角矩形外围按固定步长采样，每一点沿外法线方向叠加多组行波位移（三组不同波长/速度/方向的正弦波，
 * 再乘一个沿边缘缓慢移动的包络，让波形有“涌起—落下”的水流感）；位移幅度 = 能量 × 振幅，能量来自节拍。
 * 波峰最多向外鼓出约 2.6dp，外围预留 3.2dp 的波动空间，再由外层 clip(shape) 裁掉溢出，不会画出控件范围。
 */
private fun DrawScope.drawFlowingGlass(
    w: Float, h: Float, radius: Float, rimPx: Float,
    fillColors: List<Color>, sheenColors: List<Color>,
    dark: Boolean, intensity: Float, time: Float, energy: Float,
) {
    val pad = 3.2.dp.toPx()
    val rc = (radius - pad).coerceAtLeast(0f)
    val left = pad
    val top = pad
    val right = w - pad
    val bottom = h - pad
    if (right - left < 2f || bottom - top < 2f) return
    val x0 = left + rc
    val x1 = right - rc
    val y0 = top + rc
    val y1 = bottom - rc
    val straightH = (x1 - x0).coerceAtLeast(0f) // 上/下直边长度
    val straightV = (y1 - y0).coerceAtLeast(0f) // 左/右直边长度
    val halfPi = PI.toFloat() / 2f
    val arc = rc * halfPi
    val perimeter = 2f * straightH + 2f * straightV + 4f * arc
    if (perimeter <= 1f) return

    val e = energy.coerceIn(0f, 1f)
    val amp = 2.6.dp.toPx() * e
    val lambda1 = 44.dp.toPx()
    val lambda2 = 25.dp.toPx()
    val lambda3 = 16.dp.toPx()
    val k1 = 2f * PI.toFloat() / lambda1
    val k2 = 2f * PI.toFloat() / lambda2
    val k3 = 2f * PI.toFloat() / lambda3
    val envK = 2f * PI.toFloat() / (perimeter / 2.6f)

    val samples = (perimeter / 2.5.dp.toPx()).toInt().coerceIn(96, 420)
    val path = Path()
    for (i in 0 until samples) {
        val s0 = i.toFloat() / samples * perimeter
        var s = s0
        var px: Float
        var py: Float
        var nx: Float
        var ny: Float
        // 顺时针：上直边 → 右上圆角 → 右直边 → 右下圆角 → 下直边 → 左下圆角 → 左直边 → 左上圆角
        if (s < straightH) {
            px = x0 + s; py = top; nx = 0f; ny = -1f
        } else {
            s -= straightH
            if (s < arc) {
                val a = -halfPi + s / rc
                px = x1 + cos(a) * rc; py = y0 + sin(a) * rc; nx = cos(a); ny = sin(a)
            } else {
                s -= arc
                if (s < straightV) {
                    px = right; py = y0 + s; nx = 1f; ny = 0f
                } else {
                    s -= straightV
                    if (s < arc) {
                        val a = s / rc
                        px = x1 + cos(a) * rc; py = y1 + sin(a) * rc; nx = cos(a); ny = sin(a)
                    } else {
                        s -= arc
                        if (s < straightH) {
                            px = x1 - s; py = bottom; nx = 0f; ny = 1f
                        } else {
                            s -= straightH
                            if (s < arc) {
                                val a = halfPi + s / rc
                                px = x0 + cos(a) * rc; py = y1 + sin(a) * rc; nx = cos(a); ny = sin(a)
                            } else {
                                s -= arc
                                if (s < straightV) {
                                    px = left; py = y1 - s; nx = -1f; ny = 0f
                                } else {
                                    s -= straightV
                                    val a = PI.toFloat() + (s / rc).coerceAtMost(halfPi)
                                    px = x0 + cos(a) * rc; py = y0 + sin(a) * rc; nx = cos(a); ny = sin(a)
                                }
                            }
                        }
                    }
                }
            }
        }
        var fx = px
        var fy = py
        if (e > 0.001f) {
            // 三组沿边缘行进的波：一前一后、波长不同，叠加出水面起伏
            val wave = 0.52f * sin(k1 * s0 - 2.7f * time) +
                0.30f * sin(k2 * s0 + 3.5f * time + 1.1f) +
                0.18f * sin(k3 * s0 - 4.8f * time + 2.3f)
            // 包络：沿边缘缓慢移动的“浪峰”和“浪谷”，不是均匀抖动
            val env = 0.60f + 0.40f * sin(envK * s0 + time * 1.6f)
            val disp = amp * wave * env
            fx += nx * disp
            fy += ny * disp
        }
        if (i == 0) path.moveTo(fx, fy) else path.lineTo(fx, fy)
    }
    path.close()

    // 玻璃体（跟随水波轮廓）：白霜渐变 + 左上柔光
    drawPath(path, brush = Brush.verticalGradient(fillColors, startY = 0f, endY = h))
    drawPath(
        path,
        brush = Brush.radialGradient(sheenColors, center = Offset(w * 0.18f, h * 0.02f), radius = w * 0.9f),
    )
    // 水体边缘：冷色内晕（播放时更亮，像水贴着玻壁的光）
    val tint = if (dark) Color(0xFFE6F5FF) else Color(0xFFB9D6FF)
    drawPath(
        path,
        brush = Brush.linearGradient(
            listOf(
                tint.copy(alpha = (0.24f + 0.22f * e) * intensity),
                Color.Transparent,
                tint.copy(alpha = 0.05f * intensity + 0.10f * e),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        style = Stroke(rimPx * 2.6f),
    )
    // 外圈发丝高光边：左上亮、右下弱
    drawPath(
        path,
        brush = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = (if (dark) 0.72f else 0.85f) * intensity),
                Color.White.copy(alpha = 0.12f * intensity),
                Color.White.copy(alpha = 0.36f * intensity),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        style = Stroke(rimPx),
    )
    // 水光：播放时沿波峰游走的冷白反光（贴着轮廓走，只描边、不碰玻璃内部）
    if (e > 0.01f) {
        val ang = time * 1.25f
        val cx = w / 2f
        val cy = h / 2f
        val rr = hypot(cx.toDouble(), cy.toDouble()).toFloat()
        val dx = cos(ang) * rr
        val dy = sin(ang) * rr
        drawPath(
            path,
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0xFFD9F2FF).copy(alpha = 0.62f * e * intensity.coerceAtMost(1.2f)), Color.Transparent),
                start = Offset(cx - dx, cy - dy),
                end = Offset(cx + dx, cy + dy),
            ),
            style = Stroke(rimPx * 1.7f),
        )
    }
}

/**
 * 给卡片套上主力版液态玻璃表面（自带 clip / 底色 / 边缘光）。
 * @param corner 圆角
 * @param intensity 高光强度
 * @param rim 边缘光宽度
 * @param flowing 是否在播放时让边缘轮廓像水一样起伏成波形（迷你播放器、竖屏详情页封面边框使用）
 */
@SuppressLint("NewApi")
@Composable
fun Modifier.liquidGlass(
    corner: Dp = Corners.pane.dp,
    intensity: Float = 1f,
    rim: Dp = 1.4.dp,
    flowing: Boolean = false,
): Modifier {
    if (!LiquidGlass.enabled) return this
    val p = LocalCloudyPalette.current
    val dark = p.dark
    val shape = RoundedCornerShape(corner)

    // 玻璃体：上亮下略沉的通透白霜（深色主题下是低透明度白，浅色主题下是高透明度白）
    val fillColors = if (dark) listOf(
        Color(0x40FFFFFF), Color(0x16FFFFFF), Color(0x12FFFFFF), Color(0x2BFFFFFF),
    ) else listOf(
        Color(0xF5FFFFFF), Color(0xDBFFFFFF), Color(0xE3FFFFFF), Color(0xF2FFFFFF),
    )
    // 左上角柔光
    val sheenColors = if (dark) listOf(
        Color(0x2EFFFFFF), Color(0x0AFFFFFF), Color(0x00FFFFFF),
    ) else listOf(
        Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0x00FFFFFF),
    )

    if (flowing) {
        // 流动玻璃：逐帧重画波形轮廓（绘制阶段读 LiquidGlassFlow 状态，不触发重组）
        return this
            .clip(shape)
            .drawBehind {
                drawFlowingGlass(
                    w = size.width, h = size.height, radius = corner.toPx(), rimPx = rim.toPx(),
                    fillColors = fillColors, sheenColors = sheenColors, dark = dark,
                    intensity = intensity,
                    time = LiquidGlassFlow.timeSec, energy = LiquidGlassFlow.energy,
                )
            }
    }

    // —— 静态玻璃：白霜底 + AGSL 镜面边缘光（API 33+），API 31/32 用渐变描边近似 ——
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(GLASS_AGSL) }
                .onFailure { android.util.Log.w("CloudyGlass", "AGSL compile failed: ${it.message}") }
                .getOrNull()
        } else null
    }
    val shaderBrush = remember(shader) { shader?.let { ShaderBrush(it) } }
    val rimLevel = if (dark) 1f else 0.85f

    return this
        .clip(shape)
        .drawBehind {
            val r = corner.toPx()
            drawRoundRect(
                brush = Brush.verticalGradient(fillColors),
                cornerRadius = CornerRadius(r, r),
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    sheenColors,
                    center = Offset(size.width * 0.18f, size.height * 0.02f),
                    radius = size.width * 0.9f,
                ),
                cornerRadius = CornerRadius(r, r),
            )
        }
        .drawWithContent {
            drawContent()
            val r = corner.toPx()
            val rw = rim.toPx()
            val w = size.width
            val h = size.height
            val sb = shaderBrush
            if (shader != null && sb != null) {
                runCatching {
                    shader.setFloatUniform("size", w, h)
                    shader.setFloatUniform("radius", r)
                    shader.setFloatUniform("rimWidth", rw * 1.35f)
                    shader.setFloatUniform("lightDir", -0.45f, -0.89f)
                    shader.setFloatUniform("highlightColor", rimLevel, rimLevel, rimLevel)
                    shader.setFloatUniform("intensity", 0.95f * intensity)
                    shader.setFloatUniform("dispersion", 0.9f)
                    drawRect(brush = sb, size = size)
                }
            } else {
                // API 31/32 回退：用渐变描边近似边缘受光与内晕
                val tint = if (dark) Color.White else Color(0xFFC4DBFF)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(tint.copy(alpha = 0.30f * intensity), Color.Transparent, tint.copy(alpha = 0.05f * intensity)),
                        start = Offset(0f, 0f),
                        end = Offset(w * 0.55f, h * 0.7f),
                    ),
                    topLeft = Offset(rw * 1.3f, rw * 1.3f),
                    size = Size((w - rw * 2.6f).coerceAtLeast(0f), (h - rw * 2.6f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((r - rw * 1.3f).coerceAtLeast(0f), (r - rw * 1.3f).coerceAtLeast(0f)),
                    style = Stroke(rw * 2.2f),
                )
            }
            // 外圈发丝高光边：左上亮、右下弱
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (dark) 0.70f else 0.85f) * intensity * rimLevel.coerceAtMost(1f)),
                        Color.White.copy(alpha = 0.10f * intensity),
                        Color.White.copy(alpha = 0.34f * intensity * rimLevel.coerceAtMost(1f)),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                topLeft = Offset(rw / 2f, rw / 2f),
                size = Size((w - rw).coerceAtLeast(0f), (h - rw).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((r - rw / 2f).coerceAtLeast(0f), (r - rw / 2f).coerceAtLeast(0f)),
                style = Stroke(rw),
            )
        }
}

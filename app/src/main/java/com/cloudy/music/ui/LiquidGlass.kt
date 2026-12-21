package com.cloudy.music.ui

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import kotlin.math.exp
import kotlin.math.sin

/**
 * 主力版专属的「液态玻璃」表面（参考 Apple iOS 26 Liquid Glass 与其开源复刻的思路）：
 *  - 半透明着色玻璃体：自上而下的白霜渐变 + 左上柔光（sheen）
 *  - 镜面边缘光：AGSL RuntimeShader（API 33+）按圆角矩形 SDF 法线计算受光，
 *    左上最亮、右下有一圈较弱的反射光；内壁有一层指数衰减的折射内晕
 *  - 边缘色散：R/G/B 三通道的折射带宽略有不同，边缘出现很淡的彩色折光
 *  - API 31/32 用渐变描边近似同一套边缘光
 *  - 可在 设置 → 外观与动效 → 高级液态玻璃 开关；关闭后走经典渐变玻璃
 * 兼容版（BuildConfig.APPLICATION_ID 不同）完全没有这个效果。
 *
 * 「随音律律动」不再扭曲玻璃边框（v2.1.20 的整圈水波边框已废弃）：改为只在迷你播放器上边界的
 * 中间一小段绘制波形图 [MiniWaveEdge]，玻璃本身保持干净、通透的静态质感。
 */
object LiquidGlass {
    /** 是否为主力版（拥有高级液态玻璃能力）。 */
    val supported: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music"
    /** 当前是否启用高级液态玻璃（受设置开关控制）。 */
    val enabled: Boolean get() = supported && UI.liquidGlass
}

/** 全局的律动相位 / 能量（只由 [LiquidGlassFlowDriver] 一处更新，绘制阶段读取）。 */
object LiquidGlassFlow {
    var timeSec by mutableFloatStateOf(0f)
    var energy by mutableFloatStateOf(0f)
}

/**
 * 播放时驱动律动的能量：在 CloudyApp 根部调用一次即可。
 *  - 播放中：按播放位置生成 116BPM 的节拍包络 + 慢呼吸波作为能量（波形振幅），帧时间推进流动相位；
 *  - 暂停 / 切歌空档：能量平滑衰减到 0 后停止循环，波形回到平直并淡出；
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

/**
 * 迷你播放器上边界中间一小段的水波律动（波形图）。
 * 参考 GitHub 上音频可视化（Andbal23/dynamic-music-pill 的 Waveform 可视化、evan-moon/simple-waveform-visualizer
 * 的 Canvas 波形渲染）的通用做法：只取一条居中的波形带，两端用包络收束为 0，能量驱动振幅。
 *  - 只占顶部约 44% 宽度、居中；上下起伏只发生在顶边附近，不碰玻璃内部与其它边；
 *  - 两组沿水平方向行进的正弦波 + 一组小谐波叠加，形成像水面一样起伏的波形，波峰随时间横向流动；
 *  - 下面再画一条更淡的倒影水纹，增强“水”的层次；
 *  - 宽而淡的冷色水光 + 细亮主线，水平渐变让两端自然淡出；
 *  - 暂停 / 动效关时能量归零，波形回到平直流线并消失。
 */
@Composable
fun MiniWaveEdge(modifier: Modifier = Modifier) {
    val dark = LocalCloudyPalette.current.dark
    val line = if (dark) Color(0xFFEAF7FF) else Color(0xFF2F7BF6)
    val glowCol = if (dark) Color(0xFF9FE0FF) else Color(0xFF5CA8FF)
    Canvas(modifier) {
        val e = LiquidGlassFlow.energy
        if (e <= 0.012f) return@Canvas
        val t = LiquidGlassFlow.timeSec
        val w = size.width
        val h = size.height
        val span = minOf(w * 0.44f, 360.dp.toPx())
        if (span <= 4f) return@Canvas
        val x0 = (w - span) / 2f
        val baseY = 1.7.dp.toPx()
        val maxAmp = minOf(5.2.dp.toPx() * e, h * 0.4f)
        val steps = 64
        val main = Path()
        val echo = Path()
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val x = x0 + u * span
            val bell = sin(PI * u).toFloat()
            val env = bell * bell * bell // 两端平滑收束到 0：只有上边界中间一段有波形
            val phase = u * 2f * PI.toFloat() * 2.0f
            val v1 = 0.58f * sin(phase - t * 2.8f) +
                0.28f * sin(phase * 1.85f + t * 3.6f + 1.3f) +
                0.14f * sin(phase * 3.0f - t * 5.1f + 0.5f)
            val y = baseY + env * maxAmp * (0.50f + 0.50f * v1)
            if (i == 0) main.moveTo(x, y) else main.lineTo(x, y)
            // 下方更淡的倒影水纹
            val v2 = 0.60f * sin(phase * 1.3f - t * 2.2f + 1.0f) + 0.40f * sin(phase * 2.3f + t * 2.9f + 0.6f)
            val y2 = baseY + 2.6.dp.toPx() + env * maxAmp * 0.55f * (0.55f + 0.45f * v2)
            if (i == 0) echo.moveTo(x, y2) else echo.lineTo(x, y2)
        }
        val grad = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, line.copy(alpha = 0.55f), line, line.copy(alpha = 0.55f), Color.Transparent),
            startX = x0, endX = x0 + span,
        )
        drawPath(
            echo, brush = grad, alpha = 0.35f * e,
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            main, color = glowCol.copy(alpha = 0.20f * e),
            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            main, brush = grad, alpha = (0.55f + 0.45f * e).coerceAtMost(1f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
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
 * 给卡片套上主力版液态玻璃表面（自带 clip / 底色 / 边缘光）；静态、干净。
 * @param corner 圆角
 * @param intensity 高光强度
 * @param rim 边缘光宽度
 */
@SuppressLint("NewApi")
@Composable
fun Modifier.liquidGlass(
    corner: Dp = Corners.pane.dp,
    intensity: Float = 1f,
    rim: Dp = 1.4.dp,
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

    // AGSL 镜面边缘光（API 33+），API 31/32 用渐变描边近似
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

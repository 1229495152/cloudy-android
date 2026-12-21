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
 * 音律律动（只保留一层动态波形，律动时不再有任何静态描边/边框线）：
 *  - 播放时（波可见），带律动的玻璃表面由「羽化边缘的玻璃体 + 一条水波波形」组成：
 *    边缘光与硬边界全部让位，玻璃体用 AGSL 把外缘 3.2dp 羽化淡出，所以看不到静止的一圈边框；
 *  - 迷你播放器：只有上边缘中间一小段波形（[MusicWaveEdge]）；
 *  - 竖屏详情页封面液态玻璃边框：四周整圈波形（[PerimeterWaveEdge]）；
 *  - 暂停 / 动效关 / 律动档位关闭时波形消失，恢复原来的静态玻璃与边缘光。
 * 振幅由律动档位 UI.rhythmLevel（关闭/轻柔/标准/强/超强）与播放节拍能量共同决定。
 */
object LiquidGlass {
    /** 是否为主力版（拥有高级液态玻璃能力）。 */
    val supported: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music"
    /** 当前是否启用高级液态玻璃（受设置开关控制）。 */
    val enabled: Boolean get() = supported && UI.liquidGlass
}

/** 律动档位 → 振幅倍率（0 关闭 / 1 轻柔 / 2 标准 / 3 强 / 4 超强，默认 3 强）。 */
fun rhythmScale(level: Int): Float = when (level) {
    0 -> 0f
    1 -> 0.8f
    2 -> 1.15f
    3 -> 1.6f
    else -> 2.1f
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
 *  - 动效关闭、律动档位为「关闭」或高级液态玻璃被关：立即归零。
 */
@Composable
fun LiquidGlassFlowDriver() {
    if (!LiquidGlass.supported) return
    val enabled = LiquidGlass.enabled
    val playing = Player.playing
    val motion = UI.motion
    val level = UI.rhythmLevel
    LaunchedEffect(enabled, playing, motion, level) {
        if (!enabled || motion == MotionLevel.OFF || level <= 0) {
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

/** 迷你播放器波形带占据上边缘的宽度（居中，约占 44%、最宽 360dp）。 */
private fun waveSpanPx(width: Float, density: Float): Float = minOf(width * 0.44f, 360f * density)

/**
 * 迷你播放器的上边缘中间一小段水波波形（随音律流动）。
 * 只有一层波形：基线落在玻璃顶边高度（0.75dp），只向下起伏；两端用 sin³ 包络收束到 0；
 * 振幅 = 5.2dp × 档位倍率 × 节拍能量。
 */
@Composable
fun MusicWaveEdge(modifier: Modifier = Modifier) {
    val dark = LocalCloudyPalette.current.dark
    val line = if (dark) Color(0xFFF2FAFF) else Color(0xFF2F7BF6)
    val glowCol = if (dark) Color(0xFF9FE0FF) else Color(0xFF5CA8FF)
    Canvas(modifier) {
        val scale = rhythmScale(UI.rhythmLevel)
        val e = LiquidGlassFlow.energy
        if (e <= 0.012f || scale <= 0f) return@Canvas
        val t = LiquidGlassFlow.timeSec
        val w = size.width
        val h = size.height
        val span = waveSpanPx(w, density)
        if (span <= 4f) return@Canvas
        val x0 = (w - span) / 2f
        val baseY = 0.75.dp.toPx()
        val maxAmp = minOf(5.2.dp.toPx() * scale * e, h * 0.5f)
        val steps = 64
        val main = Path()
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val x = x0 + u * span
            val bell = sin(PI * u).toFloat()
            val env = bell * bell * bell
            val phase = u * 2f * PI.toFloat() * 2.0f
            val v = 0.58f * sin(phase - t * 2.8f) +
                0.28f * sin(phase * 1.85f + t * 3.6f + 1.3f) +
                0.14f * sin(phase * 3.0f - t * 5.1f + 0.5f)
            val y = baseY + env * maxAmp * (0.50f + 0.50f * v)
            if (i == 0) main.moveTo(x, y) else main.lineTo(x, y)
        }
        val grad = Brush.horizontalGradient(
            colors = listOf(line.copy(alpha = 0.86f), line, line.copy(alpha = 0.74f)),
            startX = x0, endX = x0 + span,
        )
        drawPath(
            main, color = glowCol.copy(alpha = 0.20f * e),
            style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            main, brush = grad, alpha = (0.72f + 0.28f * e).coerceAtMost(1f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 竖屏详情页封面液态玻璃边框的「四周整圈」水波波形：
 * 沿圆角矩形外缘按 2.5dp 步长采样，每一点沿法线向玻璃内侧位移，
 * 位移 = 振幅 × (0.55 + 0.45 × 三组行进波叠加)，四周都有起伏、波峰沿整圈流动；
 * 位移只向内（最多 8dp，小于封面边框 9dp 的内边距），不会画到封面上。
 */
@Composable
fun PerimeterWaveEdge(
    modifier: Modifier = Modifier,
    corner: Dp,
    rim: Dp = 1.6.dp,
    maxInset: Dp = 8.dp,
) {
    val dark = LocalCloudyPalette.current.dark
    val line = if (dark) Color(0xFFF2FAFF) else Color(0xFF2F7BF6)
    val glowCol = if (dark) Color(0xFF9FE0FF) else Color(0xFF5CA8FF)
    Canvas(modifier) {
        val scale = rhythmScale(UI.rhythmLevel)
        val e = LiquidGlassFlow.energy
        if (e <= 0.012f || scale <= 0f) return@Canvas
        val t = LiquidGlassFlow.timeSec
        val w = size.width
        val h = size.height
        val baseInset = rim.toPx() / 2f
        val radius = (corner.toPx() - baseInset).coerceAtLeast(0f)
        val left = baseInset
        val top = baseInset
        val right = w - baseInset
        val bottom = h - baseInset
        if (right - left < 8f || bottom - top < 8f) return@Canvas
        val x0 = left + radius
        val x1 = right - radius
        val y0 = top + radius
        val y1 = bottom - radius
        val straightH = (x1 - x0).coerceAtLeast(0f)
        val straightV = (y1 - y0).coerceAtLeast(0f)
        val halfPi = PI.toFloat() / 2f
        val arc = radius * halfPi
        val perimeter = 2f * straightH + 2f * straightV + 4f * arc
        if (perimeter <= 1f) return@Canvas
        val amp = minOf(maxInset.toPx(), 4.6.dp.toPx() * scale * e)
        val k1 = 2f * PI.toFloat() / 46.dp.toPx()
        val k2 = 2f * PI.toFloat() / 27.dp.toPx()
        val k3 = 2f * PI.toFloat() / 17.dp.toPx()
        val samples = (perimeter / 2.5.dp.toPx()).toInt().coerceIn(96, 420)
        val path = Path()
        for (i in 0 until samples) {
            val s = i.toFloat() / samples * perimeter
            var rem = s
            var px: Float
            var py: Float
            var nx: Float
            var ny: Float
            if (rem < straightH) {
                px = x0 + rem; py = top; nx = 0f; ny = -1f
            } else {
                rem -= straightH
                if (rem < arc) {
                    val a = -halfPi + rem / radius
                    px = x1 + cos(a) * radius; py = y0 + sin(a) * radius; nx = cos(a); ny = sin(a)
                } else {
                    rem -= arc
                    if (rem < straightV) {
                        px = right; py = y0 + rem; nx = 1f; ny = 0f
                    } else {
                        rem -= straightV
                        if (rem < arc) {
                            val a = rem / radius
                            px = x1 + cos(a) * radius; py = y1 + sin(a) * radius; nx = cos(a); ny = sin(a)
                        } else {
                            rem -= arc
                            if (rem < straightH) {
                                px = x1 - rem; py = bottom; nx = 0f; ny = 1f
                            } else {
                                rem -= straightH
                                if (rem < arc) {
                                    val a = halfPi + rem / radius
                                    px = x0 + cos(a) * radius; py = y1 + sin(a) * radius; nx = cos(a); ny = sin(a)
                                } else {
                                    rem -= arc
                                    if (rem < straightV) {
                                        px = left; py = y1 - rem; nx = -1f; ny = 0f
                                    } else {
                                        rem -= straightV
                                        val a = PI.toFloat() + (rem / radius).coerceAtMost(halfPi)
                                        px = x0 + cos(a) * radius; py = y0 + sin(a) * radius; nx = cos(a); ny = sin(a)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val wave = 0.52f * sin(k1 * s - 2.6f * t) +
                0.30f * sin(k2 * s + 3.4f * t + 1.1f) +
                0.18f * sin(k3 * s - 4.6f * t + 2.3f)
            val disp = amp * (0.55f + 0.45f * wave)
            val fx = px - nx * disp
            val fy = py - ny * disp
            if (i == 0) path.moveTo(fx, fy) else path.lineTo(fx, fy)
        }
        path.close()
        val sweep = Brush.sweepGradient(
            listOf(line.copy(alpha = 0.92f), line.copy(alpha = 0.60f), line.copy(alpha = 0.92f), line.copy(alpha = 0.60f), line.copy(alpha = 0.92f)),
        )
        drawPath(
            path, color = glowCol.copy(alpha = 0.20f * e),
            style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path, brush = sweep, alpha = (0.72f + 0.28f * e).coerceAtMost(1f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 静态玻璃体的边缘光（API 33+）。 */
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

    float rimR = 1.0 - smoothstep(0.0, rimWidth * (1.0 + 0.35 * dispersion), d);
    float rimG = 1.0 - smoothstep(0.0, rimWidth, d);
    float rimB = 1.0 - smoothstep(0.0, rimWidth * (1.0 - 0.30 * dispersion), d);

    float glow = exp(-d / max(rimWidth * 5.0, 0.001)) * (0.25 + 0.75 * spec);

    float aR = rimR * (0.06 + 0.60 * spec + 0.08 * opp) + glow * 0.045;
    float aG = rimG * (0.08 + 0.90 * spec + 0.13 * opp) + glow * 0.060;
    float aB = rimB * (0.10 + 1.05 * spec + 0.18 * opp) + glow * 0.075;

    float3 ca = float3(aR, aG, aB) * intensity;
    float a = max(ca.r, max(ca.g, ca.b));
    if (a < 0.002) {
        return half4(0.0);
    }
    return half4(highlightColor * ca, a);
}
"""

/**
 * 律动中玻璃体的填充（API 33+）：白霜竖向渐变 + 左上柔光，外缘 feather 像素平滑羽化到透明，
 * 所以玻璃体边界是软的、没有任何静止的轮廓线——画面里唯一清晰的边就是那条动态水波。
 */
private const val GLASS_FILL_AGSL = """
uniform float2 size;
uniform float radius;
uniform float feather;
uniform float3 cTop;
uniform float aTop;
uniform float3 cMid;
uniform float aMid;
uniform float3 cBot;
uniform float aBot;
uniform float2 sheenCenter;
uniform float sheenRadius;
uniform float3 sheenColor;
uniform float sheenAlpha;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - size * 0.5;
    float sd = sdRoundRect(p, size * 0.5, radius);
    float d = -sd;
    if (d <= 0.0) return half4(0.0);
    float m = smoothstep(0.0, max(feather, 0.001), d);
    float v = clamp(fragCoord.y / max(size.y, 1.0), 0.0, 1.0);
    float3 col;
    float a;
    if (v < 0.5) {
        float k = v * 2.0;
        col = mix(cTop, cMid, k);
        a = mix(aTop, aMid, k);
    } else {
        float k = (v - 0.5) * 2.0;
        col = mix(cMid, cBot, k);
        a = mix(aMid, aBot, k);
    }
    float s = clamp(1.0 - distance(fragCoord, sheenCenter) / max(sheenRadius, 1.0), 0.0, 1.0);
    float sa = s * sheenAlpha;
    col = col + sheenColor * sa;
    a = clamp(a + sa * 0.35, 0.0, 1.0);
    a *= m;
    return half4(clamp(col, 0.0, 1.0) * a, a);
}
"""

/**
 * 给卡片套上主力版液态玻璃表面。
 * @param corner 圆角
 * @param intensity 高光强度
 * @param rim 边缘光宽度
 * @param topWaveGap 这张卡片有「上边缘中间一小段」律动（迷你播放器）：律动可见时静态边缘光与硬边界全部让位
 * @param fullWaveGap 这张卡片有「四周整圈」律动（竖屏封面边框）：同样让位，只剩羽化玻璃体 + 动态波形
 * 波形不可见（暂停 / 动效关 / 律动档位关闭）时恢复静态玻璃与边缘光。
 */
@SuppressLint("NewApi")
@Composable
fun Modifier.liquidGlass(
    corner: Dp = Corners.pane.dp,
    intensity: Float = 1f,
    rim: Dp = 1.4.dp,
    topWaveGap: Boolean = false,
    fullWaveGap: Boolean = false,
): Modifier {
    if (!LiquidGlass.enabled) return this
    val p = LocalCloudyPalette.current
    val dark = p.dark
    val shape = RoundedCornerShape(corner)

    val fillColors = if (dark) listOf(
        Color(0x40FFFFFF), Color(0x16FFFFFF), Color(0x12FFFFFF), Color(0x2BFFFFFF),
    ) else listOf(
        Color(0xF5FFFFFF), Color(0xDBFFFFFF), Color(0xE3FFFFFF), Color(0xF2FFFFFF),
    )
    val sheenColors = if (dark) listOf(
        Color(0x2EFFFFFF), Color(0x0AFFFFFF), Color(0x00FFFFFF),
    ) else listOf(
        Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0x00FFFFFF),
    )

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(GLASS_AGSL) }
                .onFailure { android.util.Log.w("CloudyGlass", "AGSL compile failed: ${it.message}") }
                .getOrNull()
        } else null
    }
    val shaderBrush = remember(shader) { shader?.let { ShaderBrush(it) } }
    val fillShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(GLASS_FILL_AGSL) }
                .onFailure { android.util.Log.w("CloudyGlass", "fill AGSL compile failed: ${it.message}") }
                .getOrNull()
        } else null
    }
    val fillShaderBrush = remember(fillShader) { fillShader?.let { ShaderBrush(it) } }
    val rimLevel = if (dark) 1f else 0.85f
    val waveSurface = topWaveGap || fullWaveGap

    return this
        .clip(shape)
        .drawBehind {
            val r = corner.toPx()
            val waveOn = waveSurface && UI.rhythmLevel > 0 && LiquidGlassFlow.energy > 0.012f
            if (waveOn) {
                // 律动中：羽化边缘的玻璃体（没有任何硬边界/描边）
                val fs = fillShader
                val fb = fillShaderBrush
                if (fs != null && fb != null) {
                    runCatching {
                        val top = fillColors[0]
                        val mid = fillColors[1]
                        val bot = fillColors[3]
                        fs.setFloatUniform("size", size.width, size.height)
                        fs.setFloatUniform("radius", r)
                        fs.setFloatUniform("feather", 3.2.dp.toPx())
                        fs.setFloatUniform("cTop", top.red, top.green, top.blue)
                        fs.setFloatUniform("aTop", top.alpha)
                        fs.setFloatUniform("cMid", mid.red, mid.green, mid.blue)
                        fs.setFloatUniform("aMid", mid.alpha)
                        fs.setFloatUniform("cBot", bot.red, bot.green, bot.blue)
                        fs.setFloatUniform("aBot", bot.alpha)
                        fs.setFloatUniform("sheenCenter", size.width * 0.18f, size.height * 0.02f)
                        fs.setFloatUniform("sheenRadius", size.width * 0.9f)
                        fs.setFloatUniform("sheenColor", 1f, 1f, 1f)
                        fs.setFloatUniform("sheenAlpha", sheenColors[0].alpha)
                        drawRect(brush = fb, size = size)
                    }
                } else {
                    // API 31/32 回退：半透明玻璃体，不画任何边缘光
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
            } else {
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
        }
        .drawWithContent {
            drawContent()
            val waveOn = waveSurface && UI.rhythmLevel > 0 && LiquidGlassFlow.energy > 0.012f
            if (waveOn) {
                // 律动可见：不画任何静态边缘光/描边，唯一的边是 Canvas 画出的动态波形
                return@drawWithContent
            }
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

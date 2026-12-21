package com.cloudy.music.ui

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloudy.music.BuildConfig
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.UI

/**
 * 主力版专属的「液态玻璃」表面（参考 Apple iOS 26 Liquid Glass 与其开源复刻的思路）：
 *  - 半透明着色玻璃体：自上而下的白霜渐变 + 左上柔光（sheen）
 *  - 镜面边缘光：AGSL RuntimeShader（API 33+）按圆角矩形 SDF 法线计算受光，
 *    左上最亮、右下有一圈较弱的反射光；内壁有一层指数衰减的折射内晕
 *  - 边缘色散：R/G/B 三通道的折射带宽略有不同，边缘出现很淡的彩色折光
 *  - API 31/32 用渐变描边近似同一套边缘光
 *  - 可在 设置 → 外观与动效 → 高级液态玻璃 开关；关闭后走经典渐变玻璃
 * 兼容版（BuildConfig.APPLICATION_ID 不同）完全没有这个效果。
 * 纯静态材质：不做任何随音律起伏/流动的动画。
 */
object LiquidGlass {
    /** 是否为主力版（拥有高级液态玻璃能力）。 */
    val supported: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music"
    /** 当前是否启用高级液态玻璃（受设置开关控制）。 */
    val enabled: Boolean get() = supported && UI.liquidGlass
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

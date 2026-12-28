package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.drawWithContent
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.RevealMath
import com.cloudy.music.UI
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/**
 * Cloudy 的 themeReveal（theme_reveal.go）：新主题从被点的控件处，圆形扩散到盖满整个窗口。
 * 时长 460ms，半径按 grow = 1-(1-t)^3 的曲线走（开头快、结尾收）。
 * 精简动效时改为 180ms 交叉淡入；动效关闭时直接切换。
 *
 * 做法照原项目：切换前把旧窗口录成位图，切换后把旧位图裁掉圆内部分，盖在已经变新的内容上。
 */
@Composable
fun ThemeRevealHost(content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val layer: GraphicsLayer = rememberGraphicsLayer()
    var shot by remember { mutableStateOf<ImageBitmap?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val progress = remember { Animatable(1f) }
    var revealDark by remember { mutableStateOf<Boolean?>(null) }

    /** 主题切换入口：from 是控件在根坐标里的中心点。 */
    fun toggleTheme(from: Offset) {
        if (com.cloudy.music.EInk.enabled) return // 墨水屏版固定浅色
        if (UI.motion == MotionLevel.OFF) {
            UI.dark = !UI.dark
            com.cloudy.music.Prefs.putBool("dark_mode", UI.dark)
            return
        }
        scope.launch {
            shot = layer.toImageBitmap()
            origin = from
            revealDark = !UI.dark
            UI.dark = !UI.dark
            com.cloudy.music.Prefs.putBool("dark_mode", UI.dark)
            progress.snapTo(0f)
            progress.animateTo(1f, tween(if (UI.motion == MotionLevel.LITE) MotionTokens.REVEAL_FADE else MotionTokens.REVEAL, easing = androidx.compose.animation.core.LinearEasing))
            shot = null
            revealDark = null
        }
    }

    ThemeReveal.access = { toggleTheme(it) }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
        ) { content() }

        val bmp = shot
        if (bmp != null) {
            Canvas(Modifier.fillMaxSize()) {
                val t = progress.value
                val full = Path().apply {
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                }
                if (UI.motion == MotionLevel.LITE) {
                    // 精简：交叉淡入
                    drawImage(bmp, alpha = 1f - t)
                } else {
                    val far = max(
                        max(hypot(origin.x, origin.y), hypot(size.width - origin.x, origin.y)),
                        max(hypot(origin.x, size.height - origin.y), hypot(size.width - origin.x, size.height - origin.y))
                    )
                    val r = RevealMath.grow(t) * far
                    val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(origin.x - r, origin.y - r, origin.x + r, origin.y + r)) }
                    val outside = Path().also { it.op(full, hole, PathOperation.Difference) }
                    clipPath(outside) { drawImage(bmp) }
                }
            }
        }
    }
}

object ThemeReveal {
    /** 由 ThemeRevealHost 注入；控件调用时传自己在根里的中心坐标。 */
    var access: ((Offset) -> Unit)? = null
    fun toggle(from: Offset) { access?.invoke(from) }
}

package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.CloudySans
import com.cloudy.music.MotionTokens
import com.cloudy.music.Player
import kotlinx.coroutines.isActive
import kotlin.math.exp

/**
 * 歌词时钟（照 Cloudy lyric_sweep.go 的 lyricClock）：
 * ExoPlayer 的 currentPosition 以约 10ms 步进跳动，直接拿来画会让扫光一顿一顿。
 * 这里每帧按真实流逝时间外推，再用指数平滑追上播放器位置；偏差超过 60ms（seek/切歌/卡顿）直接跳过去。
 */
internal object LyricClock {
    private var lastNs = 0L
    private var shownMs = 0.0
    private var trackId = -1L

    fun frame(nowNs: Long, id: Long, posMs: Long, playing: Boolean): Double {
        if (nowNs == lastNs && id == trackId) return shownMs
        val dtMs = (nowNs - lastNs) / 1_000_000.0
        if (!playing || lastNs == 0L || id != trackId || dtMs <= 0.0 || dtMs > 250.0) {
            shownMs = posMs.toDouble()
        } else {
            val guess = shownMs + dtMs
            val off = posMs - guess
            val next = if (off > 60.0 || off < -60.0) posMs.toDouble()
            else guess + off * (1.0 - exp(-dtMs / 80.0))
            shownMs = maxOf(next, shownMs) // 只前进，避免几毫秒的倒退造成闪烁
        }
        lastNs = nowNs
        trackId = id
        return shownMs
    }
}

/**
 * 居中歌词舞台：当前句在正中逐字点亮，上下各两句按距离变淡变小，
 * 整块在给定的 modifier 空间里水平、垂直都居中（上下自带留白，由调用方 padding 控制）。
 */
@Composable
fun CenteredLyrics(
    modifier: Modifier = Modifier,
    activeSize: Int = 26,
    nearSize: Int = 17,
    farSize: Int = 13,
    showFar: Boolean = true,
    activeAlpha: Float = 1f,
) {
    val lyric = Player.lyric
    if (lyric == null || lyric.lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "暂无歌词",
                color = Color.White.copy(alpha = 0.42f * activeAlpha),
                fontSize = (nearSize + 1).sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val lines = lyric.lines
    // 只在“当前行”变化时才重组整块歌词；逐字进度在 SweepLine 内部单独读取，
    // 这样 60fps 的进度更新只重绘当前那一行，不会再让整块歌词/整页跟着卡。
    val idx by remember(lyric) {
        derivedStateOf { lyric.indexAt(Player.positionMs).coerceIn(0, lines.lastIndex) }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        // 直接按当前时间对应的行绘制（不做整块 AnimatedContent 延迟过渡），
        // 换行只取决于播放进度采样，不会出现歌词慢半拍。
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val from = if (showFar) -2 else -1
            val to = if (showFar) 2 else 1
            for (offset in from..to) {
                val i = idx + offset
                if (i !in lines.indices) continue
                val line = lines[i]
                if (offset == 0) {
                    val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                    SweepLine(
                        text = line.text,
                        size = activeSize,
                        alpha = activeAlpha,
                        startMs = line.timeMs,
                        nextMs = next,
                    )
                    Spacer(Modifier.height(10.dp))
                } else {
                    val far = kotlin.math.abs(offset) == 2
                    Text(
                        text = line.text,
                        color = Color.White.copy(alpha = (if (far) 0.13f else 0.30f) * activeAlpha),
                        fontSize = (if (far) farSize else nearSize).sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                    Spacer(Modifier.height(if (far) 5.dp else 7.dp))
                }
            }
        }
    }
}

@Composable
private fun SweepLine(text: String, size: Int, alpha: Float, startMs: Long, nextMs: Long) {
    // 1) 平滑时钟：每帧用 LyricClock 外推并追上播放器位置（消除 currentPosition 的 10ms 跳变）
    // 2) 双层文字：底层半透明、上层纯白；上层在独立离屏层里用水平渐变 + DstIn 柔边遮罩，
    //    遮罩右边界随帧移动，形成 Cloudy 那种柔软、连续、不抖的跟唱高光。
    val progress = remember(text, startMs, nextMs) { mutableFloatStateOf(0f) }
    val playing = Player.playing
    LaunchedEffect(text, startMs, nextMs, playing) {
        fun calc(pos: Double): Float =
            (((pos - startMs) / (nextMs - startMs).coerceAtLeast(1)).toFloat()).coerceIn(0f, 1f)
        val init = LyricClock.frame(System.nanoTime(), Player.current?.id ?: -1L, Player.positionNow(), playing)
        progress.floatValue = calc(init)
        if (!playing) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { ns ->
                val pos = LyricClock.frame(ns, Player.current?.id ?: -1L, Player.positionNow(), true)
                progress.floatValue = calc(pos)
            }
        }
    }
    val baseStyle = TextStyle(
        color = Color.White.copy(alpha = 0.38f * alpha),
        fontSize = size.sp,
        lineHeight = (size * 1.35f).sp,
        fontFamily = CloudySans,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        textAlign = TextAlign.Center,
    )
    val litStyle = baseStyle.copy(color = Color.White.copy(alpha = alpha))
    Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.wrapContentWidth()) {
            BasicText(text = text, style = baseStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(
                text = text,
                style = litStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val w = this@drawWithContent.size.width
                        val h = this@drawWithContent.size.height
                        if (w <= 0f) return@drawWithContent
                        val x = (w * progress.floatValue).coerceIn(0f, w)
                        val feather = (h * 0.085f).coerceIn(3f, 26f)
                        val start = ((x - feather) / w).coerceIn(0f, 1f)
                        val end = ((x + feather) / w).coerceIn(0f, 1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Black,
                                start to Color.Black,
                                end to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }
    }
}

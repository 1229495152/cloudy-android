package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.cloudy.music.CloudySans
import com.cloudy.music.LyricDoc
import com.cloudy.music.LyricWord
import com.cloudy.music.MotionTokens
import com.cloudy.music.Player
import com.cloudy.music.R
import com.cloudy.music.UI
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
    lyricOverride: LyricDoc? = null,
    useOverride: Boolean = false,
    /** 中英文双语对照：每行原文下方同时显示翻译歌词（没有翻译的行仅显示原文）。 */
    showTranslation: Boolean = false,
) {
    val lyric = if (useOverride) lyricOverride else Player.lyric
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
                val trans = if (showTranslation) line.translation.trim() else ""
                if (offset == 0) {
                    val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                    val display = if (line.words.isNotEmpty()) line.words.joinToString("") { it.text } else line.text
                    SweepLine(
                        text = display,
                        words = line.words,
                        size = activeSize,
                        alpha = activeAlpha,
                        startMs = line.timeMs,
                        nextMs = next,
                    )
                    if (trans.isNotEmpty()) {
                        // 当前句的翻译：紧跟原文下方，比原文小一档、暖白半透明，长句最多两行
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = trans,
                            color = Color.White.copy(alpha = 0.74f * activeAlpha),
                            fontSize = (activeSize * 0.58f).sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = (activeSize * 0.80f).sp,
                            letterSpacing = 0.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(9.dp))
                    } else {
                        Spacer(Modifier.height(10.dp))
                    }
                } else {
                    val far = kotlin.math.abs(offset) == 2
                    val baseSize = if (far) farSize else nearSize
                    Text(
                        text = line.text,
                        color = Color.White.copy(alpha = (if (far) 0.13f else 0.30f) * activeAlpha),
                        fontSize = baseSize.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                    if (trans.isNotEmpty()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = trans,
                            color = Color.White.copy(alpha = (if (far) 0.22f else 0.42f) * activeAlpha),
                            fontSize = (baseSize * (if (far) 0.84f else 0.76f)).sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                        Spacer(Modifier.height(if (far) 5.dp else 7.dp))
                    } else {
                        Spacer(Modifier.height(if (far) 5.dp else 7.dp))
                    }
                }
            }
        }
    }
}

/**
 * 歌词切换过渡：新歌词到达（切歌 / 首次加载）时淡入上滑，旧歌词淡出，
 * 让详情页切歌不再“瞬间换字”。内容按 targetState 传入的 LyricDoc 快照渲染，
 * 退出中的旧歌词不会去读已经被清空的全局歌词。
 */
@Composable
fun AnimatedCenteredLyrics(
    modifier: Modifier = Modifier,
    activeSize: Int = 26,
    nearSize: Int = 17,
    farSize: Int = 13,
    showFar: Boolean = true,
    showTranslation: Boolean = false,
) {
    val lyric = Player.lyric
    AnimatedContent(
        targetState = lyric,
        modifier = modifier,
        contentAlignment = Alignment.Center,
        transitionSpec = {
            if (UI.motion == com.cloudy.music.MotionLevel.OFF) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                (fadeIn(tween(380, easing = MotionTokens.ease)) +
                    slideInVertically(tween(380, easing = MotionTokens.ease)) { it / 18 }) togetherWith
                    (fadeOut(tween(220, easing = MotionTokens.ease)) +
                        slideOutVertically(tween(220, easing = MotionTokens.ease)) { -it / 16 })
            }
        },
        contentKey = { it?.hashCode() ?: 0 },
        label = "lyricsCrossfade",
    ) { ly ->
        CenteredLyrics(
            modifier = Modifier.fillMaxSize(),
            activeSize = activeSize, nearSize = nearSize, farSize = farSize, showFar = showFar,
            lyricOverride = ly, useOverride = true, showTranslation = showTranslation,
        )
    }
}

@Composable
private fun SweepLine(
    text: String,
    words: List<LyricWord>,
    size: Int,
    alpha: Float,
    startMs: Long,
    nextMs: Long,
) {
    // Cloudy paintSweep 思路：一整行只 drawText 一次，Paint 挂 LinearGradient（亮→柔边→暗）；
    // 有 YRC 逐字时间时，边界按“当前字 + 该字内进度”移动，唱到哪个字亮到哪个字。
    val ctx = LocalContext.current
    val lowEnd = remember(ctx) { isLowEndDevice(ctx) }
    val density = LocalDensity.current
    val typeface = remember(ctx) {
        runCatching { ResourcesCompat.getFont(ctx, R.font.noto_sans_sc_bold) }.getOrNull()
            ?: android.graphics.Typeface.DEFAULT_BOLD
    }
    val posState = remember(text, startMs, nextMs) { mutableFloatStateOf(startMs.toFloat()) }
    val playing = Player.playing
    LaunchedEffect(text, startMs, nextMs, playing) {
        posState.floatValue = LyricClock.frame(
            System.nanoTime(), Player.current?.id ?: -1L, Player.positionNow(), playing,
        ).toFloat()
        if (!playing) return@LaunchedEffect
        // 与 Cloudy 一样把跟唱高光封顶在约 60fps，120Hz 屏上不浪费一半帧。
        var lastUpdate = 0L
        val frameStepNs = if (lowEnd) 33_000_000L else 15_500_000L
        while (isActive) {
            withFrameNanos { ns ->
                if (lastUpdate == 0L || ns - lastUpdate >= frameStepNs) {
                    lastUpdate = ns
                    posState.floatValue = LyricClock.frame(
                        ns, Player.current?.id ?: -1L, Player.positionNow(), true,
                    ).toFloat()
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val widthPx = with(density) { maxWidth.toPx() }
        val basePx = with(density) { size.sp.toPx() }
        val lineHeightPx = basePx * 1.48f
        val lineHeightDp = with(density) { lineHeightPx.toDp() }
        val paint = remember(text, basePx, widthPx, typeface) {
            val p = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.typeface = typeface
            p.textSize = basePx
            val measured = p.measureText(text)
            if (measured > widthPx && measured > 0f) p.textSize = basePx * (widthPx / measured)
            p
        }
        val textWidth = remember(text, paint) { paint.measureText(text) }
        // 每个字在整行里的累计右边界（px），只在歌词/字号/宽度变化时算一次。
        val wordEnds = remember(text, words, paint) {
            val ends = FloatArray(words.size)
            var acc = 0f
            for (i in words.indices) {
                acc += paint.measureText(words[i].text)
                ends[i] = acc
            }
            ends
        }
        Canvas(Modifier.fillMaxWidth().height(lineHeightDp)) {
            val w = this.size.width
            val h = this.size.height
            if (textWidth <= 0f || w <= 0f) return@Canvas
            val a = alpha.coerceIn(0f, 1f)
            val bright = android.graphics.Color.argb((255 * a).toInt().coerceIn(0, 255), 255, 255, 255)
            val dim = android.graphics.Color.argb((97 * a).toInt().coerceIn(0, 255), 255, 255, 255)
            val left = (w - textWidth) / 2f
            val fm = paint.fontMetrics
            val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
            val pos = posState.floatValue

            // 边界位置：有逐字时间用字，否则按整行线性。
            val boundaryOffset: Float = if (words.isNotEmpty() && wordEnds.isNotEmpty()) {
                var x = 0f
                var found = false
                for (i in words.indices) {
                    val word = words[i]
                    val endX = wordEnds[i]
                    val startX = if (i == 0) 0f else wordEnds[i - 1]
                    val s = word.startMs.toFloat()
                    val e = word.endMs.toFloat()
                    if (pos < s) { x = startX; found = true; break }
                    if (pos <= e) {
                        val f = ((pos - s) / (e - s).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        x = startX + (endX - startX) * f
                        found = true
                        break
                    }
                    x = endX
                }
                if (!found) x = wordEnds.lastOrNull() ?: textWidth
                x.coerceIn(0f, textWidth)
            } else {
                val frac = ((pos - startMs) / (nextMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                textWidth * frac
            }
            val boundary = left + boundaryOffset
            val feather = (paint.textSize * 0.30f).coerceAtLeast(1f)
            var s = ((boundary - feather / 2f - left) / textWidth).coerceIn(0f, 1f)
            var e = ((boundary + feather / 2f - left) / textWidth).coerceIn(0f, 1f)
            if (e <= s + 0.0001f) e = (s + 0.0002f).coerceAtMost(1f)
            paint.shader = android.graphics.LinearGradient(
                left, 0f, left + textWidth, 0f,
                intArrayOf(bright, bright, dim, dim),
                floatArrayOf(0f, s, e, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(text, left, baseline, paint)
            }
        }
    }
}

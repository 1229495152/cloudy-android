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
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    val idx = lyric.indexAt(Player.positionMs).coerceIn(0, lines.lastIndex)

    Box(modifier, contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = idx,
            transitionSpec = {
                (fadeIn(tween(MotionTokens.FADE, easing = MotionTokens.ease)) +
                    slideInVertically(tween(MotionTokens.SWAP, easing = MotionTokens.ease)) { it / 10 }) togetherWith
                    (fadeOut(tween(MotionTokens.LEAVE)) +
                        slideOutVertically(tween(MotionTokens.LEAVE)) { -it / 12 })
            },
            label = "centeredLyric",
        ) { cur ->
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val from = if (showFar) -2 else -1
                val to = if (showFar) 2 else 1
                for (offset in from..to) {
                    val i = cur + offset
                    if (i !in lines.indices) continue
                    val line = lines[i]
                    if (offset == 0) {
                        val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                        val progress = ((Player.positionMs - line.timeMs).toFloat() /
                            (next - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        SweepLine(line.text, progress, activeSize, activeAlpha)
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
}

@Composable
private fun SweepLine(text: String, progress: Float, size: Int, alpha: Float) {
    val chars = text.length
    val n = (chars * progress).toInt().coerceIn(0, chars)
    val lit = text.substring(0, n)
    val rest = text.substring(n)
    BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White.copy(alpha = alpha), fontWeight = FontWeight.Bold)) { append(lit) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f * alpha), fontWeight = FontWeight.Bold)) { append(rest) }
        },
        style = TextStyle(
            fontSize = size.sp,
            lineHeight = (size * 1.35f).sp,
            fontFamily = CloudySans,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            textAlign = TextAlign.Center,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    )
}

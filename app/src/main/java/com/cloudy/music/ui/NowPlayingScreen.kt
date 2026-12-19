package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.*

/**
 * 正在播放页 —— Cloudy 的 ui_nowplaying.go / ui_nowplaying_portrait.go：
 *  · 背景是 Cloudy 的动态背景着色器（Backdrop.kt，8 个场景）
 *  · 竖屏：手机播放器布局 —— 大封面在上，标题在下，歌词居中，进度条，播放控制
 *  · 横屏：左边封面 + 信息 + 控制，右边歌词（Cloudy 的宽窗布局）
 *  · 逐字歌词、进度可点、点击封面区域可收起
 */
@Composable
fun NowPlayingScreen(onClose: () -> Unit) {
    val t = Player.current ?: return
    var coverColors by remember(t.cover) { mutableStateOf<List<Color>>(emptyList()) }
    LaunchedEffect(t.cover) {
        coverColors = CoverColors.cached(t.cover) ?: CoverColors.palette(t.cover)
    }
    val tint = coverColors.getOrNull(1) ?: Color(0xFF666A88)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0B0D))) {
        Backdrop(UI.backdrop, tint, Player.playing)
        if (maxHeight > maxWidth * 1.2f) NowPlayingPortrait(t, tint, onClose)
        else NowPlayingLandscape(t, tint, onClose)
    }
}

/* ------------------------------------------------------------------ 竖屏 */

@Composable
private fun NowPlayingPortrait(t: Track, tint: Color, onClose: () -> Unit) {
    val lyric = Player.lyric
    val lineIdx = lyric?.indexAt(Player.positionMs) ?: -1
    val listState = rememberLazyListState()
    LaunchedEffect(lineIdx) { if (lineIdx >= 0) listState.animateScrollToItem((lineIdx - 2).coerceAtLeast(0)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverSize: Dp = minOf(maxWidth - 48.dp, maxHeight * 0.345f)
        Column(Modifier.fillMaxSize().padding(top = 34.dp, bottom = 20.dp, start = 24.dp, end = 24.dp)) {
            // 顶栏
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.KeyboardArrowDown, "收起", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { onClose() })
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Label(t.name, 15, FontWeight.Bold, Color.White)
                    Label(t.artists, 12, color = Color.White.copy(alpha = 0.6f))
                }
                Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(24.dp))
            }

            Spacer(Modifier.height(14.dp))

            // 大封面（宽 = 屏宽 - 48，圆角 20）
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CoverImageFade(t.cover, coverSize, Corners.pane)
            }

            Spacer(Modifier.height(18.dp))

            // 歌名 / 歌手
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(t.name, 24, FontWeight.Bold, Color.White, letterSpacing = (-0.4).sp)
                    Spacer(Modifier.height(2.dp))
                    Label(t.artists, 13, FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
                }
                Icon(Icons.Rounded.FavoriteBorder, "喜欢", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
            }

            Spacer(Modifier.height(10.dp))

            // 歌词
            LyricsView(lineIdx, listState, Modifier.weight(1f).fillMaxWidth(), big = 22)

            // 进度
            ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })
            Spacer(Modifier.height(10.dp))

            // 播放控制
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.SkipPrevious, "上一首", tint = Color.White,
                    modifier = Modifier.size(36.dp).clickable { Player.prev() })
                Spacer(Modifier.width(22.dp))
                Box(
                    Modifier.size(70.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable { Player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放/暂停",
                        tint = Color.White, modifier = Modifier.size(38.dp))
                }
                Spacer(Modifier.width(22.dp))
                Icon(Icons.Rounded.SkipNext, "下一首", tint = Color.White,
                    modifier = Modifier.size(36.dp).clickable { Player.next() })
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.Repeat, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(22.dp))
            }
        }
    }
}

/* ------------------------------------------------------------------ 横屏 */

@Composable
private fun NowPlayingLandscape(t: Track, tint: Color, onClose: () -> Unit) {
    val lyric = Player.lyric
    val lineIdx = lyric?.indexAt(Player.positionMs) ?: -1
    val listState = rememberLazyListState()
    LaunchedEffect(lineIdx) { if (lineIdx >= 0) listState.animateScrollToItem((lineIdx - 2).coerceAtLeast(0)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        val coverSize: Dp = minOf(h * 0.46f, 300.dp, maxWidth * 0.30f)
        Row(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 18.dp, start = 36.dp, end = 30.dp)) {
            // 左列：封面 + 歌名 + 进度 + 控制
            Column(Modifier.width(coverSize + 24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "收起", tint = Color.White,
                        modifier = Modifier.size(28.dp).clickable { onClose() })
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(8.dp))
                CoverImageFade(t.cover, coverSize, Corners.pane)
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth()) {
                    Label(t.name, 20, FontWeight.Bold, Color.White, letterSpacing = (-0.3).sp)
                    Spacer(Modifier.height(2.dp))
                    Label(t.artists, 12, FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
                }
                Spacer(Modifier.weight(1f))
                ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shuffle, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.SkipPrevious, "上一首", tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { Player.prev() })
                    Spacer(Modifier.width(14.dp))
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable { Player.toggle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放/暂停",
                            tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Icon(Icons.Rounded.SkipNext, "下一首", tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { Player.next() })
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.Repeat, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(30.dp))
            // 右列：歌词
            LyricsView(lineIdx, listState, Modifier.weight(1f).fillMaxHeight(), big = 24)
        }
    }
}

/* ------------------------------------------------------------- 共同小件 */

/** 封面：加载完淡入（Cloudy 的 loadedIn）。 */
@Composable
internal fun CoverImageFade(url: String, size: Dp, corner: Int) {
    val a = remember(url) { Animatable(0f) }
    LaunchedEffect(url) { a.animateTo(1f, tween(MotionTokens.FADE, easing = MotionTokens.ease)) }
    Box(Modifier.graphicsLayer { alpha = 0.35f + 0.65f * a.value }) { CoverImage(url, size, corner) }
}

@Composable
internal fun LyricsView(lineIdx: Int, listState: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier, big: Int) {
    val lyric = Player.lyric
    if (lyric == null || lyric.lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Label("暂无歌词", 14, color = Color.White.copy(alpha = 0.5f)) }
        return
    }
    LazyColumn(state = listState, modifier = modifier) {
        items(lyric.lines.size) { i ->
            val line = lyric.lines[i]
            val active = i == lineIdx
            val progress = if (active) {
                val next = lyric.lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                ((Player.positionMs - line.timeMs).toFloat() / (next - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            } else 0f
            SweepLyricLine(line.text, active, progress, big)
        }
    }
}

/**
 * 逐字点亮的歌词行（Cloudy lyric_sweep.go 的思路）。当前行放大加粗，其它行弱化。
 */
@Composable
private fun SweepLyricLine(text: String, active: Boolean, progress: Float, big: Int) {
    if (!active) {
        Label(text, (big * 0.72f).toInt(), FontWeight.Normal, Color.White.copy(alpha = 0.40f), letterSpacing = 0.sp)
        return
    }
    val chars = text.length
    val n = (chars * progress).toInt().coerceIn(0, chars)
    val lit = text.substring(0, n)
    val rest = text.substring(n)
    androidx.compose.foundation.text.BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(lit) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f))) { append(rest) }
        },
        style = androidx.compose.ui.text.TextStyle(
            fontSize = big.sp,
            lineHeight = (big * 1.45f).sp,
            fontFamily = CloudySans,
            letterSpacing = 0.sp,
        ),
    )
}

@Composable
internal fun ProgressBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column {
        Box(
            Modifier.fillMaxWidth().height(20.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { off -> if (durationMs > 0) onSeek((off.x / size.width * durationMs).toLong()) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)))
            Box(Modifier.fillMaxWidth(frac).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
            // 进度点
            Box(
                Modifier.fillMaxWidth(frac).height(3.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(fmtDuration(positionMs), 11, color = Color.White.copy(alpha = 0.5f))
            Label(fmtDuration(durationMs), 11, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

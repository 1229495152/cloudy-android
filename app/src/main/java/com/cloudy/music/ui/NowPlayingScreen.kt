package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    var coverFinal by remember { mutableStateOf<Rect?>(null) }
    var titleFinal by remember { mutableStateOf<Rect?>(null) }
    var lyricsFinal by remember { mutableStateOf<Rect?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(coverFinal, titleFinal, lyricsFinal) {
        if (progress.value < 1f && coverFinal != null && titleFinal != null && lyricsFinal != null) {
            if (MiniGeom.cover == null) progress.snapTo(1f)
            else progress.animateTo(1f, tween(520, easing = MotionTokens.ease))
        }
    }
    val open = progress.value

    var comments by remember(t.id) { mutableStateOf<List<HotComment>>(emptyList()) }
    LaunchedEffect(t.id) {
        comments = withContext(Dispatchers.IO) {
            runCatching { NetEase.hotComments(t.id, 8) }.getOrDefault(emptyList())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverSize: Dp = minOf(maxWidth - 64.dp, maxHeight * 0.25f, 300.dp)
        val lyricsH: Dp = (maxHeight * 0.21f).coerceAtLeast(120.dp)
        val commentsH: Dp = (maxHeight * 0.12f).coerceIn(84.dp, 122.dp)
        val playSize: Dp = if (maxHeight < 700.dp) 56.dp else 66.dp

        Column(Modifier.fillMaxSize().padding(top = 28.dp, bottom = 16.dp, start = 22.dp, end = 22.dp)) {
            // 顶栏：只留收起，歌名和歌手都放到封面下面居中
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.KeyboardArrowDown, "收起", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { onClose() })
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
            }

            Spacer(Modifier.height(2.dp))

            // 封面（比之前缩小一档），展开时从迷你播放条的封面位置平滑移上来
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.onGloballyPositioned { coverFinal = it.boundsInRoot() }) {
                    Box(Modifier.fromMini(MiniGeom.cover, coverFinal, open)) {
                        CoverImageFade(t.cover, coverSize, Corners.pane)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 歌名 / 歌手：居中放在封面下方
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.onGloballyPositioned { titleFinal = it.boundsInRoot() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.fromMini(MiniGeom.title, titleFinal, open),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Label(t.name, 23, FontWeight.Bold, Color.White, maxLines = 1, letterSpacing = (-0.4).sp)
                        Spacer(Modifier.height(2.dp))
                        Label(t.artists, 13, FontWeight.Medium, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // 歌词：上下、左右都居中，并在区域上下留空
            Box(
                Modifier.fillMaxWidth().height(lyricsH).onGloballyPositioned { lyricsFinal = it.boundsInRoot() },
            ) {
                Box(
                    Modifier.fromMini(MiniGeom.lyric, lyricsFinal, open, minScale = 0.35f, startAlpha = 0.25f),
                ) {
                    CenteredLyrics(
                        Modifier.fillMaxSize().padding(vertical = 6.dp),
                        activeSize = 22, nearSize = 14, farSize = 11, showFar = false,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // 网易云热评：横向滑动的玻璃卡片
            if (comments.isNotEmpty()) {
                HotCommentsRow(comments, Modifier.fillMaxWidth().height(commentsH))
            }

            Spacer(Modifier.weight(1f))

            ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })
            Spacer(Modifier.height(6.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.SkipPrevious, "上一首", tint = Color.White,
                    modifier = Modifier.size(34.dp).clickable { Player.prev() })
                Spacer(Modifier.width(18.dp))
                Box(
                    Modifier.size(playSize).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable { Player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放/暂停",
                        tint = Color.White, modifier = Modifier.size(playSize * 0.52f))
                }
                Spacer(Modifier.width(18.dp))
                Icon(Icons.Rounded.SkipNext, "下一首", tint = Color.White,
                    modifier = Modifier.size(34.dp).clickable { Player.next() })
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.Repeat, null, tint = Color.White.copy(0.55f), modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** 把元素从迷你播放条里的 start 矩形平滑过渡到播放页里的 final 矩形。 */
private fun Modifier.fromMini(
    start: Rect?,
    final: Rect?,
    progress: Float,
    minScale: Float = 0.2f,
    startAlpha: Float = 1f,
): Modifier {
    if (start == null || final == null || final.width <= 0f || final.height <= 0f) return this
    val startScale = minOf(start.width / final.width, start.height / final.height).coerceIn(minScale, 1f)
    val dx = start.center.x - final.center.x
    val dy = start.center.y - final.center.y
    return this.graphicsLayer {
        val q = 1f - progress
        val sc = 1f + (startScale - 1f) * q
        scaleX = sc
        scaleY = sc
        translationX = dx * q
        translationY = dy * q
        alpha = startAlpha + (1f - startAlpha) * progress
    }
}

@Composable
private fun HotCommentsRow(comments: List<HotComment>, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(20.dp)) {
            Box(Modifier.width(3.dp).height(11.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFFF6B70)))
            Spacer(Modifier.width(6.dp))
            Label("网易云热评", 12, FontWeight.Bold, Color.White.copy(alpha = 0.72f), letterSpacing = 0.2.sp)
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(comments.size) { i -> CommentCard(comments[i]) }
        }
    }
}

@Composable
private fun CommentCard(c: HotComment) {
    val shape = RoundedCornerShape(Corners.card.dp)
    Column(
        Modifier.width(272.dp).fillMaxHeight().clip(shape)
            .background(Color(0x1AFFFFFF))
            .border(1.dp, Color(0x26FFFFFF), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(c.avatar, 22.dp, 11)
            Spacer(Modifier.width(7.dp))
            Label(c.user, 11, FontWeight.Medium, Color.White.copy(alpha = 0.72f), modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFFF6B70).copy(alpha = 0.8f), modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            Label(fmtLiked(c.liked), 10, FontWeight.Normal, Color.White.copy(alpha = 0.5f))
        }
        Spacer(Modifier.height(7.dp))
        Label(
            c.content, 12, FontWeight.Normal, Color.White.copy(alpha = 0.9f),
            modifier = Modifier.fillMaxWidth(), maxLines = 2, letterSpacing = 0.1.sp,
        )
    }
}

private fun fmtLiked(n: Int): String = when {
    n >= 10000 -> "%.1f万".format(n / 10000f)
    else -> n.toString()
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

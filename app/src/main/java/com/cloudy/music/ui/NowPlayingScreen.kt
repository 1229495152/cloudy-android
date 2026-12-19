package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.*
import kotlinx.coroutines.launch

/**
 * 正在播放页 —— Cloudy 的 ui_nowplaying.go：
 *  · 背景从当前封面取色铺满整页（backdrop），随歌变色
 *  · 逐字歌词：唱到的字逐个点亮（lyric_sweep.go）
 *  · 点击封面/歌词区切换显示；上下滑关闭
 *  · 播放键、上一首、下一首、进度条
 */
@Composable
fun NowPlayingScreen(onClose: () -> Unit) {
    val t = Player.current ?: return
    val p = LocalCloudyPalette.current
    val lyric = Player.lyric
    val lineIdx = lyric?.indexAt(Player.positionMs) ?: -1
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 进出场：整体淡入 + 从底部 12dp 上浮
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(MotionTokens.PANE, easing = MotionTokens.ease)) }

    // 从当前封面取色（Cloudy：封面颜色铺满整个播放页，换一首歌换一种气氛）
    var coverColors by remember(t.cover) { mutableStateOf<List<Color>>(emptyList()) }
    LaunchedEffect(t.cover) {
        coverColors = CoverColors.cached(t.cover) ?: CoverColors.palette(t.cover)
    }

    // 歌词跟随居中
    LaunchedEffect(lineIdx) {
        if (lineIdx >= 0) listState.animateScrollToItem(kotlin.math.max(0, lineIdx - 2), 0)
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = appear.value; translationY = (1 - appear.value) * 12.dp.toPx() }
            .background(Color(0xFF0A0A0C))
    ) {
        // 背景：从封面取色铺满整页（静态 / 烟雾 / 丝绸）
        BackdropCanvas(coverColors, ProgressOf(Player.positionMs), Player.playing, UI.backdrop)

        Column(Modifier.fillMaxSize().padding(top = 40.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { onClose() })
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Label(t.name, 17, FontWeight.Bold, Color.White)
                    Label(t.artists, 12, color = Color.White.copy(alpha = 0.65f))
                }
                Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(24.dp))
            }

            Spacer(Modifier.height(20.dp))

            // 封面（大圆角卡片，带投影感）
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CoverImage(t.cover, 260.dp, 26)
            }

            Spacer(Modifier.height(16.dp))

            // 歌词区
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (lyric == null || lyric.lines.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Label("暂无歌词", 14, color = Color.White.copy(alpha = 0.5f))
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(lyric.lines.size) { i ->
                            val line = lyric.lines[i]
                            val active = i == lineIdx
                            val progress = if (active) {
                                val next = lyric.lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                                ((Player.positionMs - line.timeMs).toFloat() / (next - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                            } else 0f
                            SweepLyricLine(line.text, active, progress)
                        }
                    }
                }
            }

            // 进度条
            ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })

            Spacer(Modifier.height(8.dp))

            // 播放控制
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(22.dp))
                Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(34.dp).clickable { Player.prev() })
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable { Player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White,
                        modifier = Modifier.size(34.dp))
                }
                Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(34.dp).clickable { Player.next() })
                Icon(Icons.Rounded.Repeat, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(22.dp))
            }
        }
    }
}

private data class ProgressOf(val ms: Long)

/**
 * 背景：从封面取色的深色渐变。丝绸（SILK）时叠一层随低音起伏的半透明折痕；
 * 烟雾（SMOKE）时用两团缓慢上浮的径向雾。
 */
@Composable
private fun BackdropCanvas(colors: List<Color>, progress: ProgressOf, playing: Boolean, style: BackdropStyle) {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(playing) {
        while (playing) { kotlinx.coroutines.delay(33); tick++ }
    }
    val phase = tick * 0.03f

    Canvas(Modifier.fillMaxSize()) {
        val deep = colors.getOrNull(0) ?: Color(0xFF2A2A33)
        val c1 = colors.getOrNull(1) ?: Color(0xFF666A88)
        val c2 = colors.getOrNull(2) ?: Color(0xFF3A3A44)
        val c3 = colors.getOrNull(3) ?: Color(0xFFBFC4E0)
        // 封面色的深底渐变（Cloudy backdrop：从封面取色，上亮下深）
        drawRect(Brush.verticalGradient(listOf(deep, Color(0xFF0B0B0D))))
        drawRect(Brush.radialGradient(listOf(c1.copy(alpha = 0.45f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.25f), radius = size.width * 0.9f))

        when (style) {
            BackdropStyle.STATIC -> Unit
            BackdropStyle.SMOKE -> {
                for (i in 0 until 3) {
                    val cx = size.width * (0.3f + 0.2f * i) + kotlin.math.sin(phase + i) * 60f
                    val cy = size.height * 0.5f - ((phase * 40f + i * 200f) % (size.height * 0.6f))
                    drawCircle(c3.copy(alpha = 0.13f), radius = size.width * 0.28f, center = Offset(cx, cy))
                }
            }
            BackdropStyle.SILK -> {
                // 丝绸：几条带折角的宽带（封面色的深浅），缓慢滑动
                for (i in 0 until 5) {
                    val y = size.height * (0.12f + 0.19f * i) + kotlin.math.sin(phase * 1.2f + i * 0.7f) * 23f
                    drawLine(
                        color = (if (i % 2 == 0) c1 else c2).copy(alpha = 0.22f + 0.08f * i),
                        start = Offset(0f, y), end = Offset(size.width, y + 120f),
                        strokeWidth = size.width * (0.16f + 0.05f * (i % 2)), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/**
 * 逐字点亮的歌词行（Cloudy lyric_sweep.go 的思路）：
 * 未唱到的字是半透明白，唱到的字亮白。
 * 这里用一个按字数的进度切出：progress 0..1 表示这一行唱到的位置。
 */
@Composable
private fun SweepLyricLine(text: String, active: Boolean, progress: Float) {
    if (!active) {
        Label(text, 20, FontWeight.Medium, Color.White.copy(alpha = 0.45f))
        return
    }
    // 按字切：前 n 个字亮白，其余半透明
    val chars = text.length
    val n = (chars * progress).toInt().coerceIn(0, chars)
    val lit = text.substring(0, n)
    val rest = text.substring(n)
    androidx.compose.foundation.text.BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(lit) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f))) { append(rest) }
        },
        style = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, lineHeight = 30.sp),
    )
}

@Composable
private fun ProgressBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column {
        Box(
            Modifier.fillMaxWidth().height(18.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { off -> if (durationMs > 0) onSeek((off.x / size.width * durationMs).toLong()) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)))
            Box(Modifier.fillMaxWidth(frac).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(fmtDuration(positionMs), 11, color = Color.White.copy(alpha = 0.5f))
            Label(fmtDuration(durationMs), 11, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

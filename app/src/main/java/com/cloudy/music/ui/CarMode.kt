package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 车载/横屏沉浸页左侧的一个歌单条目。kind=5 表示「我喜欢的音乐」，id=-3 表示内置每日推荐。 */
private data class CarList(
    val id: Long,
    val name: String,
    val cover: String,
    val count: Int,
    val kind: Int = 0,
)

private val builtInLists = listOf(
    CarList(-3L, "每日推荐", "", 50),
    CarList(3779629L, "新歌榜", "", 30),
    CarList(3778678L, "热歌榜", "", 30),
    CarList(19723756L, "飙升榜", "", 30),
)

/**
 * 横屏自动进入的沉浸式播放页（车载模式）：
 *   左：歌单列表（可折叠；点进歌单是二级曲目列表，点歌即播并收起）
 *   中：大封面 + 「歌名 小字歌手」一行 + 进度条 + 上一首/播放/下一首
 *   右：逐字歌词
 * 没有导航栏和迷你播放条。歌单收起后，在主区域横向右滑可重新拉出、左滑可收起。
 * 旋转回竖屏即回到普通手机界面。
 */
@Composable
fun CarModeScreen() {
    val track = Player.current
    var tint by remember { mutableStateOf(Color(0xFF40465F)) }
    LaunchedEffect(track?.cover) {
        val cover = track?.cover ?: ""
        if (cover.isNotBlank()) {
            val c = CoverColors.cached(cover) ?: CoverColors.palette(cover)
            c.getOrNull(1)?.let { tint = it }
        }
    }

    var panelOpen by remember { mutableStateOf(true) }
    var swipeAcc by remember { mutableStateOf(0f) }
    var level by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<CarList?>(null) }
    var songs by remember { mutableStateOf<Map<Long, List<Track>>>(emptyMap()) }
    var songsLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 已登录但歌单还没加载时补一次
    LaunchedEffect(Account.profile?.uid) {
        if (Account.profile != null && Account.playlists.isEmpty() && !Account.loading) {
            withContext(Dispatchers.IO) { Account.refresh() }
        }
    }

    val lists: List<CarList> = if (Account.playlists.isNotEmpty()) {
        Account.playlists.map { CarList(it.id, it.name, it.cover, it.trackCount, it.specialType) }
    } else builtInLists

    fun openList(list: CarList) {
        selected = list
        level = 1
        if (songs[list.id] == null) {
            scope.launch {
                songsLoading = true
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        when {
                            list.id == -3L -> NetEase.newsong(50)
                            list.kind == 5 -> {
                                val uid = Account.profile?.uid
                                if (uid == null) emptyList()
                                else NetEase.songsByIds(NetEase.likedIds(uid).take(200))
                            }
                            else -> NetEase.playlist(list.id).second
                        }
                    }.getOrDefault(emptyList())
                }
                songs = songs + (list.id to loaded)
                songsLoading = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF08080A))) {
        Backdrop(UI.backdrop, tint, Player.playing)

        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = panelOpen,
                enter = slideInHorizontally(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { -it } +
                    fadeIn(tween(MotionTokens.PANE)),
                exit = slideOutHorizontally(tween(MotionTokens.LEAVE)) { -it } + fadeOut(tween(MotionTokens.LEAVE)),
            ) {
                CarPlaylistPanel(
                    lists = lists,
                    level = level,
                    selected = selected,
                    songs = selected?.let { songs[it.id] } ?: emptyList(),
                    loading = songsLoading,
                    onList = { openList(it) },
                    onBack = { level = 0 },
                    onCollapse = { panelOpen = false },
                    onPlay = { idx ->
                        val cur = selected
                        val list = cur?.let { songs[it.id] }
                        if (list != null && idx in list.indices) {
                            Player.setQueue(list, idx)
                            panelOpen = false
                        }
                    },
                    modifier = Modifier.width(296.dp).fillMaxHeight(),
                )
            }

            val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxHeight()
                    .pointerInput(panelOpen) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeAcc = 0f },
                            onDragEnd = {
                                if (!panelOpen && swipeAcc > swipeThreshold) panelOpen = true
                                else if (panelOpen && swipeAcc < -swipeThreshold) panelOpen = false
                                swipeAcc = 0f
                            },
                            onDragCancel = { swipeAcc = 0f },
                        ) { _, dragAmount -> swipeAcc += dragAmount }
                    }
            ) {
                val lyricWidth = (maxWidth * 0.38f).coerceIn(220.dp, 460.dp)
                val centerWidth = (maxWidth - lyricWidth - 32.dp).coerceAtLeast(150.dp)
                val coverSize: Dp = minOf(maxHeight - 190.dp, centerWidth - 24.dp, 500.dp).coerceAtLeast(110.dp)
                Row(
                    Modifier.fillMaxSize().padding(top = 14.dp, bottom = 12.dp, start = 12.dp, end = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 中间：封面 → 「歌名 歌手」一行 → 进度条 → 上一首 / 播放 / 下一首
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (track != null) {
                            CoverImageFade(track.cover, coverSize, Corners.pane)
                            Spacer(Modifier.height(14.dp))
                            BasicText(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(
                                        color = Color.White, fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp,
                                        fontFamily = CloudySans,
                                    )) { append(track.name) }
                                    append("   ")
                                    withStyle(SpanStyle(
                                        color = Color.White.copy(alpha = 0.56f), fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium, letterSpacing = 0.sp,
                                        fontFamily = CloudySans,
                                    )) { append(track.artists) }
                                },
                                style = TextStyle(fontFamily = CloudySans, lineHeight = 29.sp, textAlign = TextAlign.Center),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(coverSize + 64.dp).padding(horizontal = 4.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.width(coverSize + 44.dp)) {
                                ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.SkipPrevious, "上一首",
                                    tint = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.size(30.dp).clip(CircleShape)
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.prev() },
                                )
                                Box(
                                    Modifier.size(52.dp).clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.toggle() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        "播放/暂停", tint = Color.White,
                                        modifier = Modifier.size(29.dp),
                                    )
                                }
                                Icon(
                                    Icons.Rounded.SkipNext, "下一首",
                                    tint = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.size(30.dp).clip(CircleShape)
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.next() },
                                )
                            }
                        } else {
                            Box(
                                Modifier.size(coverSize).clip(RoundedCornerShape(Corners.pane.dp))
                                    .background(Color.White.copy(alpha = 0.06f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote, null,
                                    tint = Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(coverSize * 0.28f),
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "从左侧选一首歌开始播放",
                                color = Color.White.copy(alpha = 0.52f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // 右边：歌词
                    val lineIdx = Player.lyric?.indexAt(Player.positionMs) ?: -1
                    val listState = rememberLazyListState()
                    LaunchedEffect(lineIdx) {
                        if (lineIdx >= 0) listState.animateScrollToItem((lineIdx - 2).coerceAtLeast(0))
                    }
                    Box(Modifier.width(lyricWidth).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        LyricsView(lineIdx, listState, Modifier.fillMaxSize(), big = 27)
                    }
                }
            }
        }

        // 歌单收起后，左边的窄把手（点击重新展开）
        if (!panelOpen) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 12.dp).size(46.dp)
                    .clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        panelOpen = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.QueueMusic, "打开歌单", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/* ------------------------------------------------------------ 左侧歌单抽屉 */

@Composable
private fun CarPlaylistPanel(
    lists: List<CarList>,
    level: Int,
    selected: CarList?,
    songs: List<Track>,
    loading: Boolean,
    onList: (CarList) -> Unit,
    onBack: () -> Unit,
    onCollapse: () -> Unit,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.padding(top = 12.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp))
            .background(Color(0xD90F1014)),
    ) {
        AnimatedContent(
            targetState = level,
            transitionSpec = {
                if (targetState > initialState) {
                    slideInHorizontally(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { it } + fadeIn(tween(MotionTokens.PANE)) togetherWith
                        slideOutHorizontally(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { -it / 4 } + fadeOut(tween(MotionTokens.LEAVE))
                } else {
                    slideInHorizontally(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { -it } + fadeIn(tween(MotionTokens.PANE)) togetherWith
                        slideOutHorizontally(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { it / 4 } + fadeOut(tween(MotionTokens.LEAVE))
                }
            },
            label = "carPanelLevel",
        ) { lv ->
            if (lv == 0) {
                Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (Account.profile != null) "我的歌单" else "推荐歌单",
                            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.ChevronLeft, "收起歌单",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(26.dp).clip(CircleShape)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onCollapse() },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(lists.size) { i ->
                            val pl = lists[i]
                            Row(
                                Modifier.fillMaxWidth().height(68.dp)
                                    .clip(RoundedCornerShape(Corners.card.dp))
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onList(pl) }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (pl.cover.isNotBlank()) {
                                    CoverImage(pl.cover, 48.dp, Corners.small)
                                } else {
                                    Box(
                                        Modifier.size(48.dp).clip(RoundedCornerShape(Corners.small.dp))
                                            .background(Color.White.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.5f)) }
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        pl.name, color = Color.White, fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (pl.count > 0) "${pl.count} 首" else "点击查看",
                                        color = Color.White.copy(alpha = 0.42f), fontSize = 11.sp,
                                        fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp,
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
                            }
                        }
                        if (Account.profile != null && Account.loading) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                }
            } else {
                // 二级菜单：歌单里的歌
                Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ArrowBack, "返回歌单",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp).clip(CircleShape)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBack() },
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                selected?.name ?: "歌单", color = Color.White, fontSize = 17.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (loading) "加载中…" else "${songs.size} 首",
                                color = Color.White.copy(alpha = 0.42f), fontSize = 11.sp, fontWeight = FontWeight.Normal,
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronLeft, "收起歌单",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(26.dp).clip(CircleShape)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onCollapse() },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    when {
                        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                        }
                        songs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("这个歌单还没有歌", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
                        }
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(songs.size) { i ->
                                val t = songs[i]
                                val nowPlaying = Player.current?.id == t.id
                                Row(
                                    Modifier.fillMaxWidth().height(54.dp)
                                        .clip(RoundedCornerShape(Corners.card.dp))
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPlay(i) }
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverImage(t.cover, 38.dp, Corners.small)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            t.name, color = if (nowPlaying) Color(0xFFFF6B70) else Color.White,
                                            fontSize = 14.sp, fontWeight = if (nowPlaying) FontWeight.Bold else FontWeight.SemiBold,
                                            letterSpacing = (-0.2).sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(1.dp))
                                        Text(
                                            t.artists, color = Color.White.copy(alpha = 0.45f),
                                            fontSize = 11.sp, fontWeight = FontWeight.Medium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (nowPlaying) {
                                        Icon(Icons.Rounded.GraphicEq, null, tint = Color(0xFFFF6B70), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

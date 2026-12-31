package com.cloudy.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** 车载/横屏页左侧的一个歌单。kind=5 表示「我喜欢的音乐」，id=-3 表示内置每日推荐。 */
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
 *   最左：一列歌单封面（平铺、不显示名字，上下滚动）
 *   点某个封面 → 旁边滑出该歌单的名字 + 曲目列表；点歌即播并把详情收起
 *   中：大封面 +「歌名 小字歌手」一行 + 进度条 + 上一首/播放/下一首
 *   右：居中滚动歌词（当前句高亮 + 逐字点亮，上下句变小变淡）
 * 没有导航栏和迷你播放条；旋转回竖屏回到普通手机界面。
 */
@Composable
fun CarModeScreen(onExit: () -> Unit = { exitCarMode() }, exitLabel: String = "退出车载模式") {
    val track = Player.current
    var tint by remember { mutableStateOf(Color(0xFF40465F)) }
    LaunchedEffect(track?.cover) {
        val cover = track?.cover ?: ""
        if (cover.isNotBlank()) {
            val c = CoverColors.cached(cover) ?: CoverColors.palette(cover)
            c.getOrNull(1)?.let { tint = it }
        }
    }

    var detailOpen by remember { mutableStateOf(false) }
    var fmMode by remember { mutableStateOf(FmMode.EVERGREEN) }
    var detailAnimSeen by remember { mutableStateOf(false) }
    // 歌单详情推拉期间暂停动态背景与歌词刷新，GPU/CPU 全给宽度动画
    LaunchedEffect(detailOpen) {
        if (detailAnimSeen) {
            UI.orientationAnimating = true
            kotlinx.coroutines.delay(320)
            UI.orientationAnimating = false
        } else detailAnimSeen = true
    }
    var selected by remember { mutableStateOf<CarList?>(null) }
    var songs by remember { mutableStateOf<Map<Long, List<Track>>>(emptyMap()) }
    var songsLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 横屏里打开歌单详情时，系统返回先收起详情而不是退出 App
    BackHandler(enabled = detailOpen) { detailOpen = false }

    // 提示（VIP/版权/播放失败）显示 3 秒
    LaunchedEffect(Player.toast) {
        if (Player.toast != null) {
            delay(3200)
            Player.clearToast()
        }
    }

    // 已登录但歌单还没加载时补一次
    LaunchedEffect(Account.profile?.uid) {
        if (Account.profile != null && Account.playlists.isEmpty() && !Account.loading) {
            withContext(Dispatchers.IO) { Account.refresh() }
        }
    }

    // 红心状态变化后清掉「我喜欢的音乐」缓存，下次打开歌单时会重新拉取
    LaunchedEffect(Account.likedIds) {
        val liked = Account.playlists.firstOrNull { it.specialType == 5 }?.id
        if (liked != null && songs.containsKey(liked)) songs = songs - liked
    }

    val fmList = CarList(CAR_FM_LIST_ID, "私人FM", track?.cover ?: "", 3, kind = 6)
    val userBase: List<CarList> = if (Account.playlists.isNotEmpty()) {
        Account.playlists.map { CarList(it.id, it.name, it.cover, it.trackCount, it.specialType) }
    } else builtInLists
    // 设置里勾选了横屏歌单栏就只显示勾选的用户歌单；常驻私人FM 独立开关、默认显示
    val userLists: List<CarList> = if (Account.playlists.isNotEmpty() && UI.carPlaylistIds.isNotEmpty()) {
        userBase.filter { it.id in UI.carPlaylistIds }.ifEmpty { userBase }
    } else userBase
    val baseLists: List<CarList> = (if (UI.carFmShow) listOf(fmList) else emptyList()) + userLists
    val lists: List<CarList> = baseLists

    fun loadSongs(list: CarList) {
        if (songs[list.id] != null) return
        val fmApi = fmMode.api
        scope.launch {
            songsLoading = true
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        list.id == CAR_FM_LIST_ID -> NetEase.fmSongs(fmApi)
                        list.id == -3L -> NetEase.dailyRecommendSongs()
                        list.kind == 5 -> {
                            // 「我喜欢的音乐」：走账号歌单本身（specialType=5）的曲目列表，
                            // 顺序与网易云歌单一致；旧的 likedIds + song/detail 接口不保证按收藏时间排序。
                            val likedId = Account.playlists.firstOrNull { it.specialType == 5 }?.id
                            if (likedId != null) {
                                NetEase.playlist(likedId).second
                            } else {
                                val uid = Account.profile?.uid
                                if (uid == null) emptyList()
                                else NetEase.songsByIds(NetEase.likedIds(uid))
                            }
                        }
                        else -> NetEase.playlist(list.id).second
                    }
                }.getOrDefault(emptyList())
            }
            songs = songs + (list.id to loaded)
            songsLoading = false
        }
    }

    /** 横屏私人FM详情里切换模式：清掉 FM 缓存并按新模式重新拉 3 首。 */
    fun loadFmMode(next: FmMode) {
        if (fmMode == next && songs[CAR_FM_LIST_ID] != null) return
        fmMode = next
        songs = songs - CAR_FM_LIST_ID
        scope.launch {
            songsLoading = true
            val loaded = withContext(Dispatchers.IO) {
                runCatching { NetEase.fmSongs(next.api) }.getOrDefault(emptyList())
            }
            songs = songs + (CAR_FM_LIST_ID to loaded)
            songsLoading = false
        }
    }

    fun pickList(list: CarList) {
        if (detailOpen && selected?.id == list.id) {
            detailOpen = false
        } else {
            selected = list
            detailOpen = true
            loadSongs(list)
        }
    }

    // 正在播放的正是当前模式的FM/心动队列时，面板直接显示 Player 里不断补货的实时队列
    val liveFm = Player.fmApi == fmMode.api && Player.queue.isNotEmpty()

    // 关闭「全面屏沉浸」时状态栏会出现：给顶部让出状态栏高度，避免退出按钮 / 顶部控件贴着状态栏；
    // 底部导航栏的安全区已由 Root 的 navigationBarsPadding 统一处理。
    Box(
        Modifier.fillMaxSize().background(Color(0xFF08080A))
            .then(if (UI.immersive) Modifier else Modifier.statusBarsPadding())
    ) {
        Backdrop(UI.backdrop, tint, Player.playing)

        Row(Modifier.fillMaxSize()) {
            // 最左：纯封面歌单条（静态，不参与每帧重组）
            CarPlaylistRail(
                lists = lists,
                selectedId = if (detailOpen) selected?.id else null,
                onPick = { pickList(it) },
                modifier = Modifier.width(78.dp).fillMaxHeight(),
            )

            // 歌单详情 + 封面/歌词区域。宽度动画封装在 CarStage 内，
            // 只有 CarStage 子树随动画重组；歌单列表、封面块、歌词都由 Compose 跳过重组。
            CarStage(
                detailOpen = detailOpen,
                selected = selected,
                songs = songs,
                songsLoading = songsLoading,
                track = track,
                onCloseDetail = { detailOpen = false },
                onPickSong = { id, idx ->
                    val list = if (id == CAR_FM_LIST_ID && liveFm) Player.queue else songs[id]
                    if (list != null && idx in list.indices) {
                        Player.setQueue(list, idx, fmMode = if (id == CAR_FM_LIST_ID) fmMode.api else null)
                        detailOpen = false
                    }
                },
                fmMode = fmMode,
                fmQueue = if (liveFm) Player.queue else null,
                onPickFmMode = { loadFmMode(it) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        // 退出车载模式：左上角悬浮按钮（返回键同样可退出），盖在歌单条上方
        IconButton(
            onClick = onExit,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 10.dp),
        ) {
            Icon(Icons.Rounded.Close, exitLabel, tint = Color.White.copy(alpha = 0.75f))
        }

        // 右上角「⋯」：与竖屏播放页同款小气泡设置（封面动效 / 网易云热评开关）
        NowPlayingSettingsButton(
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 8.dp),
            tint = Color.White.copy(alpha = 0.78f),
        )

        // 控制反馈（VIP/版权受限/播放失败）
        val tip = Player.toast
        if (tip != null) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(Corners.capsule.dp))
                    .background(Color(0xB3000000))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(tip, color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/* ------------------------------------------------------- 横屏内容舞台（动画隔离） */

/**
 * 歌单详情宽度动画只在这个子组件里读值，避免每帧重组整个 CarModeScreen；
 * 歌单 LazyColumn、封面块、歌词都尽量保持稳定参数让 Compose 跳过重组。
 */
@Composable
private fun CarStage(
    detailOpen: Boolean,
    selected: CarList?,
    songs: Map<Long, List<Track>>,
    songsLoading: Boolean,
    track: Track?,
    onCloseDetail: () -> Unit,
    onPickSong: (Long, Int) -> Unit,
    fmMode: FmMode,
    fmQueue: List<Track>? = null,
    onPickFmMode: (FmMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val lowEnd = remember { isLowEndDevice(ctx) }
    val detailW by animateDpAsState(
        targetValue = if (detailOpen && selected != null) 276.dp else 0.dp,
        animationSpec = tween(if (lowEnd) 200 else MotionTokens.PANE, easing = MotionTokens.ease),
        label = "carDetailW",
    )
    val cur = selected
    val panelModifier = remember { Modifier.width(276.dp).fillMaxHeight() }
    val curSongs = if (cur != null && cur.id == CAR_FM_LIST_ID && fmQueue != null) fmQueue else cur?.let { songs[it.id] } ?: emptyList()
    val curLoading = cur != null && songsLoading &&
        (if (cur.id == CAR_FM_LIST_ID && fmQueue != null) false else songs[cur.id] == null)
    val onPlayStable = remember(cur?.id, onPickSong) { { idx: Int -> if (cur != null) onPickSong(cur.id, idx) } }

    // 用实际布局高度计算封面尺寸（受 MainActivity 的超宽屏密度缩放影响，LocalConfiguration
    // 的 screenHeightDp 不跟着变，不能再用它算）。
    BoxWithConstraints(modifier) {
        val coverSize: Dp = minOf(maxHeight - 190.dp, 300.dp).coerceAtLeast(100.dp)
        Row(Modifier.fillMaxSize()) {
            if (cur != null) {
                Box(Modifier.width(detailW).fillMaxHeight().clipToBounds()) {
                    CarSongPanel(
                        list = cur,
                        songs = curSongs,
                        loading = curLoading,
                        onClose = onCloseDetail,
                        onPlay = onPlayStable,
                        fmMode = if (cur.id == CAR_FM_LIST_ID) fmMode else null,
                        onFmMode = if (cur.id == CAR_FM_LIST_ID) onPickFmMode else null,
                        modifier = panelModifier,
                    )
                }
            }
            Row(
                Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, bottom = 18.dp, start = 8.dp, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val coverModifier = remember { Modifier.weight(0.45f).fillMaxHeight() }
                val lyricsBoxModifier = remember { Modifier.weight(0.55f).fillMaxHeight() }
                val lyricsModifier = remember { Modifier.fillMaxSize().padding(horizontal = 10.dp) }
                // 切歌动画：封面 / 歌名 / 控制区 交叉淡入淡出 + 横向滑入 + 轻微缩放（旧封面向左滑出、新封面从右滑入）
                AnimatedContent(
                    targetState = track,
                    modifier = coverModifier,
                    contentKey = { it?.id ?: -1L },
                    transitionSpec = {
                        if (UI.motion == com.cloudy.music.MotionLevel.OFF) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(360, easing = MotionTokens.ease)) +
                                slideInHorizontally(tween(420, easing = MotionTokens.ease)) { it / 10 } +
                                scaleIn(tween(420, easing = MotionTokens.ease), initialScale = 0.90f)) togetherWith
                                (fadeOut(tween(200, easing = MotionTokens.ease)) +
                                    slideOutHorizontally(tween(280, easing = MotionTokens.ease)) { -it / 14 } +
                                    scaleOut(tween(280, easing = MotionTokens.ease), targetScale = 1.04f))
                        }
                    },
                    label = "carTrackChange",
                ) { tr ->
                    CarCenterBlock(tr, coverSize, Modifier.fillMaxSize())
                }
                Box(lyricsBoxModifier, contentAlignment = Alignment.Center) {
                    AnimatedCenteredLyrics(
                        lyricsModifier,
                        // 车载 / 横屏完整播放页：歌词整体放大（车机观看距离远），
                        // 与竖屏一样显示 5 行并开启中英文双语对照；横屏高度较矮，字号微调一档给翻译留出空间。
                        activeSize = 32, nearSize = 20, farSize = 14,
                        showFar = true, showTranslation = true,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------- 封面 / 歌名 / 进度 / 控制 */

@Composable
private fun CarCenterBlock(track: Track?, coverSize: Dp, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val liked = track != null && track.id in Account.likedIds
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (track != null) {
            Box(
                Modifier.onGloballyPositioned { CarGeom.cover = it.boundsInRoot() }
                    // 点大封面 → 专辑详情页（封面保持静止）
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { openAlbumFromPlayer(track, CarGeom.cover) }
            ) {
                CoverImageFade(track.cover, coverSize, Corners.pane)
            }
            Spacer(Modifier.height(12.dp))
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
                // 点歌名 / 歌手行 → 歌手主页
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { openArtistFromPlayer(track) }
                    .padding(horizontal = 2.dp),
            )
            Spacer(Modifier.height(6.dp))
            LiveProgressBar(Modifier.width(coverSize + 36.dp))
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 左边：红心
                Icon(
                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (liked) "取消喜欢" else "喜欢",
                    tint = if (liked) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (!Account.loggedIn) Player.toast = "请先退出车载模式，在「我的」页登录账号"
                            else scope.launch { Account.toggleLike(track.id) }
                        },
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.SkipPrevious, "上一首",
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.prev() },
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(46.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "播放/暂停", tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Icon(
                    Icons.Rounded.SkipNext, "下一首",
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.next() },
                )
                Spacer(Modifier.weight(1f))
                // 右边：播放模式按钮，点按 顺序→循环→单曲→随机 轮换
                val mode = Player.playMode
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Player.cyclePlayMode() }
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(modeIcon(mode), mode.label, tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(19.dp))
                    Text(mode.label, color = Color.White.copy(alpha = 0.58f), fontSize = 8.sp, fontFamily = CloudySans, maxLines = 1)
                }
            }
        } else {
            Box(
                Modifier.size(coverSize).clip(RoundedCornerShape(Corners.pane.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .onGloballyPositioned { CarGeom.cover = it.boundsInRoot() },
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
                "从左边选一个歌单，点一首歌开始播放",
                color = Color.White.copy(alpha = 0.52f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            )
        }
    }
}

/* ------------------------------------------------------- 左侧歌单封面条 */

@Composable
private fun CarPlaylistRail(
    lists: List<CarList>,
    selectedId: Long?,
    onPick: (CarList) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier, // 不再铺黑色蒙版/底板：歌单条直接透出动态背景
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 56.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(lists.size) { i ->
                val pl = lists[i]
                val chosen = selectedId == pl.id
                val thumb by animateDpAsState(
                    targetValue = if (chosen) 54.dp else 46.dp,
                    animationSpec = tween(MotionTokens.HOVER, easing = MotionTokens.ease),
                    label = "railThumb",
                )
                Box(
                    Modifier.size(60.dp)
                        .graphicsLayer { alpha = if (chosen) 1f else 0.62f }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPick(pl) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (pl.cover.isNotBlank()) {
                        CoverImage(pl.cover, thumb, 13)
                    } else {
                        Box(
                            Modifier.size(thumb).clip(RoundedCornerShape(13.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.QueueMusic, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------- 歌单二级：名字 + 歌 */

@Composable
private fun CarSongPanel(
    list: CarList,
    songs: List<Track>,
    loading: Boolean,
    onClose: () -> Unit,
    onPlay: (Int) -> Unit,
    fmMode: FmMode? = null,
    onFmMode: ((FmMode) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.padding(top = 18.dp, bottom = 18.dp, end = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xB3101115)),
    ) {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        list.name, color = Color.White, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        when {
                            fmMode != null -> "私人FM · ${fmMode.label}"
                            loading -> "加载中…"
                            else -> "${songs.size} 首"
                        },
                        color = Color.White.copy(alpha = 0.42f), fontSize = 11.sp, fontWeight = FontWeight.Normal,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronLeft, "收起歌单",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
                )
            }
            if (fmMode != null && onFmMode != null) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SegmentedControl(
                        options = FmMode.entries.map { it.label },
                        selected = fmMode.ordinal,
                        onSelect = { onFmMode(FmMode.entries[it]) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                songs.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("这个歌单还没有歌", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(songs.size) { i ->
                        val t = songs[i]
                        val nowPlaying = Player.current?.id == t.id
                        Row(
                            Modifier.fillMaxWidth().height(52.dp)
                                .clip(RoundedCornerShape(Corners.card.dp))
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPlay(i) }
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(t.cover, 36.dp, Corners.small)
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    t.name, color = if (nowPlaying) Color(0xFFFF6B70) else Color.White,
                                    fontSize = 13.sp, fontWeight = if (nowPlaying) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = (-0.1).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    t.artists, color = Color.White.copy(alpha = 0.42f),
                                    fontSize = 11.sp, fontWeight = FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (nowPlaying) {
                                Icon(Icons.Rounded.GraphicEq, null, tint = Color(0xFFFF6B70), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------ 居中歌词 */

@Composable
private fun CarLyrics(modifier: Modifier = Modifier) {
    val lyric = Player.lyric
    if (lyric == null || lyric.lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "暂无歌词", color = Color.White.copy(alpha = 0.42f),
                fontSize = 15.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center,
            )
        }
        return
    }
    val lines = lyric.lines
    val rawIdx = lyric.indexAt(Player.positionMs)
    val idx = rawIdx.coerceIn(0, lines.lastIndex)

    Box(modifier, contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = idx,
            transitionSpec = {
                (fadeIn(tween(MotionTokens.FADE, easing = MotionTokens.ease)) +
                    slideInVertically(tween(MotionTokens.SWAP, easing = MotionTokens.ease)) { it / 8 }) togetherWith
                    (fadeOut(tween(MotionTokens.LEAVE)) +
                        slideOutVertically(tween(MotionTokens.LEAVE)) { -it / 10 })
            },
            label = "carLyric",
        ) { cur ->
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                for (offset in -2..2) {
                    val i = cur + offset
                    if (i !in lines.indices) continue
                    val line = lines[i]
                    if (offset == 0) {
                        val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                        val progress = ((Player.positionMs - line.timeMs).toFloat() /
                            (next - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        CarSweepLine(line.text, progress)
                        Spacer(Modifier.height(10.dp))
                    } else {
                        val far = abs(offset) == 2
                        Text(
                            text = line.text,
                            color = Color.White.copy(alpha = if (far) 0.13f else 0.30f),
                            fontSize = if (far) 13.sp else 17.sp,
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
private fun CarSweepLine(text: String, progress: Float) {
    val chars = text.length
    val n = (chars * progress).toInt().coerceIn(0, chars)
    val lit = text.substring(0, n)
    val rest = text.substring(n)
    BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(lit) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f), fontWeight = FontWeight.Bold)) { append(rest) }
        },
        style = TextStyle(
            fontSize = 26.sp,
            lineHeight = 35.sp,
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

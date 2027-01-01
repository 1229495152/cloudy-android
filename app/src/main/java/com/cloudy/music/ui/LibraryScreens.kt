package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.AlbumDetail
import com.cloudy.music.AlbumRef
import com.cloudy.music.ArtistAlbum
import com.cloudy.music.ArtistDetail
import com.cloudy.music.ArtistRef
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Track
import com.cloudy.music.UI
import com.cloudy.music.reportAlbumCoverRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** 发行时间戳（毫秒）→ 年-月-日；无效返回空串。 */
private fun formatPublishDate(ms: Long): String {
    if (ms <= 0L) return ""
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return "%d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

private fun formatYear(ms: Long): String {
    if (ms <= 0L) return ""
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return "${c.get(Calendar.YEAR)}"
}

/** 详情页通用底栏留白：共享迷你播放器可见时给迷你条留位置，否则留少量底边距。 */
@Composable
private fun detailBottomPad(wide: Boolean): Dp {
    val mini = Player.current != null
    val anim by animateDpAsState(
        targetValue = if (mini) { if (wide) 84.dp else 86.dp } else { if (wide) 12.dp else 20.dp },
        animationSpec = if (UI.motion == MotionLevel.OFF) tween(0) else tween(340, easing = MotionTokens.ease),
        label = "detailBottomPad",
    )
    return anim
}

/**
 * 分层入场：把动画进度 [start, end] 映射成透明度 + 向上的位移（绘制阶段读取，不触发重组）。
 * 用于标题、按钮、简介、列表等依次错峰浮现，避免整页「啪」地一下出现。
 */
private fun Modifier.staggerReveal(reveal: Animatable<Float, *>, start: Float, end: Float, risePx: Float): Modifier =
    this.graphicsLayer {
        val raw = reveal.value
        val a = ((raw - start) / (end - start)).coerceIn(0f, 1f)
        alpha = a
        translationY = (1f - a) * risePx
    }

@Composable
private fun BackPill(onClose: () -> Unit) {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(999.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
            .padding(end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("‹", 22, FontWeight.SemiBold, color = p.accent)
        Spacer(Modifier.width(2.dp))
        Label("返回", 14, FontWeight.SemiBold, color = p.accent)
    }
}

/** 专辑头部封面：布局后上报根坐标（共享飞行终点 / 关闭飞回起点）；飞行中的静态封面暂时隐藏，由飞行层接管。 */
@Composable
private fun AlbumCoverBox(url: String, size: Dp, corner: Int, hidden: Boolean, onRect: (androidx.compose.ui.geometry.Rect) -> Unit) {
    val p = LocalCloudyPalette.current
    Box(
        Modifier.size(size)
            .onGloballyPositioned { if (it.isAttached) onRect(it.boundsInRoot()) }
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .clip(RoundedCornerShape(corner.dp))
    ) {
        if (url.isNotBlank()) CoverImage(url, size, corner, ArtworkKind.ALBUM)
        else Box(Modifier.fillMaxSize().background(p.hover))
    }
}

/* ============================================================ 专辑详情页 */

/**
 * 专辑详情页：播放页点封面进入（带共享封面飞行）/ 歌手页「专辑」分页进入。
 * 竖屏：上方专辑信息 + 下方曲目列表；横屏：左侧专辑信息（竖向稳定排版、可滚动）、右侧整块高度曲目列表。
 * 入场：封面从播放页飞到头部后，标题 / 按钮 / 简介 / 曲目依次错峰浮现；关闭时封面飞回迷你播放器。
 */
@Composable
fun AlbumScreen(ref: AlbumRef, onClose: () -> Unit, onOpenArtist: (Long, String) -> Unit) {
    val p = LocalCloudyPalette.current
    var detail by remember(ref.id) { mutableStateOf<AlbumDetail?>(null) }
    var loading by remember(ref.id) { mutableStateOf(true) }
    var error by remember(ref.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(ref.id) {
        loading = true
        error = null
        val d = withContext(Dispatchers.IO) {
            runCatching { NetEase.albumDetail(ref.id) }.also {
                android.util.Log.d("CloudyDetail", "album ${ref.id} -> ${it.getOrNull()?.songs?.size} err=${it.exceptionOrNull()?.message}")
            }.getOrNull()
        }
        detail = d
        if (d == null) error = "专辑信息加载失败，请检查网络后重试"
        loading = false
    }
    val wide = LocalWideLayout.current
    val bottomPad = detailBottomPad(wide)
    val density = LocalDensity.current
    val rise = with(density) { 26.dp.toPx() }
    val hideCover = UI.flight?.albumId == ref.id
    val reveal = remember(ref.id) { Animatable(0f) }
    // 共享封面飞行中：其余内容先隐藏等待封面落位；落位后（或没有飞行时数据到达后）再错峰浮现
    LaunchedEffect(ref.id, detail != null, hideCover) {
        if (detail == null || hideCover) {
            reveal.snapTo(0f)
            return@LaunchedEffect
        }
        reveal.snapTo(0f)
        if (UI.motion == MotionLevel.OFF) reveal.snapTo(1f)
        else reveal.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 220f))
    }
    val onRect: (androidx.compose.ui.geometry.Rect) -> Unit = remember(ref.id) {
        { rect -> reportAlbumCoverRect(ref.id, rect) }
    }
    val coverUrl = detail?.cover?.takeIf { it.isNotBlank() } ?: ref.cover

    fun playAll() { detail?.let { if (it.songs.isNotEmpty()) Player.setQueue(it.songs, 0) } }
    fun playShuffle() { detail?.let { if (it.songs.isNotEmpty()) Player.setQueue(it.songs.shuffled(), 0) } }

    // 根容器消费一切未被具体控件接住的触摸：防止从歌单 / 播放页进入后，点分页条空隙或空白处
    // 穿透到下层 PlaylistScreen 的歌曲行而误切歌。
    Box(
        Modifier.fillMaxSize().background(p.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        if (wide) {
            // —— 横屏：左 38% 专辑资料（竖向稳定排版），右 62% 曲目列表（各自滚动，互不挤压）——
            Row(
                Modifier.fillMaxSize().statusBarsPadding()
                    .padding(top = 8.dp, bottom = bottomPad, start = 22.dp, end = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Column(Modifier.weight(0.38f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        BackPill(onClose)
                        Spacer(Modifier.weight(1f))
                        Label("专辑", 11, FontWeight.Medium, color = p.faint)
                    }
                    val d = detail
                    if (d == null) {
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            AlbumCoverBox(coverUrl, 132.dp, 18, hideCover, onRect)
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().staggerReveal(reveal, 0.05f, 0.6f, rise)) {
                            Label(ref.name.ifBlank { "专辑" }, 22, FontWeight.Bold, color = p.text, maxLines = 3)
                            Spacer(Modifier.height(5.dp))
                            Label(ref.artist.ifBlank { if (loading) "加载中…" else "未知艺人" }, 14, FontWeight.SemiBold, color = p.accent, maxLines = 2)
                        }
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (loading) CircularProgressIndicator(color = p.accent, modifier = Modifier.size(28.dp))
                            else Label(error ?: "暂无信息", 12, color = p.muted)
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            AlbumCoverBox(d.cover.ifBlank { coverUrl }, 132.dp, 18, hideCover, onRect)
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().staggerReveal(reveal, 0.05f, 0.6f, rise)) {
                            Label(d.name, 22, FontWeight.Bold, color = p.text, maxLines = 3, letterSpacing = (-0.3).sp)
                            Spacer(Modifier.height(5.dp))
                            ArtistLink(d.artists, d.artistId, onOpenArtist)
                            Spacer(Modifier.height(4.dp))
                            val meta = listOfNotNull(
                                formatPublishDate(d.publishTime).takeIf { it.isNotBlank() },
                                d.company.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) Label(meta, 11, color = p.muted, maxLines = 3)
                            Spacer(Modifier.height(4.dp))
                            Label("专辑 · ${d.songs.size} 首歌曲", 11, color = p.faint)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.fillMaxWidth().staggerReveal(reveal, 0.15f, 0.72f, rise),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            PressableCapsule(onClick = { playAll() }) { Label("▶ 播放全部", 13, FontWeight.SemiBold, color = p.accent) }
                            Spacer(Modifier.width(8.dp))
                            PressableCapsule(onClick = { playShuffle() }) { Label("随机播放", 13, FontWeight.SemiBold, color = p.accent) }
                        }
                        if (d.description.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Column(Modifier.fillMaxWidth().staggerReveal(reveal, 0.25f, 0.86f, rise)) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
                                Spacer(Modifier.height(10.dp))
                                Label("专辑简介", 11, FontWeight.SemiBold, color = p.muted)
                                Spacer(Modifier.height(6.dp))
                                Label(d.description, 12, color = p.muted, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                Column(Modifier.weight(0.62f).fillMaxHeight()) {
                    Row(
                        Modifier.fillMaxWidth().height(36.dp).staggerReveal(reveal, 0.24f, 0.95f, rise),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Label("全部歌曲", 16, FontWeight.Bold, color = p.text)
                        Spacer(Modifier.width(8.dp))
                        Label(detail?.let { "共 ${it.songs.size} 首" } ?: "", 11, color = p.faint)
                    }
                    Spacer(Modifier.height(6.dp))
                    val d = detail
                    if (d == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            if (loading) CircularProgressIndicator(color = p.accent, modifier = Modifier.padding(top = 30.dp))
                            else Label(error ?: "加载失败", 13, color = p.muted, modifier = Modifier.padding(top = 30.dp))
                        }
                    } else {
                        Box(Modifier.fillMaxSize().staggerReveal(reveal, 0.32f, 1.06f, rise)) {
                            if (d.songs.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Label("这张专辑暂时没有可播放的歌曲", 12, color = p.muted)
                                }
                            } else {
                                LazyColumn(Modifier.fillMaxSize()) {
                                    listItemsIndexed(d.songs, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                        TrackRow(t, i, compact = true, onClick = { Player.setQueue(d.songs, i) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // —— 竖屏 ——
            Column(Modifier.fillMaxSize().padding(top = 38.dp, bottom = bottomPad, start = 18.dp, end = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BackPill(onClose)
                    Spacer(Modifier.weight(1f))
                    Label("专辑", 11, FontWeight.Medium, color = p.faint)
                }
                Spacer(Modifier.height(10.dp))
                val d = detail
                if (d == null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AlbumCoverBox(coverUrl, 112.dp, 16, hideCover, onRect)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).staggerReveal(reveal, 0.05f, 0.6f, rise)) {
                            Label(ref.name.ifBlank { "专辑" }, 22, FontWeight.Bold, color = p.text, maxLines = 2)
                            Spacer(Modifier.height(5.dp))
                            Label(ref.artist.ifBlank { if (loading) "加载中…" else "未知艺人" }, 14, FontWeight.SemiBold, color = p.accent, maxLines = 2)
                        }
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (loading) CircularProgressIndicator(color = p.accent)
                        else Label(error ?: "暂无信息", 13, color = p.muted)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AlbumCoverBox(d.cover.ifBlank { coverUrl }, 112.dp, 16, hideCover, onRect)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).staggerReveal(reveal, 0.05f, 0.6f, rise)) {
                            Label(d.name, 22, FontWeight.Bold, color = p.text, maxLines = 2)
                            Spacer(Modifier.height(5.dp))
                            ArtistLink(d.artists, d.artistId, onOpenArtist)
                            Spacer(Modifier.height(4.dp))
                            val meta = listOfNotNull(
                                formatPublishDate(d.publishTime).takeIf { it.isNotBlank() },
                                d.company.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) Label(meta, 11, color = p.muted, maxLines = 2)
                            Spacer(Modifier.height(3.dp))
                            Label("专辑 · ${d.songs.size} 首歌曲", 11, color = p.faint)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().staggerReveal(reveal, 0.15f, 0.72f, rise),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PressableCapsule(onClick = { playAll() }) { Label("▶ 播放全部", 13, FontWeight.SemiBold, color = p.accent) }
                        Spacer(Modifier.width(8.dp))
                        PressableCapsule(onClick = { playShuffle() }) { Label("随机播放", 13, FontWeight.SemiBold, color = p.accent) }
                        Spacer(Modifier.weight(1f))
                        Label("共 ${d.songs.size} 首", 11, color = p.faint)
                    }
                    if (d.description.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Label(
                            d.description, 12, color = p.muted, maxLines = 3,
                            modifier = Modifier.fillMaxWidth().staggerReveal(reveal, 0.25f, 0.86f, rise),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxSize().staggerReveal(reveal, 0.32f, 1.06f, rise)) {
                        if (d.songs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Label("这张专辑暂时没有可播放的歌曲", 12, color = p.muted)
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                listItemsIndexed(d.songs, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                    TrackRow(t, i, onClick = { Player.setQueue(d.songs, i) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistLink(name: String, artistId: Long, onOpenArtist: (Long, String) -> Unit) {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(8.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (artistId > 0L) onOpenArtist(artistId, name)
            }.padding(vertical = 2.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(name.ifBlank { "未知艺人" }, 14, FontWeight.SemiBold, color = p.accent, maxLines = 2)
        if (artistId > 0L) {
            Spacer(Modifier.width(4.dp))
            Label("›", 16, FontWeight.SemiBold, color = p.accent)
        }
    }
}

/* ============================================================ 歌手主页 */

/**
 * 歌手主页：播放页点歌手名（或专辑页点艺人）进入。
 * 右侧 / 下方是三个可切换分页：热门 50 首、全部歌曲（分页加载全部）、专辑（点进专辑详情）。
 * 入场：头像弹性放大回弹 + 标题/资料/按钮/分页依次错峰浮现；切分页时方向性滑入滑出 + 缩放淡入淡出。
 */
@Composable
fun ArtistScreen(
    ref: ArtistRef,
    onClose: () -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit = {},
) {
    val p = LocalCloudyPalette.current
    // 歌手详情 / 全部歌曲 / 专辑列表全部走内存 LRU 缓存：再次进入同一个歌手页时同步命中，
    // 配合 CoverCache 的 ARTIST 置顶内存，头像第一帧就有图，不空白、不重新下载。
    var detail by remember(ref.id) { mutableStateOf(ArtistCache.detail(ref.id)) }
    var loading by remember(ref.id) { mutableStateOf(ArtistCache.detail(ref.id) == null) }
    var error by remember(ref.id) { mutableStateOf<String?>(null) }

    var tab by remember(ref.id) { mutableIntStateOf(0) } // 0 热门 / 1 全部歌曲 / 2 专辑
    var allSongs by remember(ref.id) { mutableStateOf(ArtistCache.songs(ref.id)?.first ?: emptyList()) }
    var allTotal by remember(ref.id) { mutableIntStateOf(ArtistCache.songs(ref.id)?.second ?: 0) }
    var allLoading by remember(ref.id) { mutableStateOf(false) }
    var allLoadedOnce by remember(ref.id) { mutableStateOf(ArtistCache.songs(ref.id) != null) }
    var allError by remember(ref.id) { mutableStateOf<String?>(null) }
    var allLoadingMore by remember(ref.id) { mutableStateOf(false) }
    var allRetry by remember(ref.id) { mutableIntStateOf(0) }
    var albums by remember(ref.id) { mutableStateOf(ArtistCache.albums(ref.id)) }
    var albumsLoading by remember(ref.id) { mutableStateOf(false) }
    var albumsError by remember(ref.id) { mutableStateOf<String?>(null) }
    var albumsRetry by remember(ref.id) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(ref.id) {
        val cached = ArtistCache.detail(ref.id)
        if (cached != null) {
            detail = cached
            loading = false
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        val d = withContext(Dispatchers.IO) {
            runCatching { NetEase.artistDetail(ref.id) }.also {
                android.util.Log.d("CloudyDetail", "artist ${ref.id} -> ${it.getOrNull()?.hotSongs?.size} err=${it.exceptionOrNull()?.message}")
            }.getOrNull()
        }
        detail = d
        if (d != null) ArtistCache.putDetail(ref.id, d)
        if (d == null) error = "歌手信息加载失败，请检查网络后重试"
        loading = false
    }
    // 歌手头像预取到 ARTIST 置顶内存 + 分类磁盘（CoverImage 也会用同一个 single-flight，不会重复下载）
    val avatarUrl = detail?.avatar
    LaunchedEffect(avatarUrl) {
        if (!avatarUrl.isNullOrBlank()) withContext(Dispatchers.IO) { CoverCache.preload(avatarUrl, ArtworkKind.ARTIST) }
    }
    // 全部歌曲（首屏 100 首，可继续加载）
    LaunchedEffect(ref.id, tab, allRetry) {
        if (tab != 1 || allLoadedOnce) return@LaunchedEffect
        allLoading = true
        allError = null
        val res = withContext(Dispatchers.IO) {
            runCatching { NetEase.artistSongs(ref.id, 0, 100) }.also {
                android.util.Log.d("CloudyDetail", "artist songs ${ref.id} -> ${it.getOrNull()?.first?.size}/${it.getOrNull()?.second} err=${it.exceptionOrNull()?.message}")
            }.getOrNull()
        }
        if (res == null) {
            allError = "全部歌曲加载失败，请检查网络后重试"
        } else {
            allSongs = res.first
            allTotal = res.second
            allLoadedOnce = true
            ArtistCache.putSongs(ref.id, res.first, res.second)
            if (res.first.isEmpty()) allError = "暂时没有找到这位歌手的歌曲"
        }
        allLoading = false
    }
    // 专辑列表
    LaunchedEffect(ref.id, tab, albumsRetry) {
        if (tab != 2 || albums != null) return@LaunchedEffect
        albumsLoading = true
        albumsError = null
        val res = withContext(Dispatchers.IO) {
            runCatching { NetEase.artistAlbums(ref.id, 100) }.also {
                android.util.Log.d("CloudyDetail", "artist albums ${ref.id} -> ${it.getOrNull()?.size} err=${it.exceptionOrNull()?.message}")
            }.getOrNull()
        }
        if (res == null) albumsError = "专辑列表加载失败，请检查网络后重试"
        else {
            albums = res
            ArtistCache.putAlbums(ref.id, res)
        }
        albumsLoading = false
    }
    fun loadMoreSongs() {
        if (allLoadingMore) return
        allLoadingMore = true
        scope.launch {
            val offset = allSongs.size
            val res = withContext(Dispatchers.IO) {
                runCatching { NetEase.artistSongs(ref.id, offset, 100) }.getOrNull()
            }
            if (res != null) {
                val ids = allSongs.mapTo(HashSet()) { it.id }
                val merged = allSongs + res.first.filter { it.id !in ids }
                allSongs = merged
                allTotal = res.second
                ArtistCache.putSongs(ref.id, merged, res.second)
            }
            allLoadingMore = false
        }
    }

    val wide = LocalWideLayout.current
    val bottomPad = detailBottomPad(wide)
    val density = LocalDensity.current
    val rise = with(density) { 26.dp.toPx() }
    // 歌手页入场：头像弹性 pop + 文字/按钮/分页错峰出现
    val enter = remember(ref.id) { Animatable(0f) }
    LaunchedEffect(ref.id, detail != null) {
        if (detail == null) {
            enter.snapTo(0f)
            return@LaunchedEffect
        }
        enter.snapTo(0f)
        if (UI.motion == MotionLevel.OFF) enter.snapTo(1f)
        else enter.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 230f))
    }
    val d = detail
    val tabTitles = listOf("热门歌曲", "全部歌曲", "专辑")
    val tabOptions = listOf("热门", "全部歌曲", "专辑")
    val countText = when (tab) {
        0 -> d?.let { "${it.hotSongs.size} 首" } ?: ""
        1 -> if (allTotal > 0) "共 $allTotal 首" else ""
        else -> albums?.let { "共 ${it.size} 张" } ?: ""
    }
    fun playHot() { d?.let { if (it.hotSongs.isNotEmpty()) Player.setQueue(it.hotSongs, 0) } }
    fun playShuffle() { d?.let { if (it.hotSongs.isNotEmpty()) Player.setQueue(it.hotSongs.shuffled(), 0) } }

    /** 三个分页的内容区（横屏放右栏 / 竖屏放下方），带方向性切换动画。 */
    @Composable
    fun TabContent(modifier: Modifier = Modifier) {
        AnimatedContent(
            targetState = tab,
            modifier = modifier.staggerReveal(enter, 0.34f, 1.10f, rise),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                if (UI.motion == MotionLevel.OFF) EnterTransition.None togetherWith ExitTransition.None
                else (slideInHorizontally(tween(420, easing = MotionTokens.ease)) { dir * it / 4 } +
                    fadeIn(tween(280, easing = MotionTokens.ease)) +
                    scaleIn(tween(420, easing = MotionTokens.ease), initialScale = 0.965f)) togetherWith
                    (slideOutHorizontally(tween(280, easing = MotionTokens.ease)) { -dir * it / 5 } +
                        fadeOut(tween(200, easing = MotionTokens.ease)) +
                        scaleOut(tween(280, easing = MotionTokens.ease), targetScale = 0.975f))
            },
            label = "artistTabContent",
        ) { which ->
            Box(Modifier.fillMaxSize()) {
                when (which) {
                    0 -> {
                        val hot = d?.hotSongs ?: emptyList()
                        if (hot.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Label("暂时没有热门歌曲", 12, color = p.muted)
                            }
                        } else if (wide) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                gridItemsIndexed(hot, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                    TrackRow(t, i, compact = true, onClick = { Player.setQueue(hot, i) })
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                listItemsIndexed(hot, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                    TrackRow(t, i, onClick = { Player.setQueue(hot, i) })
                                }
                            }
                        }
                    }
                    1 -> {
                        if (allLoading && allSongs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
                        } else if (allError != null && allSongs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Label(allError ?: "", 13, color = p.muted)
                                    Spacer(Modifier.height(10.dp))
                                    PressableCapsule(onClick = { allRetry++ }) { Label("重试", 13, FontWeight.SemiBold, color = p.accent) }
                                }
                            }
                        } else if (wide) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                gridItemsIndexed(allSongs, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                    TrackRow(t, i, compact = true, onClick = { Player.setQueue(allSongs, i) })
                                }
                                if (allSongs.isNotEmpty() && allSongs.size < allTotal) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            PressableCapsule(onClick = { loadMoreSongs() }) {
                                                Label(if (allLoadingMore) "加载中…" else "加载更多 · 已显示 ${allSongs.size} / 共 $allTotal 首", 12, FontWeight.SemiBold, color = p.accent)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                listItemsIndexed(allSongs, key = { i, t -> if (t.id != 0L) t.id else -(i + 1L) }) { i, t ->
                                    TrackRow(t, i, onClick = { Player.setQueue(allSongs, i) })
                                }
                                if (allSongs.isNotEmpty() && allSongs.size < allTotal) {
                                    item {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            PressableCapsule(onClick = { loadMoreSongs() }) {
                                                Label(if (allLoadingMore) "加载中…" else "加载更多 · 已显示 ${allSongs.size} / 共 $allTotal 首", 12, FontWeight.SemiBold, color = p.accent)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val list = albums
                        when {
                            albumsLoading && list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = p.accent)
                            }
                            albumsError != null && list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Label(albumsError ?: "", 13, color = p.muted)
                                    Spacer(Modifier.height(10.dp))
                                    PressableCapsule(onClick = { albumsRetry++ }) { Label("重试", 13, FontWeight.SemiBold, color = p.accent) }
                                }
                            }
                            list.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Label("暂时没有找到专辑", 12, color = p.muted)
                            }
                            else -> LazyVerticalGrid(
                                columns = GridCells.Adaptive(128.dp), modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                gridItems(list, key = { it.id }) { al ->
                                    AlbumCard(al, d?.name ?: ref.name) { onOpenAlbum(AlbumRef(al.id, al.name, al.cover, d?.name ?: ref.name)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 根容器消费一切未被具体控件接住的触摸：防止从歌单 / 播放页进入后，点分页条空隙或空白处
    // 穿透到下层 PlaylistScreen 的歌曲行而误切歌。
    Box(
        Modifier.fillMaxSize().background(p.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        if (wide) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding()
                    .padding(top = 8.dp, bottom = bottomPad, start = 22.dp, end = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                // —— 左：歌手资料 ——
                Column(Modifier.weight(0.36f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        BackPill(onClose)
                        Spacer(Modifier.weight(1f))
                        Label("歌手", 11, FontWeight.Medium, color = p.faint)
                    }
                    when {
                        loading -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
                        d == null -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) { Label(error ?: "加载失败", 13, color = p.muted) }
                        else -> {
                            Spacer(Modifier.height(10.dp))
                            // 头像居中独占一行，姓名/资料各占整栏宽度，长名字不被头像挤窄
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(112.dp)
                                        .graphicsLayer {
                                            val v = enter.value
                                            val s = 0.55f + 0.45f * v
                                            scaleX = s; scaleY = s
                                            alpha = (v * 1.7f).coerceIn(0f, 1f)
                                            rotationZ = (1f - v).coerceIn(0f, 1f) * -9f
                                        }
                                        .clip(CircleShape)
                                ) { CoverImage(d.avatar, 112.dp, 0, ArtworkKind.ARTIST) }
                                Spacer(Modifier.height(9.dp))
                                Label(
                                    d.name, 25, FontWeight.Bold, color = p.text, maxLines = 2, letterSpacing = (-0.3).sp,
                                    modifier = Modifier.staggerReveal(enter, 0.10f, 0.62f, rise),
                                )
                                Spacer(Modifier.height(5.dp))
                                Label(
                                    "歌手 · 专辑 ${d.albumSize} · 歌曲 ${d.musicSize}", 12, color = p.muted, maxLines = 2,
                                    modifier = Modifier.staggerReveal(enter, 0.18f, 0.72f, rise),
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                Modifier.fillMaxWidth().staggerReveal(enter, 0.26f, 0.86f, rise),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                PressableCapsule(onClick = { playHot() }) { Label("▶ 播放热门歌曲", 13, FontWeight.SemiBold, color = p.accent) }
                                Spacer(Modifier.width(8.dp))
                                PressableCapsule(onClick = { playShuffle() }) { Label("随机播放", 13, FontWeight.SemiBold, color = p.accent) }
                            }
                            if (d.brief.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Column(Modifier.fillMaxWidth().staggerReveal(enter, 0.32f, 0.98f, rise)) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
                                    Spacer(Modifier.height(10.dp))
                                    Label("歌手简介", 11, FontWeight.SemiBold, color = p.muted)
                                    Spacer(Modifier.height(6.dp))
                                    Label(d.brief, 12, color = p.muted, modifier = Modifier.fillMaxWidth())
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                // —— 右：三个分页 ——
                Column(Modifier.weight(0.64f).fillMaxHeight()) {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).staggerReveal(enter, 0.22f, 0.95f, rise),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Label(tabTitles[tab], 17, FontWeight.Bold, color = p.text)
                        Spacer(Modifier.width(8.dp))
                        Label(countText, 11, color = p.faint)
                        Spacer(Modifier.weight(1f))
                        SegmentedControl(options = tabOptions, selected = tab, onSelect = { tab = it })
                    }
                    Spacer(Modifier.height(8.dp))
                    TabContent(Modifier.fillMaxWidth().weight(1f))
                }
            }
        } else {
            // —— 竖屏 ——
            Column(Modifier.fillMaxSize().padding(top = 38.dp, bottom = bottomPad, start = 18.dp, end = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BackPill(onClose)
                    Spacer(Modifier.weight(1f))
                    Label("歌手", 11, FontWeight.Medium, color = p.faint)
                }
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
                    d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Label(error ?: "加载失败", 13, color = p.muted) }
                    else -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(96.dp)
                                    .graphicsLayer {
                                        val v = enter.value
                                        val s = 0.55f + 0.45f * v
                                        scaleX = s; scaleY = s
                                        alpha = (v * 1.7f).coerceIn(0f, 1f)
                                        rotationZ = (1f - v).coerceIn(0f, 1f) * -9f
                                    }
                                    .clip(CircleShape)
                            ) { CoverImage(d.avatar, 96.dp, 0, ArtworkKind.ARTIST) }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f).staggerReveal(enter, 0.08f, 0.68f, rise)) {
                                Label(d.name, 24, FontWeight.Bold, color = p.text, maxLines = 2)
                                Spacer(Modifier.height(5.dp))
                                Label("歌手 · 专辑 ${d.albumSize} · 歌曲 ${d.musicSize}", 12, color = p.muted)
                            }
                        }
                        if (d.brief.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Label(
                                d.brief, 12, color = p.muted, maxLines = 3,
                                modifier = Modifier.fillMaxWidth().staggerReveal(enter, 0.16f, 0.76f, rise),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.fillMaxWidth().staggerReveal(enter, 0.24f, 0.86f, rise),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PressableCapsule(onClick = { playHot() }) { Label("▶ 播放热门歌曲", 13, FontWeight.SemiBold, color = p.accent) }
                            Spacer(Modifier.width(8.dp))
                            PressableCapsule(onClick = { playShuffle() }) { Label("随机播放", 13, FontWeight.SemiBold, color = p.accent) }
                        }
                        Spacer(Modifier.height(12.dp))
                        Column(Modifier.fillMaxWidth().staggerReveal(enter, 0.30f, 0.95f, rise)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Label(tabTitles[tab], 16, FontWeight.Bold, color = p.text)
                                Spacer(Modifier.width(8.dp))
                                Label(countText, 11, color = p.faint)
                            }
                            Spacer(Modifier.height(7.dp))
                            // 竖屏宽度不够：胶囊分页条单独占一行（果冻滑块）；横屏则与标题同一行
                            SegmentedControl(options = tabOptions, selected = tab, onSelect = { tab = it })
                        }
                        Spacer(Modifier.height(8.dp))
                        TabContent(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
}

/** 歌手页「专辑」分页里的一张专辑卡片：封面 + 名称 + 年份/曲目数，点击进入专辑详情。 */
@Composable
private fun AlbumCard(al: ArtistAlbum, artistName: String, onClick: () -> Unit) {
    val p = LocalCloudyPalette.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
    ) {
        val cardW = maxWidth
        Column(Modifier.fillMaxWidth()) {
            CoverImage(al.cover, cardW, 14, ArtworkKind.ALBUM)
            Spacer(Modifier.height(6.dp))
            Label(al.name, 13, FontWeight.SemiBold, color = p.text, maxLines = 2)
            Spacer(Modifier.height(2.dp))
            val sub = listOfNotNull(
                formatYear(al.publishTime).takeIf { it.isNotBlank() },
                if (al.size > 0) "${al.size} 首" else null,
            ).joinToString(" · ")
            if (sub.isNotBlank()) Label(sub, 10, color = p.muted, maxLines = 1)
        }
    }
}

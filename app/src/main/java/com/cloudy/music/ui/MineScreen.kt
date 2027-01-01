package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MiniGeom
import com.cloudy.music.MotionTokens
import com.cloudy.music.Player
import com.cloudy.music.PlaylistInfo
import com.cloudy.music.PlaylistRef
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 我的页（Cloudy 的 ui_mine）：未登录 → 登录按钮；登录后 → 头像 / 昵称 / 会员标 /
 * 我的歌单（创建的 + 收藏的）/ 我喜欢 / 最近播放。
 */
@Composable
fun MineScreen() {
    val p = LocalCloudyPalette.current
    val scope = rememberCoroutineScope()
    val profile = Account.profile
    val wideLayout = LocalWideLayout.current
    // 横屏：迷你播放器出现时内容动画上推留位，播放器隐藏后回落；竖屏维持原来的固定底部留白。
    val miniShown = Player.current != null
    val bottomPad by animateDpAsState(
        targetValue = if (wideLayout) { if (miniShown) 72.dp else 10.dp } else 84.dp,
        animationSpec = tween(com.cloudy.music.MotionTokens.PANE, easing = com.cloudy.music.MotionTokens.ease),
        label = "mineBottomInset",
    )

    @Composable fun Header() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("我的", 30, FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f))
            Icon(
                Icons.Rounded.Settings, "设置",
                tint = p.text,
                modifier = Modifier.size(28.dp).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        UI.settingsOpen = true
                    },
            )
        }
    }

    @Composable fun AccountArea(modifier: Modifier = Modifier, fill: Boolean = false) {
        if (profile == null) {
            // 未登录
            Column(
                modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (fill) Arrangement.Center else Arrangement.Top,
            ) {
                Label("还没有登录", 18, FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Label("登录后可以看我的歌单、我喜欢的音乐，和会员信息", 12, color = p.muted)
                Spacer(Modifier.height(14.dp))
                PressableCapsule(onClick = { UI.loginDialogOpen = true }) { Label("登录网易云音乐", 13, FontWeight.SemiBold, p.accent) }
                Spacer(Modifier.height(6.dp))
                Label("登录后，每日推荐与歌单将根据你的口味生成", 11, color = p.faint)
            }
            return
        }

        // 账号卡片做液态玻璃：半透明渐变底 + 渐变高光描边
        val cardShape = RoundedCornerShape(Corners.pane.dp)
        val cardFill = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0x38FFFFFF), Color(0x14FFFFFF), Color(0x0AFFFFFF), Color(0x1CFFFFFF),
            ) else listOf(
                Color(0xF2FFFFFF), Color(0xD9FFFFFF), Color(0xCCFFFFFF), Color(0xE6FFFFFF),
            ),
            start = Offset(0f, 0f),
            end = Offset(900f, 300f),
        )
        val cardEdge = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0x66FFFFFF), Color(0x14FFFFFF), Color(0x2EFFFFFF), Color(0x4DFFFFFF),
            ) else listOf(
                Color(0xFFFFFFFF), Color(0x66FFFFFF), Color(0x99FFFFFF), Color(0xE6FFFFFF),
            ),
            start = Offset(0f, 0f),
            end = Offset(900f, 300f),
        )
        // 主力版：液态玻璃表面（Apple Liquid Glass 风格）；兼容版：原来的渐变玻璃
        val surface = if (LiquidGlass.enabled) Modifier.liquidGlass(corner = Corners.pane.dp, intensity = 1.1f)
        else Modifier.clip(cardShape).background(cardFill).border(1.dp, cardEdge, cardShape)
        Column(
            modifier.fillMaxWidth().then(surface).padding(16.dp),
            verticalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.Top,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(profile.avatar, 56.dp, 28)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label(profile.nickname, 18, FontWeight.Bold, maxLines = 1)
                    Label("UID ${profile.uid}", 11, color = p.faint)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (Account.vip.isNotEmpty()) {
                    val m = Account.vip.first()
                    Box(
                        Modifier.clip(RoundedCornerShape(5.dp)).background(p.accent.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Label(m.name, 10, FontWeight.Bold, p.accent, maxLines = 1)
                    }
                    Spacer(Modifier.width(6.dp))
                    Label("Lv.${m.level}", 10, FontWeight.Bold, p.accent, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    val dateText = if (m.expires > 0) {
                        "到期 " + java.text.SimpleDateFormat("yyyy-MM-dd").format(java.util.Date(m.expires))
                    } else "长期有效"
                    Label(dateText, 11, FontWeight.Normal, p.muted, modifier = Modifier.weight(1f), maxLines = 1)
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(10.dp))
                Label("退出登录", 11, FontWeight.Medium, p.muted, modifier = Modifier.clickable {
                    Account.logout()
                })
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction("我喜欢的音乐", Modifier.weight(1f)) { UI.playlistOpen = PlaylistRef(-1, "我喜欢的音乐") }
                BigAction("最近播放", Modifier.weight(1f)) { UI.playlistOpen = PlaylistRef(-2, "最近播放") }
            }
        }
    }

    @Composable fun PlaylistsHeader() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("我的歌单", 16, FontWeight.Bold, modifier = Modifier.weight(1f))
            Label("刷新", 11, color = p.muted, modifier = Modifier.clickable {
                scope.launch { withContext(Dispatchers.IO) { Account.refresh() } }
            })
        }
    }

    @Composable fun Playlists(modifier: Modifier = Modifier, even: Boolean = false) {
        if (Account.loading) {
            Box(modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(color = p.accent, modifier = Modifier.size(24.dp))
            }
        } else if (Account.error != null) {
            Label("加载失败：${Account.error}", 12, color = p.muted, modifier = modifier)
        } else {
            val mine = Account.playlists.filter { it.own || it.specialType != 0 }
            val saved = Account.playlists.filter { !it.own && it.specialType == 0 }
            val rowCount = mine.size + saved.size + if (saved.isNotEmpty()) 1 else 0
            if (even && rowCount in 1..5) {
                // 横屏：歌单行等分右栏高度，铺满不留大片空白
                Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    mine.forEach { pl ->
                        PlaylistRow(pl, Modifier.weight(1f)) { UI.playlistOpen = PlaylistRef(pl.id, pl.name) }
                    }
                    if (saved.isNotEmpty()) {
                        Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) {
                            Label("收藏的歌单", 13, FontWeight.Bold, p.muted)
                        }
                        saved.forEach { pl ->
                            PlaylistRow(pl, Modifier.weight(1f)) { UI.playlistOpen = PlaylistRef(pl.id, pl.name) }
                        }
                    }
                }
            } else {
                LazyColumn(modifier.fillMaxSize()) {
                    items(mine.size) { i -> PlaylistRow(mine[i]) { UI.playlistOpen = PlaylistRef(mine[i].id, mine[i].name) } }
                    if (saved.isNotEmpty()) {
                        item { Spacer(Modifier.height(10.dp)); Label("收藏的歌单", 13, FontWeight.Bold, p.muted) }
                        items(saved.size) { i -> PlaylistRow(saved[i]) { UI.playlistOpen = PlaylistRef(saved[i].id, saved[i].name) } }
                    }
                }
            }
        }
    }

    if (wideLayout) {
        // 横屏：左栏账号信息，右栏歌单列表（各自独立布局，不依赖底部导航）
        Row(
            Modifier.fillMaxSize().padding(top = 12.dp, bottom = bottomPad, start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.weight(0.95f).fillMaxHeight()) {
                Header()
                Spacer(Modifier.height(12.dp))
                // 横屏：账号卡片撑满左栏剩余高度
                AccountArea(Modifier.weight(1f), fill = true)
            }
            Column(Modifier.weight(1.05f).fillMaxHeight()) {
                if (profile != null) {
                    PlaylistsHeader()
                    Spacer(Modifier.height(6.dp))
                    // 横屏：歌单行等分右栏高度
                    Playlists(Modifier.weight(1f), even = true)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(top = 42.dp, bottom = bottomPad, start = 16.dp, end = 16.dp)) {
            Header()
            Spacer(Modifier.height(12.dp))
            AccountArea()
            if (profile != null) {
                Spacer(Modifier.height(10.dp))
                PlaylistsHeader()
                Spacer(Modifier.height(6.dp))
                Playlists(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BigAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalCloudyPalette.current
    Box(
        modifier.height(42.dp).clip(RoundedCornerShape(Corners.card.dp)).background(p.hover)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Label(text, 12, FontWeight.SemiBold, p.text) }
}

@Composable
private fun PlaylistRow(pl: PlaylistInfo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalCloudyPalette.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(Corners.card.dp))
            .clickable(onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(pl.cover, 46.dp, Corners.small)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Label(pl.name, 14, FontWeight.SemiBold, maxLines = 1)
            Label("${pl.trackCount} 首 · 播放 ${pl.playCount}", 11, color = p.muted, maxLines = 1)
        }
        Icon(Icons.Rounded.PlayArrow, null, tint = p.muted, modifier = Modifier.size(22.dp).clickable(onClick = onClick))
    }
}

/**
 * 歌单曲目页：点歌单 / 我喜欢的音乐 / 最近播放 打开。
 * -1 我喜欢的音乐 → NetEase.likedIds → song detail 批量拉
 * -2 最近播放 → 暂无（提示）
 */
@Composable
fun PlaylistScreen(ref: PlaylistRef, onClose: () -> Unit) {
    val p = LocalCloudyPalette.current
    var tracks by remember(ref.id) { mutableStateOf<List<com.cloudy.music.Track>>(emptyList()) }
    var loading by remember(ref.id) { mutableStateOf(true) }
    var err by remember(ref.id) { mutableStateOf<String?>(null) }
    var firstLoad by remember(ref.id) { mutableStateOf(true) }

    // 是否是自己创建、可编辑的普通歌单（「我喜欢的音乐」/ 他人歌单 / 最近播放不可改名删除）
    val info = Account.playlists.firstOrNull { it.id == ref.id || (ref.id == -1L && it.specialType == 5) }
    val editable = ref.id > 0L && info?.own == true && info.specialType == 0
    var title by remember(ref.id) { mutableStateOf(info?.name?.ifBlank { ref.name } ?: ref.name) }
    var description by remember(ref.id) { mutableStateOf(info?.description ?: "") }
    LaunchedEffect(info?.name) { if (!info?.name.isNullOrBlank()) title = info.name }
    LaunchedEffect(info?.description) { if (info != null) description = info.description }
    var editOpen by remember(ref.id) { mutableStateOf(false) }
    val menuCtx = if (editable) com.cloudy.music.SongMenuContext(ref.id, title, true) else null

    // 账号歌单有增删改（UI.playlistRevision 变化）时自动重新拉取当前曲目
    LaunchedEffect(ref.id, UI.playlistRevision) {
        if (firstLoad) loading = true
        err = null
        try {
            tracks = withContext(Dispatchers.IO) {
                when (ref.id) {
                    -1L -> {
                        // 我喜欢的音乐：优先用账号里的「我喜欢的音乐」歌单本身（specialType=5）拉曲目，
                        // 与普通歌单走同一接口，顺序与网易云里看到的一致（最新喜欢的在最上面）。
                        val likedId = Account.playlists.firstOrNull { it.specialType == 5 }?.id
                        if (likedId != null) {
                            com.cloudy.music.NetEase.playlist(likedId).second
                        } else {
                            val uid = Account.profile?.uid ?: return@withContext emptyList()
                            val ids = com.cloudy.music.NetEase.likedIds(uid)
                            com.cloudy.music.NetEase.songsByIds(ids)
                        }
                    }
                    -2L -> emptyList()
                    else -> com.cloudy.music.NetEase.playlist(ref.id).second
                }
            }
        } catch (e: Exception) { err = e.message }
        loading = false
        firstLoad = false
    }

    val wideLayout = LocalWideLayout.current
    // 歌单详情页底部为迷你播放器留位（播放时出现，避免盖住最后一首歌）
    val miniShown = Player.current != null
    val bottomPad by animateDpAsState(
        targetValue = when {
            miniShown -> if (wideLayout) 84.dp else 86.dp
            wideLayout -> 12.dp
            else -> 20.dp
        },
        animationSpec = tween(320),
        label = "playlistBottomPad",
    )
    Box(Modifier.fillMaxSize().background(p.bg).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
        Column(
            Modifier.fillMaxSize()
                .then(if (wideLayout) Modifier.statusBarsPadding() else Modifier)
                .padding(
                    top = if (wideLayout) 10.dp else 40.dp,
                    bottom = bottomPad,
                    start = 16.dp, end = 16.dp,
                )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("‹ 返回", 15, FontWeight.SemiBold, color = p.accent, modifier = Modifier.clickable { onClose() })
                Spacer(Modifier.weight(1f))
                if (editable) {
                    PressableCapsule(onClick = { editOpen = true }) {
                        Label("编辑歌单", 12, FontWeight.SemiBold, color = p.accent)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Label("${tracks.size} 首", 11, color = p.faint)
            }
            Spacer(Modifier.height(6.dp))
            Label(title, 24, FontWeight.Bold, maxLines = 1, letterSpacing = (-0.4).sp)
            if (description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Label(description, 12, color = p.muted, maxLines = 2)
            }
            if (editable) {
                Spacer(Modifier.height(3.dp))
                Label("点歌曲行尾「⋯」可无需播放直接移出本歌单 / 收藏到其他歌单；右上角「编辑歌单」可改名、改简介或删除", 10, color = p.faint, maxLines = 2)
            }
            Spacer(Modifier.height(8.dp))
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = p.accent)
                }
                err != null -> Label("加载失败：$err", 12, color = p.muted)
                tracks.isEmpty() -> Label(if (ref.id == -2L) "最近播放（暂无数据）" else "这个歌单还没有歌，去首页 / 歌手页点歌曲行尾「⋯」收藏进来吧", 13, color = p.muted)
                wideLayout -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 横屏：两列展示歌曲，把左侧歌单栏让出来的宽度用满
                    itemsIndexed(tracks) { i, t ->
                        TrackRow(t, i, menuContext = menuCtx, onClick = { com.cloudy.music.Player.setQueue(tracks, i) })
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(tracks.size) { i ->
                        TrackRow(tracks[i], i, menuContext = menuCtx, onClick = { com.cloudy.music.Player.setQueue(tracks, i) })
                    }
                }
            }
        }
        // 迷你播放器由 Root 层全局单实例绘制（普通页面 / 歌单页共用同一个，随页面状态平滑移动）
        // 这里只负责通过 bottomPad 给底部迷你播放器留出空间
        if (editOpen) {
            PlaylistEditDialog(
                id = ref.id,
                initialName = title,
                initialDesc = description,
                onDismiss = { editOpen = false },
                onSaved = { n, d -> title = n; description = d; editOpen = false },
                onDeleted = { editOpen = false; onClose() },
            )
        }
    }
}

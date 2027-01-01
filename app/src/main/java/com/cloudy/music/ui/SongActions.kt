package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cloudy.music.Account
import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 圆角半透明风格的输入框（歌曲操作面板新建歌单、编辑歌单弹窗共用）。 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val p = LocalCloudyPalette.current
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .heightIn(min = if (singleLine) 44.dp else 88.dp)
            .clip(shape).background(p.hover).border(1.dp, p.hairline, shape),
        textStyle = TextStyle(color = p.text, fontSize = 14.sp, fontFamily = CloudySans),
        cursorBrush = SolidColor(p.accent),
        singleLine = singleLine,
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (singleLine) 11.dp else 9.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Label(placeholder, 13, color = p.muted)
                inner()
            }
        },
    )
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.4f), modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(title, 14, FontWeight.SemiBold, color = if (enabled) p.text else p.muted, maxLines = 2)
            Spacer(Modifier.height(1.dp))
            Label(subtitle, 11, color = p.muted, maxLines = 2)
        }
    }
}

/**
 * 全局歌曲操作面板：从任意歌曲行尾的「⋯」打开。
 *  · 喜欢 / 取消喜欢（红心）——不播放也能点；
 *  · 收藏到歌单：列出自己创建的可编辑歌单，点一下加入 / 再点一下移出；支持当场新建歌单并收藏；
 *  · 如果是在自建歌单详情页内打开，还能直接把这首歌「从本歌单移除」。
 * 全程不需要先播放歌曲。
 */
@Composable
fun SongActionHost() {
    val track = UI.songMenuTrack ?: return
    val p = LocalCloudyPalette.current
    val wide = LocalWideLayout.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pushPx = with(density) { 46.dp.toPx() }
    var mode by remember(track.id) { mutableStateOf(0) } // 0 操作 / 1 收藏到歌单
    var closing by remember(track.id) { mutableStateOf(false) }
    val enter = remember(track.id) { Animatable(0f) }
    LaunchedEffect(track.id) {
        enter.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 330f))
    }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            enter.animateTo(0f, tween(150))
            UI.songMenuTrack = null
            UI.songMenuContext = null
        }
    }

    val log = Account.loggedIn
    var liking by remember(track.id) { mutableStateOf(false) }
    var removing by remember(track.id) { mutableStateOf(false) }

    // —— 收藏到歌单页的状态 ——
    var membership by remember(track.id) { mutableStateOf<Set<Long>?>(null) }
    var membershipLoading by remember(track.id) { mutableStateOf(false) }
    var togglingPid by remember(track.id) { mutableStateOf<Long?>(null) }
    var creating by remember(track.id) { mutableStateOf(false) }
    var newName by remember(track.id) { mutableStateOf("") }
    var creatingBusy by remember(track.id) { mutableStateOf(false) }
    val playlistSize = Account.playlists.size
    LaunchedEffect(mode, track.id, playlistSize) {
        if (mode == 1 && membership == null && Account.loggedIn) {
            membershipLoading = true
            val ids = Account.editablePlaylists().map { it.id }
            val found = withContext(Dispatchers.IO) {
                coroutineScope {
                    ids.map { pid ->
                        async {
                            runCatching { NetEase.playlist(pid).second.any { it.id == track.id } }
                                .getOrDefault(false).let { if (it) pid else null }
                        }
                    }.awaitAll().filterNotNull().toSet()
                }
            }
            membership = found
            membershipLoading = false
        }
    }

    val shape = if (wide) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = enter.value.coerceIn(0f, 1f) }
            .background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
        contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
    ) {
        Column(
            (if (wide) Modifier.width(446.dp) else Modifier.fillMaxWidth())
                .graphicsLayer {
                    val v = enter.value
                    translationY = (1f - v).coerceAtLeast(0f) * pushPx
                }
                .clip(shape).background(p.pane).border(1.dp, p.hairline, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(horizontal = 18.dp, vertical = 15.dp)
        ) {
            // 顶部：歌曲信息
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(track.cover, 46.dp, 11)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label(track.name, 15, FontWeight.Bold, color = p.text, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Label(track.artists + if (track.album.isNotBlank()) " · ${track.album}" else "", 11, color = p.muted, maxLines = 1)
                }
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(999.dp)).clickable {
                        if (mode == 1) mode = 0 else close()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (mode == 1) Icons.Rounded.Close else Icons.Rounded.Close, if (mode == 1) "关闭" else "关闭", tint = p.muted, modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.height(9.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
            Spacer(Modifier.height(5.dp))

            if (mode == 0) {
                val liked = track.id in Account.likedIds
                val ctx = UI.songMenuContext
                ActionRow(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    title = if (liked) "取消喜欢" else "喜欢",
                    subtitle = if (liked) "从「我喜欢的音乐」移出（红心）" else "加入「我喜欢的音乐」（红心）· 无需播放",
                    tint = if (liked) Color(0xFFFF6B70) else p.accent,
                    enabled = !liking,
                ) {
                    if (!log) {
                        Player.toast = "请先登录网易云账号"
                    } else if (!liking) {
                        liking = true
                        scope.launch {
                            val was = liked
                            val ok = Account.toggleLike(track.id)
                            liking = false
                            if (ok) {
                                UI.playlistRevision++
                                Player.toast = if (was) "已取消喜欢" else "已加入「我喜欢的音乐」"
                                close()
                            } else Player.toast = "操作失败，请检查网络后重试"
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
                ActionRow(
                    icon = Icons.Rounded.PlaylistAdd,
                    title = "收藏到歌单…",
                    subtitle = "选择自建歌单加入 / 移出，或当场新建歌单并收藏",
                    tint = p.accent,
                ) {
                    if (!log) Player.toast = "请先登录网易云账号"
                    else mode = 1
                }
                if (ctx?.editable == true) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
                    ActionRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "从《${ctx.playlistName}》移除",
                        subtitle = "只把这个歌单里的这首歌移出，无需播放",
                        tint = Color(0xFFFF6B70),
                        enabled = !removing,
                    ) {
                        if (!removing) {
                            removing = true
                            scope.launch {
                                val ok = Account.removeSongFromPlaylist(ctx.playlistId, track.id)
                                removing = false
                                if (ok) {
                                    UI.playlistRevision++
                                    Player.toast = "已从《${ctx.playlistName}》移除"
                                    close()
                                } else Player.toast = "移出失败，请检查网络或登录状态"
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PressableCapsule(onClick = { close() }) { Label("取消", 13, FontWeight.SemiBold, color = p.muted) }
                }
            } else {
                // —— 收藏到歌单 ——
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Label(
                        "‹ 返回", 13, FontWeight.SemiBold, color = p.accent,
                        modifier = Modifier.clickable { mode = 0 }.padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                    )
                    Label("收藏到歌单", 14, FontWeight.Bold, color = p.text)
                    Spacer(Modifier.weight(1f))
                    val cp = playlistSize
                    Label(if (membershipLoading) "检查中…" else "点击切换加入 / 移出", 10, color = p.muted)
                }
                Spacer(Modifier.height(4.dp))
                if (!log) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Label("登录后才能管理自己的歌单", 13, color = p.muted)
                        Spacer(Modifier.height(10.dp))
                        PressableCapsule(onClick = { UI.loginDialogOpen = true; close() }) { Label("去登录", 13, FontWeight.SemiBold, color = p.accent) }
                    }
                } else {
                    val lists = Account.editablePlaylists()
                    if (membershipLoading) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = p.accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Label("正在核对这首歌已在哪些歌单里…", 11, color = p.muted)
                        }
                    } else if (lists.isEmpty()) {
                        Label("还没有自建歌单，可以在下面新建一个并收藏这首歌。", 12, color = p.muted, modifier = Modifier.padding(vertical = 10.dp))
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (wide) 250.dp else 310.dp)) {
                            items(lists, key = { it.id }) { pl ->
                                val cur = membership
                                val inList = cur?.contains(pl.id) == true
                                val busyThis = togglingPid == pl.id
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = cur != null && togglingPid == null) {
                                            if (cur == null) return@clickable
                                            val wasIn = pl.id in cur
                                            togglingPid = pl.id
                                            scope.launch {
                                                val ok = if (wasIn) Account.removeSongFromPlaylist(pl.id, track.id)
                                                else Account.addSongToPlaylist(pl.id, track.id)
                                                togglingPid = null
                                                if (ok) {
                                                    membership = if (wasIn) cur - pl.id else cur + pl.id
                                                    UI.playlistRevision++
                                                    Player.toast = if (wasIn) "已从《${pl.name}》移除" else "已收藏到《${pl.name}》"
                                                } else Player.toast = "操作失败，请检查网络或登录状态"
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverImage(pl.cover, 40.dp, 10)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Label(pl.name, 13, FontWeight.SemiBold, color = p.text, maxLines = 1)
                                        Spacer(Modifier.height(1.dp))
                                        Label(
                                            if (cur == null) "${pl.trackCount} 首 · 正在检查…"
                                            else "${pl.trackCount} 首 · " + if (inList) "已收藏，点击移出" else "未收藏，点击加入",
                                            10, color = p.muted, maxLines = 1,
                                        )
                                    }
                                    when {
                                        busyThis -> CircularProgressIndicator(Modifier.size(18.dp), color = p.accent, strokeWidth = 2.dp)
                                        inList -> Icon(Icons.Rounded.CheckCircle, "已收藏", tint = p.accent, modifier = Modifier.size(23.dp))
                                        else -> Icon(Icons.Rounded.AddCircleOutline, "加入歌单", tint = p.muted, modifier = Modifier.size(23.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (!creating) {
                        PressableCapsule(onClick = { creating = true }) {
                            Label("＋ 新建歌单并收藏", 13, FontWeight.SemiBold, color = p.accent)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            GlassTextField(
                                value = newName,
                                onValueChange = { if (it.length <= 40) newName = it },
                                placeholder = "输入新歌单名称",
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            PressableCapsule(onClick = {
                                val nm = newName.trim()
                                if (creatingBusy) return@PressableCapsule
                                if (nm.isEmpty()) { Player.toast = "请输入歌单名称"; return@PressableCapsule }
                                creatingBusy = true
                                scope.launch {
                                    val id = Account.createPlaylist(nm)
                                    if (id == null) {
                                        creatingBusy = false
                                        Player.toast = "新建歌单失败，请检查登录状态或网络"
                                    } else {
                                        val added = Account.addSongToPlaylist(id, track.id)
                                        creatingBusy = false
                                        UI.playlistRevision++
                                        membership = (membership ?: emptySet()) + id
                                        newName = ""
                                        creating = false
                                        Player.toast = if (added) "已新建《$nm》并收藏" else "歌单《$nm》已创建，但添加歌曲失败"
                                    }
                                }
                            }) {
                                Label(if (creatingBusy) "创建中…" else "创建并收藏", 12, FontWeight.SemiBold, color = p.accent)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Label("取消新建", 11, color = p.muted, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !creatingBusy) { creating = false; newName = "" }.padding(vertical = 4.dp, horizontal = 2.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PressableCapsule(onClick = { close() }) { Label("完成", 13, FontWeight.SemiBold, color = p.accent) }
                    }
                }
            }
        }
    }
}

/**
 * 编辑歌单弹窗：修改歌单名称 / 简介，或删除整个自建歌单。
 * 由歌单详情页右上角「编辑歌单」打开；保存后同步到网易云并刷新账号歌单。
 */
@Composable
fun PlaylistEditDialog(
    id: Long,
    initialName: String,
    initialDesc: String,
    onDismiss: () -> Unit,
    onSaved: (String, String) -> Unit,
    onDeleted: () -> Unit,
) {
    val p = LocalCloudyPalette.current
    val scope = rememberCoroutineScope()
    var name by remember(id) { mutableStateOf(initialName) }
    var desc by remember(id) { mutableStateOf(initialDesc) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 440.dp).clip(RoundedCornerShape(24.dp))
                    .background(p.pane).border(1.dp, p.hairline, RoundedCornerShape(24.dp))
                    .padding(20.dp).verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("编辑歌单", 18, FontWeight.Bold, color = p.text)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(999.dp)).clickable(enabled = !busy) { onDismiss() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "关闭", tint = p.muted, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Label("歌单名称", 12, FontWeight.SemiBold, color = p.muted)
                Spacer(Modifier.height(6.dp))
                GlassTextField(value = name, onValueChange = { if (it.length <= 40) { name = it; error = null } }, placeholder = "歌单名称")
                Spacer(Modifier.height(12.dp))
                Label("歌单简介", 12, FontWeight.SemiBold, color = p.muted)
                Spacer(Modifier.height(6.dp))
                GlassTextField(value = desc, onValueChange = { if (it.length <= 300) { desc = it; error = null } }, placeholder = "写点歌单简介（可留空）", singleLine = false)
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Label(error ?: "", 12, color = Color(0xFFFF6B70))
                }
                Spacer(Modifier.height(16.dp))
                if (!confirmDelete) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Label(
                            "删除歌单", 13, FontWeight.SemiBold, color = Color(0xFFFF6B70),
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(enabled = !busy) { confirmDelete = true }.padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        PressableCapsule(onClick = { if (!busy) onDismiss() }) { Label("取消", 13, FontWeight.SemiBold, color = p.muted) }
                        Spacer(Modifier.width(8.dp))
                        PressableCapsule(onClick = {
                            if (busy) return@PressableCapsule
                            val nm = name.trim()
                            if (nm.isEmpty()) { error = "歌单名称不能为空"; return@PressableCapsule }
                            if (nm == initialName && desc.trim() == initialDesc) { Player.toast = "没有修改内容"; return@PressableCapsule }
                            busy = true
                            scope.launch {
                                val ok = Account.updatePlaylistInfo(id, initialName, nm, initialDesc, desc.trim())
                                busy = false
                                if (ok) {
                                    UI.playlistRevision++
                                    Player.toast = "歌单已更新"
                                    onSaved(nm, desc.trim())
                                } else error = "保存失败，请检查登录状态或网络后重试"
                            }
                        }) { Label(if (busy) "保存中…" else "保存修改", 13, FontWeight.SemiBold, color = p.accent) }
                    }
                } else {
                    Label("确定删除《$initialName》吗？删除后不可恢复。", 13, color = p.text)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        PressableCapsule(onClick = { if (!busy) confirmDelete = false }) { Label("再想想", 13, FontWeight.SemiBold, color = p.muted) }
                        Spacer(Modifier.width(8.dp))
                        PressableCapsule(onClick = {
                            if (busy) return@PressableCapsule
                            busy = true
                            scope.launch {
                                val ok = Account.deletePlaylist(id)
                                busy = false
                                if (ok) {
                                    UI.playlistRevision++
                                    Player.toast = "歌单已删除"
                                    onDeleted()
                                } else error = "删除失败，请检查登录状态或网络后重试"
                            }
                        }) { Label(if (busy) "删除中…" else "确认删除", 13, FontWeight.SemiBold, color = Color(0xFFFF6B70)) }
                    }
                }
            }
        }
    }
}

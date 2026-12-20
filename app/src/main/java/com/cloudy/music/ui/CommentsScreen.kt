package com.cloudy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.HotComment
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 二级「全部评论」页：最热评论 + 最新评论，可上下滑动；
 * 登录账号可点赞/取消点赞，底部输入框以当前账号发评论。
 */
@Composable
fun CommentsScreen(onClose: () -> Unit) {
    val songId = Player.current?.id ?: return
    val scope = rememberCoroutineScope()
    var hot by remember(songId) { mutableStateOf<List<HotComment>>(emptyList()) }
    var latest by remember(songId) { mutableStateOf<List<HotComment>>(emptyList()) }
    var total by remember(songId) { mutableStateOf(0) }
    var loading by remember(songId) { mutableStateOf(true) }
    var error by remember(songId) { mutableStateOf<String?>(null) }
    var input by remember(songId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        val page = withContext(Dispatchers.IO) { runCatching { NetEase.commentPage(songId, 50) }.getOrNull() }
        if (page != null) {
            hot = page.hot
            latest = page.latest
            total = page.total
            error = null
        } else {
            error = "评论加载失败，请检查网络"
        }
        loading = false
    }

    LaunchedEffect(songId) { reload() }
    LaunchedEffect(tip) {
        if (tip != null) { delay(2600); tip = null }
    }

    fun toggleLike(c: HotComment) {
        val target = !c.isLiked
        val prevHot = hot
        val prevLatest = latest
        fun upd(list: List<HotComment>) = list.map {
            if (it.id == c.id) it.copy(isLiked = target, liked = (it.liked + if (target) 1 else -1).coerceAtLeast(0)) else it
        }
        hot = upd(hot)
        latest = upd(latest)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { NetEase.likeComment(songId, c.id, target) }.getOrDefault(false)
            }
            if (ok) {
                reload()
            } else {
                hot = prevHot
                latest = prevLatest
                tip = if (target) "点赞失败" else "取消点赞失败"
            }
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        if (!Account.loggedIn) { UI.loginDialogOpen = true; return }
        sending = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { NetEase.addComment(songId, text) } }
            result.onSuccess { posted ->
                input = ""
                val page = withContext(Dispatchers.IO) { runCatching { NetEase.commentPage(songId, 50) }.getOrNull() }
                if (page != null) {
                    hot = page.hot
                    val list = page.latest
                    latest = if (posted.id == 0L || list.none { it.id == posted.id }) listOf(posted) + list else list
                    total = maxOf(page.total, hot.size + latest.size)
                } else {
                    latest = listOf(posted) + latest
                    total += 1
                }
                tip = "评论已发布"
            }.onFailure { tip = it.message ?: "评论发送失败" }
            sending = false
        }
    }

    val wideLayout = LocalWideLayout.current
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F1014)).imePadding()
            .then(if (wideLayout) Modifier.statusBarsPadding() else Modifier)
            .padding(top = if (wideLayout) 10.dp else 28.dp, bottom = 10.dp),
    ) {
        // 顶栏
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.ArrowBack, "返回",
                tint = Color.White, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(999.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
            )
            Spacer(Modifier.width(12.dp))
            Label("评论", 19, FontWeight.Bold, Color.White, letterSpacing = (-0.2).sp)
            Spacer(Modifier.width(8.dp))
            Label(if (total > 0) "$total" else "", 12, FontWeight.Normal, Color.White.copy(alpha = 0.4f))
            Spacer(Modifier.weight(1f))
            Label("刷新", 12, FontWeight.Medium, Color.White.copy(alpha = 0.55f), modifier = Modifier.clickable {
                loading = true
                scope.launch { reload() }
            })
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (loading && hot.isEmpty() && latest.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                    }
                }
            }
            if (error != null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Label(error!!, 12, FontWeight.Normal, Color(0xFFFF8A8A))
                    }
                }
            }
            if (hot.isNotEmpty()) {
                item {
                    Text(
                        "最热评论", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                        fontFamily = CloudySans, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 2.dp),
                    )
                }
                items(hot.size) { i ->
                    FullCommentRow(hot[i], onLike = { toggleLike(hot[i]) })
                }
            }
            if (latest.isNotEmpty()) {
                item {
                    Text(
                        "最新评论", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp,
                        fontFamily = CloudySans, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 2.dp),
                    )
                }
                items(latest.size) { i ->
                    FullCommentRow(latest[i], onLike = { toggleLike(latest[i]) })
                }
            }
            if (!loading && hot.isEmpty() && latest.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        Label("还没有评论，来说两句吧", 13, FontWeight.Normal, Color.White.copy(alpha = 0.45f))
                    }
                }
            }
        }

        if (tip != null) {
            Box(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(Corners.capsule.dp))
                        .background(Color(0xCC000000)).padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Label(tip!!, 11, FontWeight.Medium, Color.White.copy(alpha = 0.9f))
                }
            }
        }

        // 底部输入栏
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(Corners.pane.dp))
                .background(Color(0x1FFFFFFF)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                BasicTextField(
                    value = input,
                    onValueChange = { if (it.length <= 140) input = it },
                    maxLines = 3,
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = CloudySans),
                    cursorBrush = SolidColor(Color(0xFFFF6B70)),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (input.isEmpty()) {
                    Label(
                        if (Account.loggedIn) "写评论…" else "登录后发表评论",
                        13, FontWeight.Normal, Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.clickable {
                            if (!Account.loggedIn) UI.loginDialogOpen = true
                        },
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            val canSend = input.isNotBlank() && !sending && Account.loggedIn
            Label(
                if (sending) "发送中…" else "发送",
                13, FontWeight.Bold,
                if (canSend) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.clickable { if (canSend) send() },
            )
        }
    }
}

@Composable
private fun FullCommentRow(c: HotComment, onLike: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CoverImage(c.avatar, 34.dp, 17)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(c.user, 12, FontWeight.Medium, Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.weight(1f), maxLines = 1)
                if (c.timeStr.isNotBlank()) {
                    Label(c.timeStr, 10, FontWeight.Normal, Color.White.copy(alpha = 0.35f), maxLines = 1)
                }
            }
            Spacer(Modifier.height(4.dp))
            Label(c.content, 13, FontWeight.Normal, Color.White.copy(alpha = 0.92f), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(Corners.capsule.dp)).clickable { onLike() }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (c.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (c.isLiked) "取消点赞" else "点赞",
                        tint = if (c.isLiked) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.42f),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Label(
                        fmtLikedCount(c.liked), 11, FontWeight.Normal,
                        if (c.isLiked) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}

private fun fmtLikedCount(n: Int): String = when {
    n >= 10000 -> "%.1f万".format(n / 10000f)
    else -> n.toString()
}

package com.cloudy.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Prefs
import com.cloudy.music.SearchState
import com.cloudy.music.Track
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HISTORY_KEY = "search_history"

/**
 * 首页顶部的搜索小组件（照 Cloudy 的 searchField + suggest popup）：
 * 点一下从下方「抽屉」一样滑下来 —— 搜索历史、热搜榜、猜你喜欢；打字回车出结果。
 * 不是一个单独的页面（首页就是搜索的入口）。
 */
@Composable
fun HomeSearchWidget(modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val open = UI.searchOpen

    fun remember(q: String) {
        if (q.isBlank()) return
        val cur = Prefs.getStringList(HISTORY_KEY).toMutableList()
        cur.remove(q); cur.add(0, q)
        val out = cur.take(12)
        Prefs.putStringList(HISTORY_KEY, out)
        SearchState.history = out
    }

    fun submit(text: String = SearchState.query) {
        val q = text.trim()
        if (q.isEmpty()) return
        SearchState.query = q
        SearchState.submitted = true
        SearchState.loading = true
        SearchState.error = null
        scope.launch {
            try {
                SearchState.results = withContext(Dispatchers.IO) { NetEase.search(q) }
            } catch (e: Exception) {
                SearchState.error = e.message
                SearchState.results = emptyList()
            }
            SearchState.loading = false
            remember(q)
        }
    }

    // 首次打开抽屉时加载热搜 / 猜你喜欢 / 历史
    LaunchedEffect(open) {
        if (open && !SearchState.loadedExtras) {
            SearchState.history = Prefs.getStringList(HISTORY_KEY)
            val hots = withContext(Dispatchers.IO) { runCatching { NetEase.hotSearch() }.getOrDefault(emptyList()) }
            val picks = withContext(Dispatchers.IO) { runCatching { NetEase.personalizedPlaylists(6) }.getOrDefault(emptyList()) }
            SearchState.hots = hots
            SearchState.picks = picks
            SearchState.loadedExtras = true
        }
        if (open) runCatching { focusRequester.requestFocus() }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        // —— 搜索框本体 ——
        Row(
            Modifier.fillMaxWidth().height(46.dp)
                .clip(RoundedCornerShape(Corners.capsule.dp))
                .background(p.pane)
                .border(1.dp, if (open) p.accent.copy(alpha = 0.6f) else p.hairline, RoundedCornerShape(Corners.capsule.dp))
                .padding(horizontal = 14.dp)
                .then(if (!open) Modifier.clickable { UI.searchOpen = true } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = if (open) p.accent else p.muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            if (!open) {
                Label("搜索歌曲、歌手、播客", 14, color = p.muted, modifier = Modifier.weight(1f))
            } else {
                BasicTextField(
                    value = SearchState.query,
                    onValueChange = { SearchState.query = it; if (it.isEmpty()) SearchState.submitted = false },
                    singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 14.sp, fontFamily = CloudySans),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                )
                if (SearchState.query.isNotEmpty()) {
                    Icon(Icons.Rounded.Close, "清除", tint = p.muted, modifier = Modifier.size(18.dp).clickable {
                        SearchState.query = ""; SearchState.submitted = false
                    })
                    Spacer(Modifier.width(6.dp))
                }
                PressableCapsule(onClick = { submit() }) { Label("搜索", 12, FontWeight.SemiBold, p.accent) }
                Spacer(Modifier.width(4.dp))
                Label("取消", 12, color = p.muted, modifier = Modifier.clickable {
                    UI.searchOpen = false
                    SearchState.submitted = false
                    runCatching { focusRequester.freeFocus() }
                })
            }
        }

        // —— 抽屉：从这里往下滑出来 ——
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { it } + fadeIn(tween(MotionTokens.PANE)),
            exit = shrinkVertically(tween(MotionTokens.LEAVE)) { it } + fadeOut(tween(MotionTokens.LEAVE)),
        ) {
            SearchDrawer(onPick = { submit(it) })
        }
    }
}

@Composable
private fun SearchDrawer(onPick: (String) -> Unit) {
    val p = LocalCloudyPalette.current
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp)
            .clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane)
            .verticalScroll(scroll).padding(14.dp),
    ) {
        when {
            SearchState.submitted && SearchState.query.isNotBlank() -> SearchResults()
            else -> {
                // 搜索历史
                if (SearchState.history.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("搜索历史", 12, color = p.muted, modifier = Modifier.weight(1f))
                        Label("清空", 11, color = p.faint, modifier = Modifier.clickable {
                            Prefs.putStringList(HISTORY_KEY, emptyList()); SearchState.history = emptyList()
                        })
                    }
                    FlowChips(SearchState.history) { onPick(it) }
                    Spacer(Modifier.height(12.dp))
                }
                // 热搜榜
                if (SearchState.hots.isNotEmpty()) {
                    Label("热搜榜", 12, color = p.muted)
                    Spacer(Modifier.height(6.dp))
                    SearchState.hots.take(10).forEachIndexed { i, h ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.small.dp))
                                .clickable { onPick(h) }.padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Label("${i + 1}", 12, FontWeight.Bold, if (i < 3) p.accent else p.faint,
                                modifier = Modifier.width(22.dp))
                            Label(h, 13, color = p.text)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                // 猜你喜欢
                if (SearchState.picks.isNotEmpty()) {
                    Label("猜你喜欢", 12, color = p.muted)
                    Spacer(Modifier.height(6.dp))
                    SearchState.picks.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { pl ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(Corners.card.dp))
                                        .clickable { UI.playlistOpen = com.cloudy.music.PlaylistRef(pl.id, pl.name) }
                                        .padding(4.dp),
                                ) {
                                    CoverImage(pl.cover, 84.dp, Corners.small)
                                    Spacer(Modifier.height(4.dp))
                                    Label(pl.name, 11, color = p.text, maxLines = 1)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                if (SearchState.hots.isEmpty() && SearchState.picks.isEmpty()) {
                    Label("搜点什么吧", 12, color = p.faint)
                }
            }
        }
    }
}

@Composable
private fun SearchResults() {
    val p = LocalCloudyPalette.current
    Column(Modifier.fillMaxWidth()) {
        if (SearchState.loading) {
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                CircularProgress()
            }
        } else if (SearchState.error != null) {
            Label("出错了：${SearchState.error}", 12, color = p.muted)
        } else if (SearchState.results.isEmpty()) {
            Label("没有找到“${SearchState.query}”的歌曲", 12, color = p.muted)
        } else {
            Label("找到 ${SearchState.results.size} 首", 11, color = p.faint)
            Spacer(Modifier.height(4.dp))
            SearchState.results.forEachIndexed { i, t ->
                SearchResultRow(t, i) { Player.setQueue(SearchState.results, i) }
            }
        }
    }
}

@Composable
private fun SearchResultRow(t: Track, index: Int, onClick: () -> Unit) {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(Corners.card.dp))
            .clickable(onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("${index + 1}", 12, color = p.faint, modifier = Modifier.width(24.dp))
        CoverImage(t.cover, 40.dp, Corners.small)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Label(t.name, 14, FontWeight.SemiBold, p.text, maxLines = 1)
            Label(t.artists + " · " + t.album, 11, color = p.muted, maxLines = 1)
        }
        Label(fmtDuration(t.durationMs), 11, color = p.faint)
        Box(
            Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                    com.cloudy.music.openSongMenu(t)
                },
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                Icons.Rounded.MoreVert, contentDescription = "歌曲操作",
                tint = p.faint, modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun CircularProgress() {
    val p = LocalCloudyPalette.current
    androidx.compose.material3.CircularProgressIndicator(color = p.accent, modifier = Modifier.size(24.dp))
}

/** 搜索历史的流式小标签（每行放几个就放几个）。 */
@Composable
private fun FlowChips(items: List<String>, onClick: (String) -> Unit) {
    val p = LocalCloudyPalette.current
    Column(Modifier.fillMaxWidth()) {
        var i = 0
        while (i < items.size) {
            val row = mutableListOf<String>()
            var width = 0
            while (i < items.size && width < 18) {
                row.add(items[i]); width += items[i].length + 2; i++
            }
            Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { h ->
                    Box(
                        Modifier.clip(RoundedCornerShape(Corners.capsule.dp)).background(p.hover)
                            .clickable { onClick(h) }.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) { Label(h, 12, color = p.text, maxLines = 1) }
                }
            }
        }
    }
}

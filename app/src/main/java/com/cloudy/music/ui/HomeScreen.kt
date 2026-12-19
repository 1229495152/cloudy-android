package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionTokens
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 台历的每一页：一个歌单/榜单。 */
data class DeckPage(val title: String, val subtitle: String, val loader: suspend () -> List<Track>)

private val deckPages = listOf(
    DeckPage("每日推荐", "今天的新歌", { NetEase.newsong(20) }),
    DeckPage("新歌榜", "每天更新", { NetEase.playlist(3779629L).second.take(30) }),
    DeckPage("热歌榜", "每天更新", { NetEase.playlist(3778678L).second.take(30) }),
    DeckPage("飙升榜", "刚刚更新", { NetEase.playlist(19723756L).second.take(30) }),
)

/**
 * 首页：一本可以翻页的台历（Cloudy ui_deck.go）。
 * 把卡片往上拉，或点右侧的书签，纸页会朝你翻起 —— rotationX 绕顶部活页孔翻到 180°。
 */
@Composable
fun HomeScreen() {
    val p = LocalCloudyPalette.current
    var front by remember { mutableStateOf(0) }
    var drag by remember { mutableStateOf(0f) }
    val flip = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var pages by remember { mutableStateOf<Map<Int, List<Track>>>(emptyMap()) }
    var loading by remember { mutableStateOf<Int?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(front) {
        if (pages[front] == null) {
            loading = front
            loadError = null
            try {
                val loaded = withContext(Dispatchers.IO) { deckPages[front].loader() }
                pages = pages + (front to loaded)
            } catch (e: Exception) {
                loadError = e.toString()
                pages = pages + (front to emptyList())
            }
            loading = null
        }
    }

    fun flipNext() {
        if (flip.value > 0.01f) return
        scope.launch {
            flip.animateTo(1f, tween(MotionTokens.PAGE * 3 / 2, easing = MotionTokens.ease))
            front = (front + 1) % deckPages.size
            flip.snapTo(0f)
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 44.dp, bottom = 80.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label("Cloudy", 30, FontWeight.ExtraBold)
                Label("原生、轻量的网易云音乐客户端 · 安卓版", 12, color = p.muted)
            }
            PressableCapsule(onClick = { flipNext() }) { Label("翻页", 13, FontWeight.SemiBold) }
        }
        Spacer(Modifier.height(16.dp))

        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            // 下面一页露出的书签条
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 0.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                deckPages.forEachIndexed { i, pg ->
                    val chosen = i == front
                    Box(
                        Modifier.width(76.dp).height(24.dp)
                            .clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                            .background(if (chosen) p.accent else p.hover)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (i != front) { front = i; scope.launch { flip.snapTo(0f) } }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Label(pg.title, 11, if (chosen) FontWeight.Bold else FontWeight.Normal, if (chosen) p.onAccent else p.muted) }
                }
            }

            // 台历本体：前页 + 下一页
            Box(
                Modifier.fillMaxSize().padding(end = 84.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag < -80f) { drag = 0f; flipNext() } else drag = 0f },
                        ) { _, amount -> drag = (drag + amount).coerceIn(-300f, 0f) }
                    }
            ) {
                val cur = front
                val pv = flip.value

                // 前页：翻起（0 → 1 时 rotationX 0 → -180）
                DeckCard(
                    page = deckPages[cur],
                    tracks = pages[cur] ?: emptyList(),
                    loading = loading == cur,
                    loadError = if (pages[cur]?.isEmpty() == true) loadError else null,
                    modifier = Modifier.graphicsLayer {
                        val base = if (pv <= 0f) (drag / 300f).coerceIn(-1f, 0f) else -pv
                        rotationX = -180f * (-base)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        cameraDistance = 16f * density
                        alpha = if (pv > 0.55f) 0f else 1f
                    }.then(if (pv > 0f) Modifier else Modifier),
                    onTrack = { list, i -> Player.setQueue(list, i) },
                )
                // 下一张（翻完接管）
                if (pv > 0.55f) {
                    val nxt = (cur + 1) % deckPages.size
                    DeckCard(
                        page = deckPages[nxt], tracks = pages[nxt] ?: emptyList(),
                        loading = loading == nxt, modifier = Modifier, onTrack = { list, i -> Player.setQueue(list, i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckCard(
    page: DeckPage,
    tracks: List<Track>,
    loading: Boolean,
    modifier: Modifier = Modifier,
    loadError: String? = null,
    onTrack: (List<Track>, Int) -> Unit,
) {
    val p = LocalCloudyPalette.current
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Label(page.title, 24, FontWeight.Bold)
                Label(page.subtitle, 12, color = p.muted)
            }
            Label("第 ${(tracks.size)} 首", 11, color = p.faint)
        }
        Spacer(Modifier.height(10.dp))
        if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
        else if (loadError != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Label("加载失败：$loadError", 12, color = p.muted)
        }
        else LazyColumn(Modifier.fillMaxSize()) {
            items(tracks.size) { i ->
                val t = tracks[i]
                TrackRow(t, i, onClick = { onTrack(tracks, i) })
            }
        }
    }
}

@Composable
fun TrackRow(t: Track, index: Int = -1, onClick: () -> Unit) {
    val p = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.99f else 1f, label = "rowPress")
    Row(
        Modifier.fillMaxWidth().height(54.dp).graphicsLayer { scaleX = s; scaleY = s }
            .clip(RoundedCornerShape(Corners.card.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index >= 0) { Label("${index + 1}", 12, color = p.faint, ); Spacer(Modifier.width(10.dp)) }
        CoverImage(t.cover, 40.dp, Corners.small)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Label(t.name, 14, FontWeight.SemiBold)
            Label(t.artists + " · " + t.album, 11.5f.toInt(), color = p.muted)
        }
        Label(fmtDuration(t.durationMs), 11, color = p.faint)
    }
}

fun fmtDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

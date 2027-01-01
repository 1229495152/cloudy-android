package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionTokens
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Track
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 台历的每一页：一个歌单/榜单。 */
data class DeckPage(val title: String, val subtitle: String, val loader: suspend () -> List<Track>)

private val deckPages = listOf(
    DeckPage("每日推荐", "根据你的口味生成", { NetEase.dailyRecommendSongs().take(50) }),
    DeckPage("新歌榜", "每天更新", { NetEase.playlist(3779629L).second.take(30) }),
    DeckPage("热歌榜", "每天更新", { NetEase.playlist(3778678L).second.take(30) }),
    DeckPage("飙升榜", "刚刚更新", { NetEase.playlist(19723756L).second.take(30) }),
)

/**
 * 首页：最上面是搜索小组件（HomeSearchWidget），下面是可翻页的台历（Cloudy ui_deck.go）。
 * 竖屏：整宽卡片 + 上方横向的页签；横屏：右侧竖排书签。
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

    // 登录 / 切换账号后清掉已缓存的日推（第 0 页），重新按新账号拉取
    LaunchedEffect(Account.profile?.uid) {
        pages = pages - 0
    }
    LaunchedEffect(front, Account.profile?.uid) {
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

    val wideLayout = LocalWideLayout.current
    // 横屏：迷你播放器出现时内容动画上推腾出位置，播放器隐藏后回落；竖屏保持原来的固定留白。
    val miniShown = Player.current != null
    val bottomPad by animateDpAsState(
        targetValue = if (wideLayout) { if (miniShown) 72.dp else 0.dp } else 84.dp,
        animationSpec = tween(MotionTokens.PANE, easing = MotionTokens.ease),
        label = "homeBottomInset",
    )
    Box(
        Modifier.fillMaxSize().padding(
            top = if (wideLayout) 8.dp else 42.dp,
            bottom = bottomPad,
        )
    ) {
        Column(Modifier.fillMaxSize()) {
            // —— 搜索小组件 + 竖屏右上角车载模式按钮（横屏已并入迷你播放器展开的完整播放界面，不再显示按钮） ——
            Row(
                Modifier.fillMaxWidth().padding(horizontal = if (wideLayout) 12.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeSearchWidget(modifier = Modifier.weight(1f))
                if (!wideLayout) {
                    Spacer(Modifier.width(8.dp))
                    CarModeEntry()
                }
            }
            Spacer(Modifier.height(12.dp))

            // 四个推荐页签：横竖屏统一放在搜索栏下方，等宽横向铺满
            Row(
                Modifier.fillMaxWidth().padding(horizontal = if (wideLayout) 24.dp else 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                deckPages.forEachIndexed { i, pg ->
                    val chosen = i == front
                    Box(
                        Modifier.weight(1f).height(34.dp)
                            .clip(RoundedCornerShape(Corners.capsule.dp))
                            .background(if (chosen) p.accent else p.hover)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (i != front) { front = i; scope.launch { flip.snapTo(0f) } }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(
                            pg.title, 12,
                            if (chosen) FontWeight.Bold else FontWeight.Normal,
                            if (chosen) p.onAccent else p.muted,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            DeckBox(
                front, flip, drag, loading, pages, loadError,
                Modifier.padding(horizontal = if (wideLayout) 16.dp else 14.dp),
                compact = wideLayout,
                onDrag = { drag = it }, onFlip = { flipNext() },
            )
        }
    }
}

/** 首页右上角的独立「车载模式」入口：与横竖屏、设置开关无关，点一下即可进入。 */
@Composable
private fun CarModeEntry() {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(Corners.capsule.dp)).background(p.hover)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                enterCarMode()
            }
            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.DirectionsCar, null, tint = p.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Label("车载模式", 12, FontWeight.SemiBold, p.text, maxLines = 1)
    }
}

@Composable
private fun DeckBox(
    front: Int, flip: Animatable<Float, *>, drag: Float, loading: Int?,
    pages: Map<Int, List<Track>>, loadError: String?, modifier: Modifier = Modifier,
    compact: Boolean = false,
    onDrag: (Float) -> Unit, onFlip: () -> Unit,
) {
    Box(
        modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { onDrag(0f); onFlip() },
                ) { _, amount -> onDrag((drag + amount).coerceIn(-300f, 0f)) }
            }
    ) {
        val cur = front
        val pv = flip.value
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
            },
            onTrack = { list, i -> Player.setQueue(list, i) },
            compact = compact,
        )
        if (pv > 0.55f) {
            val nxt = (cur + 1) % deckPages.size
            DeckCard(
                page = deckPages[nxt], tracks = pages[nxt] ?: emptyList(),
                loading = loading == nxt, modifier = Modifier, onTrack = { list, i -> Player.setQueue(list, i) },
                compact = compact,
            )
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
    compact: Boolean = false,
) {
    val p = LocalCloudyPalette.current
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane)
            .padding(if (compact) PaddingValues(horizontal = 12.dp, vertical = 6.dp) else PaddingValues(16.dp))
    ) {
        if (compact) {
            // 横屏紧凑标题：标题 + 副标题 + 首数压成一行，给歌曲列表让出至少 3 行的高度
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(page.title, 18, FontWeight.Bold, letterSpacing = (-0.3).sp)
                Spacer(Modifier.width(8.dp))
                Label(page.subtitle, 10, FontWeight.Medium, color = p.muted, maxLines = 1, modifier = Modifier.weight(1f))
                Label("第 ${(tracks.size)} 首", 10, color = p.faint)
            }
            Spacer(Modifier.height(4.dp))
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Label(page.title, 24, FontWeight.Bold, letterSpacing = (-0.4).sp)
                    Label(page.subtitle, 12, FontWeight.Medium, color = p.muted)
                }
                Label("第 ${(tracks.size)} 首", 11, color = p.faint)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
        else if (loadError != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Label("加载失败：$loadError", 12, color = p.muted)
        } else if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val msg = if (page.title == "每日推荐" && NetEase.cookie.isBlank()) "登录后查看专属每日推荐" else "暂时没有内容"
                Label(msg, 13, color = p.muted)
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(tracks.size) { i ->
                val t = tracks[i]
                TrackRow(t, i, compact = compact, onClick = { onTrack(tracks, i) })
            }
        }
    }
}

@Composable
fun TrackRow(
    t: Track,
    index: Int = -1,
    compact: Boolean = false,
    /** 在自建歌单详情页内传入，操作面板会多出「从《本歌单》移除」。 */
    menuContext: com.cloudy.music.SongMenuContext? = null,
    onClick: () -> Unit,
) {
    val p = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.99f else 1f, label = "rowPress")
    Row(
        Modifier.fillMaxWidth().height(if (compact) 44.dp else 54.dp).graphicsLayer { scaleX = s; scaleY = s }
            .clip(RoundedCornerShape(Corners.card.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index >= 0) {
            Label("${index + 1}", if (compact) 11 else 12, color = p.faint)
            Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
        }
        CoverImage(t.cover, if (compact) 34.dp else 40.dp, if (compact) 10 else Corners.small)
        Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
        Column(Modifier.weight(1f)) {
            Label(t.name, if (compact) 13 else 14, FontWeight.SemiBold, maxLines = 1)
            Label(t.artists + " · " + t.album, if (compact) 10 else 11, color = p.muted, maxLines = 1)
        }
        Label(fmtDuration(t.durationMs), if (compact) 10 else 11, color = p.faint)
        // 行尾「⋯」：不播放也能喜欢 / 收藏到歌单 / 从歌单移除
        Box(
            Modifier.size(if (compact) 26.dp else 32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    com.cloudy.music.openSongMenu(t, menuContext)
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.MoreVert, contentDescription = "歌曲操作",
                tint = p.faint, modifier = Modifier.size(if (compact) 17.dp else 19.dp),
            )
        }
    }
}

fun fmtDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

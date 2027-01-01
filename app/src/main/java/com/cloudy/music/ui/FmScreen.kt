package com.cloudy.music.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Track
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 私人 FM 的三种口味。 */
enum class FmMode(val label: String, val api: String, val desc: String) {
    EVERGREEN("尝新模式", "DEFAULT", "换换口味，尝点新的"),
    FAMILIAR("熟悉模式", "FAMILIAR", "熟门熟路，你爱听的"),
    HEART("心动模式", "aidj", "AI DJ，懂你此刻的心动"),
}

/**
 * 私人 FM：顶部三种模式 + 液态玻璃主卡片 + 推荐歌曲。
 * 竖屏单列；横屏左栏（模式 + 占满整栏的玻璃卡片）与右栏（歌曲等分铺满）。
 */
@Composable
fun FmScreen() {
    val p = LocalCloudyPalette.current
    val profile = Account.profile
    var mode by remember { mutableStateOf(FmMode.EVERGREEN) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var nonce by remember { mutableStateOf(0) }
    val wideLayout = LocalWideLayout.current

    LaunchedEffect(profile?.uid, mode, nonce) {
        if (profile == null) {
            songs = emptyList()
            loading = false
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        val r = withContext(Dispatchers.IO) { runCatching { NetEase.fmSongs(mode.api) } }
        songs = r.getOrElse { error = it.message; emptyList() }
        loading = false
    }

    // 正在播放的正是当前模式的私人FM / 心动模式时，列表直接显示 Player 里不断补货的实时队列
    // （新拉的歌会自动追加到尾部，列表随之变长，像电台一样一直播）
    val liveQueue = Player.fmApi == mode.api && Player.queue.isNotEmpty()
    val listed = if (liveQueue) Player.queue else songs
    val hero = listed.firstOrNull()
    val shape = RoundedCornerShape(Corners.pane.dp)
    // 横屏：迷你播放器出现时内容动画上推留位，播放器隐藏后回落；竖屏维持原来的固定底部留白。
    val miniShown = Player.current != null
    val bottomPad by animateDpAsState(
        targetValue = if (wideLayout) { if (miniShown) 72.dp else 10.dp } else 170.dp,
        animationSpec = tween(com.cloudy.music.MotionTokens.PANE, easing = com.cloudy.music.MotionTokens.ease),
        label = "fmBottomInset",
    )

    @Composable fun ModePicker() {
        // 不再放“私人FM”大标题，进来直接选模式
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            SegmentedControl(
                options = FmMode.entries.map { it.label },
                selected = mode.ordinal,
                onSelect = { idx ->
                    val next = FmMode.entries[idx]
                    if (next == mode) nonce++ else mode = next
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Label(mode.desc, 11, FontWeight.Normal, p.muted)
        }
    }

    @Composable fun LoginCard(modifier: Modifier = Modifier) {
        Column(
            modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Label("登录后开启私人FM", 18, FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Label("网易云会根据你的听歌喜好推荐歌曲", 12, color = p.muted)
            Spacer(Modifier.height(14.dp))
            PressableCapsule(onClick = { UI.loginDialogOpen = true }) {
                Label("登录网易云音乐", 13, FontWeight.SemiBold, p.accent)
            }
        }
    }

    @Composable fun HeroBody(coverSize: Dp, modifier: Modifier = Modifier, compact: Boolean) {
        val gap = if (compact) 8.dp else 12.dp
        Column(
            modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (compact) Arrangement.Center else Arrangement.Top,
        ) {
            if (hero != null) {
                CoverImage(hero.cover, coverSize, 20)
            } else {
                Box(
                    (if (compact) Modifier.size(coverSize) else Modifier.fillMaxWidth().height(coverSize * 0.85f))
                        .clip(RoundedCornerShape(Corners.card.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(
                        if (loading) "正在为你选歌…" else error ?: "这个模式暂时没有推荐，点上方模式重试",
                        12, FontWeight.Normal, p.muted,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(gap))
            Label(hero?.name ?: mode.label, if (compact) 18 else 21, FontWeight.Bold, maxLines = 1, letterSpacing = (-0.3).sp)
            Spacer(Modifier.height(2.dp))
            Label(
                hero?.artists ?: if (loading) "加载中…" else "${mode.label} · 网易云私人FM",
                12, FontWeight.Normal, p.muted, maxLines = 1,
            )
            Spacer(Modifier.height(gap))
            PressableCapsule(onClick = { if (listed.isNotEmpty()) Player.setQueue(listed, 0, mode.api) }) {
                Label("播放全部", 13, FontWeight.SemiBold, p.accent)
            }
        }
    }

    /** 液态玻璃主卡片：横屏（compact）时铺满整栏，封面按可用高度自适应。 */
    @Composable fun HeroCard(modifier: Modifier = Modifier, compact: Boolean = false) {
        val glassFill = glassFill()
        val glassEdge = glassEdge()
        // 主力版：Apple Liquid Glass 风格的液态玻璃表面；兼容版保留原来的渐变玻璃
        val surface = if (LiquidGlass.enabled) Modifier.liquidGlass(corner = Corners.pane.dp, intensity = 1.05f)
        else Modifier.clip(shape).background(glassFill).border(1.dp, glassEdge, shape)
        if (compact) {
            BoxWithConstraints(modifier.then(surface)) {
                val coverSize = minOf(maxWidth * 0.5f, maxHeight - 124.dp).coerceIn(72.dp, 260.dp)
                HeroBody(coverSize, Modifier.fillMaxSize().padding(14.dp), compact = true)
            }
        } else {
            Column(
                modifier.fillMaxWidth().then(surface),
            ) {
                HeroBody(210.dp, Modifier.fillMaxWidth().padding(16.dp), compact = false)
            }
        }
    }

    @Composable fun ListHeader() {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("${mode.label} · 为你推荐", 13, FontWeight.SemiBold, p.text)
            Spacer(Modifier.weight(1f))
            Label("${listed.size} 首", 11, FontWeight.Normal, p.faint)
        }
    }

    @Composable fun SongRow(tr: Track, idx: Int, modifier: Modifier = Modifier) {
        val surface = if (LiquidGlass.enabled) Modifier.liquidGlass(corner = Corners.pane.dp, intensity = 0.9f)
        else Modifier.clip(shape).background(glassFill()).border(1.dp, glassEdge(), shape)
        Row(
            modifier.fillMaxWidth().heightIn(min = 64.dp)
                .then(surface)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    Player.setQueue(listed, idx, mode.api)
                }.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(tr.cover, if (wideLayout) 52.dp else 44.dp, Corners.small)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label(tr.name, if (wideLayout) 15 else 14, FontWeight.Medium, p.text, maxLines = 1)
                Label(tr.artists, 11, FontWeight.Normal, p.muted, maxLines = 1)
            }
            Label(formatFmDuration(tr.durationMs), 11, FontWeight.Normal, p.faint)
            // 行尾「⋯」：无需播放即可喜欢 / 收藏到歌单 / 从歌单移除
            Box(
                Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        com.cloudy.music.openSongMenu(tr)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreVert, contentDescription = "歌曲操作",
                    tint = p.faint, modifier = Modifier.size(19.dp),
                )
            }
        }
    }

    @Composable fun SongList(modifier: Modifier = Modifier, even: Boolean = false) {
        if (loading && listed.isEmpty()) {
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Label("正在加载私人FM…", 12, FontWeight.Normal, p.muted)
            }
        } else if (even && listed.isNotEmpty()) {
            // 横屏：歌曲卡片等分高度，把右栏铺满（FM 通常 3 首）
            Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listed.forEachIndexed { idx, tr ->
                    SongRow(tr, idx, Modifier.weight(1f))
                }
            }
        } else {
            LazyColumn(
                modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(listed) { idx, tr -> SongRow(tr, idx) }
            }
        }
    }

    if (wideLayout) {
        // 横屏：左栏模式 + 占满整栏的玻璃卡片；右栏推荐歌曲等分铺满
        Row(
            Modifier.fillMaxSize().padding(top = 12.dp, bottom = bottomPad, start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(Modifier.weight(0.95f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                ModePicker()
                Spacer(Modifier.height(10.dp))
                if (profile == null) LoginCard(Modifier.weight(1f)) else HeroCard(Modifier.weight(1f), compact = true)
            }
            Column(Modifier.weight(1.05f).fillMaxHeight()) {
                if (profile == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Label("登录后，这里显示为你推荐的歌曲", 12, color = p.muted)
                    }
                } else {
                    ListHeader()
                    Spacer(Modifier.height(8.dp))
                    SongList(Modifier.weight(1f), even = listed.size in 1..5)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(top = 42.dp, bottom = bottomPad, start = 16.dp, end = 16.dp)) {
            ModePicker()
            Spacer(Modifier.height(12.dp))
            if (profile == null) {
                LoginCard()
                return@Column
            }
            HeroCard()
            Spacer(Modifier.height(14.dp))
            ListHeader()
            Spacer(Modifier.height(4.dp))
            SongList(Modifier.weight(1f))
        }
    }
}

@Composable
private fun glassFill(): Brush {
    val p = LocalCloudyPalette.current
    return Brush.linearGradient(
        colors = if (p.dark) listOf(
            Color(0x42FFFFFF), Color(0x1AFFFFFF), Color(0x0CFFFFFF), Color(0x24FFFFFF),
        ) else listOf(
            Color(0xF2FFFFFF), Color(0xD9FFFFFF), Color(0xCCFFFFFF), Color(0xE6FFFFFF),
        ),
        start = Offset(0f, 0f),
        end = Offset(900f, 520f),
    )
}

@Composable
private fun glassEdge(): Brush {
    val p = LocalCloudyPalette.current
    return Brush.linearGradient(
        colors = if (p.dark) listOf(
            Color(0x80FFFFFF), Color(0x1AFFFFFF), Color(0x2EFFFFFF), Color(0x55FFFFFF),
        ) else listOf(
            Color(0xFFFFFFFF), Color(0x66FFFFFF), Color(0x99FFFFFF), Color(0xE6FFFFFF),
        ),
        start = Offset(0f, 0f),
        end = Offset(900f, 520f),
    )
}

private fun formatFmDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

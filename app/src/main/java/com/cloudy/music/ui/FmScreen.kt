package com.cloudy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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

/** 私人 FM：顶部三种模式；液态玻璃主卡片；后面直接跟推荐歌曲列表。 */
@Composable
fun FmScreen() {
    val p = LocalCloudyPalette.current
    val profile = Account.profile
    var mode by remember { mutableStateOf(FmMode.EVERGREEN) }
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var nonce by remember { mutableStateOf(0) }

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

    Column(Modifier.fillMaxSize().padding(top = 42.dp, bottom = 170.dp, start = 16.dp, end = 16.dp)) {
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
        Spacer(Modifier.height(12.dp))

        if (profile == null) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label("登录后开启私人FM", 18, FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Label("网易云会根据你的听歌喜好推荐歌曲", 12, color = p.muted)
                Spacer(Modifier.height(14.dp))
                PressableCapsule(onClick = { UI.loginDialogOpen = true }) {
                    Label("登录网易云音乐", 13, FontWeight.SemiBold, p.accent)
                }
            }
            return@Column
        }

        val hero = songs.firstOrNull()
        val shape = RoundedCornerShape(Corners.pane.dp)
        // 液态玻璃主卡片：半透明白色渐变 + 渐亮高光描边（与「我的」账号卡同一套材质）
        val glassFill = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0x42FFFFFF), Color(0x1AFFFFFF), Color(0x0CFFFFFF), Color(0x24FFFFFF),
            ) else listOf(
                Color(0xF2FFFFFF), Color(0xD9FFFFFF), Color(0xCCFFFFFF), Color(0xE6FFFFFF),
            ),
            start = Offset(0f, 0f),
            end = Offset(900f, 520f),
        )
        val glassEdge = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0x80FFFFFF), Color(0x1AFFFFFF), Color(0x2EFFFFFF), Color(0x55FFFFFF),
            ) else listOf(
                Color(0xFFFFFFFF), Color(0x66FFFFFF), Color(0x99FFFFFF), Color(0xE6FFFFFF),
            ),
            start = Offset(0f, 0f),
            end = Offset(900f, 520f),
        )
        Column(
            Modifier.fillMaxWidth().clip(shape).background(glassFill).border(1.dp, glassEdge, shape).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hero != null) {
                CoverImage(hero.cover, 210.dp, 20)
            } else {
                Box(
                    Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(Corners.card.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(
                        if (loading) "正在为你选歌…" else error ?: "这个模式暂时没有推荐，点上方模式重试",
                        12, FontWeight.Normal, p.muted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Label(hero?.name ?: mode.label, 21, FontWeight.Bold, maxLines = 1, letterSpacing = (-0.3).sp)
            Spacer(Modifier.height(2.dp))
            Label(
                hero?.artists ?: if (loading) "加载中…" else "${mode.label} · 网易云私人FM",
                12, FontWeight.Normal, p.muted, maxLines = 1,
            )
            Spacer(Modifier.height(12.dp))
            PressableCapsule(onClick = { if (songs.isNotEmpty()) Player.setQueue(songs, 0) }) {
                Label("播放全部", 13, FontWeight.SemiBold, p.accent)
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("${mode.label} · 为你推荐", 13, FontWeight.SemiBold, p.text)
            Spacer(Modifier.weight(1f))
            Label("${songs.size} 首", 11, FontWeight.Normal, p.faint)
        }
        Spacer(Modifier.height(4.dp))

        if (loading && songs.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Label("正在加载私人FM…", 12, FontWeight.Normal, p.muted)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(songs) { idx, tr ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clip(shape).background(glassFill).border(1.dp, glassEdge, shape)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                Player.setQueue(songs, idx)
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(tr.cover, 44.dp, Corners.small)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Label(tr.name, 14, FontWeight.Medium, p.text, maxLines = 1)
                            Label(tr.artists, 11, FontWeight.Normal, p.muted, maxLines = 1)
                        }
                        Label(formatFmDuration(tr.durationMs), 11, FontWeight.Normal, p.faint)
                    }
                }
            }
        }
    }
}

private fun formatFmDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

package com.cloudy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

/** 私人 FM：网易云 /api/v1/radio/get 的个性化推荐歌曲，可播放/换一批。 */
@Composable
fun FmScreen() {
    val p = LocalCloudyPalette.current
    val profile = Account.profile
    var songs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var nonce by remember { mutableStateOf(0) }

    LaunchedEffect(profile?.uid, nonce) {
        if (profile == null) {
            songs = emptyList()
            loading = false
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        val r = withContext(Dispatchers.IO) { runCatching { NetEase.fmSongs() } }
        songs = r.getOrElse { error = it.message; emptyList() }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(top = 42.dp, bottom = 170.dp, start = 16.dp, end = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("私人FM", 30, FontWeight.Bold, letterSpacing = (-0.5).sp)
                Label("根据你的口味持续推荐", 12, FontWeight.Normal, p.muted)
            }
            PressableCapsule(onClick = { if (!loading) nonce++ }) {
                Icon(Icons.Rounded.Refresh, null, tint = p.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Label("换一批", 12, FontWeight.SemiBold, p.accent)
            }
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
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hero != null) {
                CoverImage(hero.cover, 210.dp, 20)
            } else {
                Box(
                    Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(Corners.card.dp)).background(p.hover),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(
                        if (loading) "正在为你选歌…" else error ?: "暂无推荐，点右上角换一批",
                        12, FontWeight.Normal, p.muted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Label(hero?.name ?: "私人FM", 21, FontWeight.Bold, maxLines = 1, letterSpacing = (-0.3).sp)
            Spacer(Modifier.height(2.dp))
            Label(
                hero?.artists ?: when {
                    loading -> "加载中…"
                    else -> "网易云私人FM · 登录账号推荐"
                },
                12, FontWeight.Normal, p.muted, maxLines = 1,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.Center) {
                PressableCapsule(onClick = { if (songs.isNotEmpty()) Player.setQueue(songs, 0) }) {
                    Label("播放全部", 13, FontWeight.SemiBold, p.accent)
                }
                Spacer(Modifier.width(10.dp))
                PressableCapsule(onClick = { if (!loading) nonce++ }) {
                    Label("换一批", 13, FontWeight.SemiBold, p.text)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        if (loading && songs.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Label("正在加载私人FM…", 12, FontWeight.Normal, p.muted)
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(songs) { idx, tr ->
                    Row(
                        Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(Corners.card.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                Player.setQueue(songs, idx)
                            }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(tr.cover, 44.dp, Corners.small)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Label(tr.name, 14, FontWeight.Medium, p.text, maxLines = 1)
                            Label(tr.artists, 11, FontWeight.Normal, p.muted, maxLines = 1)
                        }
                        Label(formatDuration(tr.durationMs), 11, FontWeight.Normal, p.faint)
                    }
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

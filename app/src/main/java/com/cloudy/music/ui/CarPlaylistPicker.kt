package com.cloudy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.CAR_FM_LIST_ID
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.Player
import com.cloudy.music.Prefs
import com.cloudy.music.UI

/**
 * 设置 → 横屏歌单栏：勾选哪些歌单会显示在横屏左侧的封面条里。
 * 勾选结果存 Prefs（car_playlist_ids，逗号分隔）；都不勾 = 显示全部。
 */
@Composable
fun CarPlaylistPickerScreen(onClose: () -> Unit) {
    val p = LocalCloudyPalette.current

    fun save(ids: Set<Long>) {
        UI.carPlaylistIds = ids
        Prefs.putString("car_playlist_ids", ids.joinToString(","))
    }

    val wideLayout = LocalWideLayout.current
    Column(
        Modifier.fillMaxSize().background(p.bg)
            .then(if (wideLayout) Modifier.statusBarsPadding() else Modifier)
            .padding(top = if (wideLayout) 10.dp else 32.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.ArrowBack, "返回",
                tint = p.text, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(999.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
            )
            Spacer(Modifier.width(12.dp))
            Label("横屏歌单栏", 22, FontWeight.Bold, letterSpacing = (-0.3).sp, modifier = Modifier.weight(1f))
            if (UI.carPlaylistIds.isNotEmpty()) {
                Label(
                    "清空", 12, FontWeight.Medium, p.muted,
                    modifier = Modifier.clickable { save(emptySet()) },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Label(
            if (UI.carPlaylistIds.isEmpty()) "当前显示全部歌单；勾选后横屏只显示勾选的歌单"
            else "已选 ${UI.carPlaylistIds.size} 个歌单（不勾选任何歌单 = 显示全部）",
            12, FontWeight.Normal, p.muted,
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            // 常驻私人FM（可勾选是否显示在横屏歌单条里）
            item {
                val fmChecked = UI.carFmShow
                Row(
                    Modifier.fillMaxWidth().height(64.dp)
                        .clip(RoundedCornerShape(Corners.card.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            UI.carFmShow = !fmChecked
                            Prefs.putBool("car_fm_show", !fmChecked)
                        }.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(Player.current?.cover ?: "", 46.dp, Corners.small)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Label("私人FM", 14, FontWeight.Medium, p.text, maxLines = 1, letterSpacing = (-0.1).sp)
                        Label("常驻歌单 · 尝新 / 熟悉 / 心动三种模式，详情里可切换", 11, FontWeight.Normal, p.muted)
                    }
                    Icon(
                        if (fmChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        if (fmChecked) "已勾选" else "未勾选",
                        tint = if (fmChecked) p.accent else p.faint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (Account.playlists.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                        Label(
                            if (Account.loading) "正在加载歌单…" else "登录后可以挑选更多歌单",
                            13, FontWeight.Normal, p.muted,
                        )
                    }
                }
            } else {
                items(Account.playlists.size) { i ->
                    val pl = Account.playlists[i]
                    val checked = pl.id in UI.carPlaylistIds
                    Row(
                        Modifier.fillMaxWidth().height(64.dp)
                            .clip(RoundedCornerShape(Corners.card.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                save(if (checked) UI.carPlaylistIds - pl.id else UI.carPlaylistIds + pl.id)
                            }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(pl.cover, 46.dp, Corners.small)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Label(pl.name, 14, FontWeight.Medium, p.text, maxLines = 1, letterSpacing = (-0.1).sp)
                            Label("${pl.trackCount} 首" + if (pl.own) " · 我创建的" else " · 收藏", 11, FontWeight.Normal, p.muted)
                        }
                        Icon(
                            if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            if (checked) "已勾选" else "未勾选",
                            tint = if (checked) p.accent else p.faint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

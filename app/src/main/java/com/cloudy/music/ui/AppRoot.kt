package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.DarkPalette
import com.cloudy.music.LightPalette
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.Player
import com.cloudy.music.RootTab
import com.cloudy.music.UI

@Composable
fun CloudyApp() {
    val palette = if (UI.dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalCloudyPalette provides palette) {
        ThemeRevealHost {
            Box(Modifier.fillMaxSize().background(palette.bg)) {
                when (UI.tab) {
                    RootTab.HOME -> HomeScreen()
                    RootTab.SEARCH -> SearchScreen()
                    RootTab.SETTINGS -> SettingsScreen()
                }

                // 迷你播放条 + 底部导航：常驻在页面下方
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    MiniPlayerBar()
                    BottomNav()
                }
            }
        }
    }
}

@Composable
private fun BottomNav() {
    val p = LocalCloudyPalette.current
    Row(
        Modifier.fillMaxWidth().background(p.sidebar).height(58.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItem("首页", Icons.Rounded.Home, RootTab.HOME)
        NavItem("搜索", Icons.Rounded.Search, RootTab.SEARCH)
        NavItem("设置", Icons.Rounded.Settings, RootTab.SETTINGS)
    }
}

@Composable
private fun NavItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tab: RootTab) {
    val p = LocalCloudyPalette.current
    val chosen = UI.tab == tab
    Column(
        Modifier.width(84.dp).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { UI.tab = tab },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = if (chosen) p.accent else p.muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Label(label, 11, if (chosen) FontWeight.SemiBold else FontWeight.Normal, if (chosen) p.accent else p.muted)
    }
}

@Composable
private fun MiniPlayerBar() {
    val p = LocalCloudyPalette.current
    val t = Player.current
    if (t == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(Corners.card.dp))
            .background(p.pane)
            .clickable { UI.nowPlayingOpen = true }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(t.cover, 40.dp, Corners.small)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Label(t.name, 13, FontWeight.SemiBold)
            Label(t.artists, 11.5f.toInt(), color = p.muted)
        }
        Icon(
            if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = "播放/暂停",
            tint = p.text,
            modifier = Modifier.size(28.dp).clickable { Player.toggle() },
        )
    }
}

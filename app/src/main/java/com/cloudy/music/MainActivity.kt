package com.cloudy.music

// [Cloudy Fingerprint] CLOUDY-FP-2026-b3a844a4c5fdecba-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import com.cloudy.music.ui.CarPlaylistPickerScreen
import com.cloudy.music.ui.CloudyApp
import com.cloudy.music.ui.CommentsScreen
import com.cloudy.music.ui.DonateScreen
import com.cloudy.music.ui.HighRefresh
import com.cloudy.music.ui.Immersive
import com.cloudy.music.ui.LoginDialog
import com.cloudy.music.ui.NowPlayingScreen
import com.cloudy.music.ui.PlaylistScreen
import com.cloudy.music.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Player.init(applicationContext)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        UI.showHotComments = Prefs.getBool("show_comments", true)
        UI.carPlaylistIds = Prefs.getString("car_playlist_ids")
            .split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
        UI.carFmShow = Prefs.getBool("car_fm_show", true)
        UI.highRefresh = Prefs.getBool("high_refresh", true)
        UI.immersive = Prefs.getBool("immersive", true)
        enableEdgeToEdge()
        setContent { Root() }
        HighRefresh.apply(this, UI.highRefresh)
    }

    override fun onResume() {
        super.onResume()
        HighRefresh.apply(this, UI.highRefresh)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            HighRefresh.apply(this, UI.highRefresh)
            if (Immersive.hidden) Immersive.apply(this, true)
        }
    }
}

@Composable
private fun Root() {
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Account.boot() } }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        var npClosing by remember { mutableStateOf(false) }
        var enterByRotation by remember { mutableStateOf(false) }
        var lastLandscape by remember { mutableStateOf(landscape) }
        LaunchedEffect(UI.nowPlayingOpen, npClosing, landscape) {
            if (!UI.nowPlayingOpen || npClosing || landscape) {
                UI.npSettled = false
                return@LaunchedEffect
            }
            // 展开动画 520ms，结束后底层首页 / 迷你条完全被盖住，可以跳过绘制
            delay(650)
            UI.npSettled = true
        }
        LaunchedEffect(UI.nowPlayingOpen, landscape) {
            if (!UI.nowPlayingOpen || landscape) npClosing = false
        }
        // 横屏 → 竖屏：直接落回竖屏播放详情页，并用淡入过渡（跳过迷你条展开动画）
        LaunchedEffect(landscape) {
            if (lastLandscape != landscape) {
                lastLandscape = landscape
                UI.orientationAnimating = true
                if (!landscape && Player.current != null) {
                    enterByRotation = true
                    UI.nowPlayingOpen = true
                }
                delay(340)
                UI.orientationAnimating = false
            }
        }
        val canBack = !landscape && (
            UI.settingsOpen || UI.carPlaylistPickerOpen || UI.commentsOpen || UI.nowPlayingOpen || UI.playlistOpen != null ||
                UI.loginDialogOpen || UI.donateOpen || UI.searchOpen || UI.tab != RootTab.HOME
            )
        BackHandler(enabled = canBack) {
            when {
                UI.settingsOpen -> UI.settingsOpen = false
                UI.carPlaylistPickerOpen -> UI.carPlaylistPickerOpen = false
                UI.commentsOpen -> UI.commentsOpen = false
                UI.nowPlayingOpen -> if (!npClosing) npClosing = true
                UI.playlistOpen != null -> UI.playlistOpen = null
                UI.loginDialogOpen -> UI.loginDialogOpen = false
                UI.donateOpen -> UI.donateOpen = false
                UI.searchOpen -> UI.searchOpen = false
                UI.tab != RootTab.HOME -> UI.tab = RootTab.HOME
            }
        }
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = CloudySans),
        ) {
        CloudyApp()

        // 正在播放页：背景淡入，封面/歌名歌手/歌词从迷你播放条的对应位置平滑移位过来（NowPlayingScreen 内做共享位移动画）。
        // 收起时先在页面内把元素平移动画回迷你条位置，再移除覆盖层。
        AnimatedVisibility(
            visible = UI.nowPlayingOpen && !landscape,
            enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
            else if (enterByRotation) fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease))
            else androidx.compose.animation.EnterTransition.None,
            // 手动收起：页面内动画已经把内容收回迷你条，直接移除覆盖层（底层迷你条始终在，不闪）
            // 转横屏：淡出覆盖层，与横屏界面的交叉淡入交接
            exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
            else if (landscape) fadeOut(tween(180, easing = MotionTokens.ease))
            else androidx.compose.animation.ExitTransition.None,
        ) {
            NowPlayingScreen(
                closing = npClosing,
                skipIntro = enterByRotation,
                onClose = { if (!npClosing) npClosing = true },
                onClosed = {
                    npClosing = false
                    enterByRotation = false
                    UI.nowPlayingOpen = false
                    UI.commentsOpen = false
                },
            )
        }

        // 设置二级页（从「我的」右上角齿轮进入）
        AnimatedVisibility(
            visible = UI.settingsOpen && !landscape,
            enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
            else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
            exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
            else fadeOut(tween(MotionTokens.LEAVE)),
        ) { SettingsScreen(onBack = { UI.settingsOpen = false }) }

        // 全部评论二级页（最热/最新评论、点赞、登录后发评论）
        AnimatedVisibility(
            visible = UI.commentsOpen && !landscape,
            enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
            else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
            exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
            else fadeOut(tween(MotionTokens.LEAVE)),
        ) { CommentsScreen(onClose = { UI.commentsOpen = false }) }

        // 打赏作者页：同一套进出场
        AnimatedVisibility(
            visible = UI.donateOpen && !landscape,
            enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
            else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)) +
                scaleIn(tween(MotionTokens.PANE, easing = MotionTokens.ease), initialScale = 0.94f),
            exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
            else fadeOut(tween(MotionTokens.LEAVE)) +
                scaleOut(tween(MotionTokens.LEAVE), targetScale = 0.96f),
        ) { DonateScreen(onClose = { UI.donateOpen = false }) }

        // 横屏歌单栏挑选（设置 → 横屏歌单栏）
        if (UI.carPlaylistPickerOpen && !landscape) {
            CarPlaylistPickerScreen(onClose = { UI.carPlaylistPickerOpen = false })
        }

        // 登录对话框（扫码 / Cookie）
        if (UI.loginDialogOpen && !landscape) LoginDialog(onClose = { UI.loginDialogOpen = false })

        // 歌单 / 我喜欢的音乐 曲目页
        val pref = UI.playlistOpen
        if (pref != null && !landscape) PlaylistScreen(pref, onClose = { UI.playlistOpen = null })
        }
    }
}

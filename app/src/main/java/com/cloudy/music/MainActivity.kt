package com.cloudy.music

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import com.cloudy.music.ui.CloudyApp
import com.cloudy.music.ui.DonateScreen
import com.cloudy.music.ui.LoginDialog
import com.cloudy.music.ui.NowPlayingScreen
import com.cloudy.music.ui.PlaylistScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Player.init(applicationContext)
        enableEdgeToEdge()
        setContent { Root() }
    }
}

@Composable
private fun Root() {
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Account.boot() } }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = CloudySans),
        ) {
        CloudyApp()

        // 正在播放页：从底部的迷你播放条往上「长」出来（Cloudy nowPlayingLayer 的 580ms），
        // 收起时快速地缩回去（500ms）。动效关：直接切。横屏由车载沉浸页接管，不再叠这个层。
        AnimatedVisibility(
            visible = UI.nowPlayingOpen && !landscape,
            enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
            else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)) +
                scaleIn(tween(580, easing = MotionTokens.ease), initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 1f)) +
                slideInVertically(tween(580, easing = MotionTokens.ease)) { it / 24 },
            exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
            else fadeOut(tween(MotionTokens.LEAVE)) +
                scaleOut(tween(500, easing = MotionTokens.ease), targetScale = 0.94f,
                    transformOrigin = TransformOrigin(0.5f, 1f)) +
                slideOutVertically(tween(500, easing = MotionTokens.ease)) { it / 24 },
        ) { NowPlayingScreen(onClose = { UI.nowPlayingOpen = false }) }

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

        // 登录对话框（扫码 / Cookie）
        if (UI.loginDialogOpen && !landscape) LoginDialog(onClose = { UI.loginDialogOpen = false })

        // 歌单 / 我喜欢的音乐 曲目页
        val pref = UI.playlistOpen
        if (pref != null && !landscape) PlaylistScreen(pref, onClose = { UI.playlistOpen = null })
        }
    }
}

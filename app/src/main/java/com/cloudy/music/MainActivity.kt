package com.cloudy.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.cloudy.music.ui.CloudyApp
import com.cloudy.music.ui.DonateScreen
import com.cloudy.music.ui.NowPlayingScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Root() }
    }
}

@Composable
private fun Root() {
    Box(Modifier.fillMaxSize()) {
        CloudyApp()
        // 正在播放页：全屏覆盖层；有开有合（fade in / out），没有页面 Exit 的位移
        AnimatedVisibility(
            visible = UI.nowPlayingOpen,
            enter = fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
            exit = fadeOut(tween(MotionTokens.LEAVE)),
        ) { NowPlayingScreen(onClose = { UI.nowPlayingOpen = false }) }

        // 打赏作者页：同样的覆盖层，淡入淡出
        AnimatedVisibility(
            visible = UI.donateOpen,
            enter = fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
            exit = fadeOut(tween(MotionTokens.LEAVE)),
        ) { DonateScreen(onClose = { UI.donateOpen = false }) }
    }
}

package com.cloudy.music.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * 在当前的 LocalDensity 基础上再乘一个倍率，用来实现「界面大小」设置：
 * 既能在 Root 层整体缩放所有界面，也能在每个页面（首页 / 私人FM / 我的 / 播放页 / 设置）单独再缩放。
 */
@Composable
fun ScaledArea(scale: Float, content: @Composable () -> Unit) {
    if (scale <= 0f || kotlin.math.abs(scale - 1f) < 0.001f) {
        content()
        return
    }
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density((d.density * scale).coerceAtLeast(0.1f), d.fontScale),
        content = content,
    )
}

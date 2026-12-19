package com.cloudy.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

enum class RootTab { HOME, SEARCH, SETTINGS }

/** 播放页背景（Cloudy 的 backdrop 场景 backdropScenes，顺序与原名照搬）。 */
enum class BackdropStyle(val label: String) {
    STATIC("静态"),
    FOG("烟雾"),
    SILK("丝绸"),
    BOKEH("光斑"),
    AURORA("极光"),
    STARS("星空"),
    DEEP("深海"),
    RIPPLE("波纹"),
    MOON("月夜"),
}

/** 整个 App 的轻量状态（单进程单窗口，不引 ViewModel）。 */
object UI {
    var tab by mutableStateOf(RootTab.HOME)
    var nowPlayingOpen by mutableStateOf(false)
    var donateOpen by mutableStateOf(false)
    var dark by mutableStateOf(true)
    var motion by mutableStateOf(MotionLevel.FULL)
    var backdrop by mutableStateOf(BackdropStyle.SILK)

    /** 主题换色圆形扩散的起点（根坐标），null 表示不在扩散中。 */
    var revealOrigin by mutableStateOf<Offset?>(null)
    var revealToDark by mutableStateOf<Boolean?>(null)
}

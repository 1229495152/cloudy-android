package com.cloudy.music

import androidx.compose.animation.core.CubicBezierEasing

/**
 * Cloudy 的动效令牌，直接对应原项目 internal/app/ui_expand.go 与 motion_kit.go 里的取值：
 *   motionEase  = CubicBezier(0.22, 0.8, 0.24, 1)
 *   motionHover = 150ms ; motionPane = 280ms ; motionPage = 340ms ; motionLeave = 120ms
 *   motionFast  = spring 200ms ; motionLand = 300ms ; motionSwap = 260ms ; motionFade = 240ms
 *   growOpen    = spring 360ms bounce 0.12 ; growQuick = 300ms ; growClose = 260ms
 *   lensSlide   = spring 340ms ; themeReveal = 460ms ; revealFade = 180ms
 */
object MotionTokens {
    val ease = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)

    const val HOVER = 150
    const val PRESS = 90
    const val FAST = 200
    const val PANE = 280
    const val PAGE = 340
    const val LEAVE = 120
    const val LAND = 300
    const val SWAP = 260
    const val FADE = 240
    const val GROW_OPEN = 360
    const val GROW_QUICK = 300
    const val GROW_CLOSE = 260
    const val LENS = 340
    const val REVEAL = 460
    const val REVEAL_FADE = 180
}

/** 三个档位，和 Cloudy 的 motionOff / motionLite / motionFull 一致。 */
enum class MotionLevel { OFF, LITE, FULL }

/** 主题换色的整窗圆形扩散：圆周从被点的控件出发，一直盖到最远的角。 */
object RevealMath {
    /** grow = 1 - (1-t)^3 —— 原项目 theme_reveal.go 的曲线，开头快、尾端收。 */
    fun grow(t: Float): Float {
        val x = 1f - t.coerceIn(0f, 1f)
        return 1f - x * x * x
    }
}

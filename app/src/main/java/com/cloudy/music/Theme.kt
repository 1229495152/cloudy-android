package com.cloudy.music

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Cloudy 的调色板（原项目 internal/app/ui_kit.go 的 paletteFor）：
 * 深色 bg #141416 / sidebar #1c1c1f / accent oklch(0.66 0.2 22) = #f45058
 * 浅色 bg #ffffff / sidebar #f4f4f6 / accent oklch(0.6 0.21 24) = #e2333c
 */
data class CloudyPalette(
    val dark: Boolean,
    val bg: Color,
    val sidebar: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val hairline: Color,
    val hover: Color,
    val press: Color,
    val accent: Color,
    val onAccent: Color,
    val pane: Color,
    val cardShade: Color,
)

val DarkPalette = CloudyPalette(
    dark = true,
    bg = Color(0xFF141416),
    sidebar = Color(0xFF1C1C1F),
    text = Color(0xFFF5F5F7),
    muted = Color(0x8FEBEBF5),
    faint = Color(0x4DEBEBF5),
    hairline = Color(0x12FFFFFF),
    hover = Color(0x0FFFFFFF),
    press = Color(0x1AFFFFFF),
    accent = Color(0xFFF45058),
    onAccent = Color(0xFFFFFFFF),
    pane = Color(0xFF232327),
    cardShade = Color(0x73000000),
)

val LightPalette = CloudyPalette(
    dark = false,
    bg = Color(0xFFFFFFFF),
    sidebar = Color(0xFFF4F4F6),
    text = Color(0xFF1D1D1F),
    muted = Color(0x9E3C3C43),
    faint = Color(0x523C3C43),
    hairline = Color(0x12000000),
    hover = Color(0x0A000000),
    press = Color(0x14000000),
    accent = Color(0xFFE2333C),
    onAccent = Color(0xFFFFFFFF),
    pane = Color(0xFFF6F6F8),
    cardShade = Color(0x29000000),
)

val LocalCloudyPalette = staticCompositionLocalOf { DarkPalette }

/** Cloudy 的圆角规则：8 小件 · 14 卡片/行/封面 · 20 面板 · 26 最大（对话框/设置）· 999 胶囊 */
object Corners {
    const val small = 8
    const val card = 14
    const val pane = 20
    const val dialog = 26
    const val capsule = 999
}

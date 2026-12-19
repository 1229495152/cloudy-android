package com.cloudy.music

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * Cloudy 的默认字体族（internal/app/fonts.go defaultFontFamily）：
 * Windows 上是 "Noto Sans SC, Microsoft YaHei UI"。
 * 这里把 Noto Sans SC 的 Regular / Medium / Bold / ExtraBold 四个字重打进 APK，
 * 让手机/平板上也是电脑版 Cloudy 的那套字形和粗细对比（思源黑体同源）。
 */
val CloudySans = FontFamily(
    Font(R.font.noto_sans_sc_regular, FontWeight.Normal),
    Font(R.font.noto_sans_sc_medium, FontWeight.Medium),
    Font(R.font.noto_sans_sc_bold, FontWeight.SemiBold),
    Font(R.font.noto_sans_sc_bold, FontWeight.Bold),
    Font(R.font.noto_sans_sc_extrabold, FontWeight.ExtraBold),
    Font(R.font.noto_sans_sc_extrabold, FontWeight.Black),
)

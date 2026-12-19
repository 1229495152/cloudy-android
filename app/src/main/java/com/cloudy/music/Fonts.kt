package com.cloudy.music

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * Cloudy 的默认字体族（internal/app/fonts.go defaultFontFamily）：
 * Windows 上是 "Noto Sans SC, Microsoft YaHei UI"。
 * 这里把 Noto Sans SC 的 Regular / Medium / Bold 三个字重打进 APK，
 * 只保留 Cloudy 实际用的 400/500/700 三档（Cloudy 的 heading/section 最大 700），
 * 不引入 800/900，避免标题和列表整体过粗、发“吼”。
 */
val CloudySans = FontFamily(
    Font(R.font.noto_sans_sc_regular, FontWeight.Normal),
    Font(R.font.noto_sans_sc_medium, FontWeight.Medium),
    // 600 用 Medium，页面里出现的 "SemiBold" 都是列表/按钮级强调，不需要 700 的厚度
    Font(R.font.noto_sans_sc_medium, FontWeight.SemiBold),
    Font(R.font.noto_sans_sc_bold, FontWeight.Bold),
    Font(R.font.noto_sans_sc_bold, FontWeight.ExtraBold),
    Font(R.font.noto_sans_sc_bold, FontWeight.Black),
)

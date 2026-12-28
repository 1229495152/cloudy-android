package com.cloudy.music

/**
 * 墨水屏定制版（独立 applicationId：com.cloudy.music.eink，独立 eink 模块）。
 * 面向黑白墨水屏设备的高对比优化：固定浅色、纯黑字白底、静态界面、不加载专辑封面图片、不启用液态玻璃/动态背景。
 */
object EInk {
    val enabled: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music.eink"
}

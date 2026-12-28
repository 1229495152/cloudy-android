package com.cloudy.music

/**
 * 墨水屏定制版（独立 applicationId：com.cloudy.music.eink，独立 eink 模块）。
 * 面向黑白墨水屏设备的专用优化：
 *  · 浅色 / 深色两套高对比墨水屏配色（纯白底黑字 / 纯黑底白字）；
 *  · 封面通过 EInkCover 算法处理（对比度增强 + Floyd–Steinberg 16 级灰度抖动，可在设置切换/关闭）；
 *  · 默认静态界面 / 静态背景 / 关闭高刷新与沉浸（都可在设置里修改并保存）；
 *  · 不启用液态玻璃（仅主力版包名支持）。
 */
object EInk {
    val enabled: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music.eink"
}

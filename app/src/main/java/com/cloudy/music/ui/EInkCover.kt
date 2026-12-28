package com.cloudy.music.ui

import android.graphics.Bitmap
import android.graphics.Color
import com.cloudy.music.UI
import kotlin.math.roundToInt

/**
 * 墨水屏封面图像算法（EInk 版专用，参考 GitHub 上的电子纸图像处理实践）：
 *  · harperreed/eink-image：Floyd–Steinberg 误差扩散、对比度增强、误差扩散系数 0.8 左右抑制高光噪点；
 *  · YingLuoNou/EInk-Image-Toolkit：多级灰度（1/2/4-bit，对应 2/4/16 级灰度）量化；
 *  · mattcarter11/eink-dithering-tester：Floyd–Steinberg 误差扩散的对比与调参思路。
 *
 * 处理流程（mode = UI.einkCoverAlgo）：
 *  0 关闭：保留原图（墨水屏硬件会自己按灰度显示）；
 *  1 灰度增强： Rec.709 亮度 → 2%–98% 百分位自动色阶 → 对比度 1.18 → 轻微提亮暗部 → 灰度图；
 *  2 灰度抖动（默认）：在「灰度增强」基础上，按蛇形扫描做 Floyd–Steinberg 误差扩散，
 *    量化到 16 级灰度（4-bit，步长 17），扩散系数 0.85（略低于 1，减少高光椒盐噪点）。
 * 自动色阶与提亮暗部可避免彩色封面在黑白屏上糊成一团深色，抖动保留渐变层次。
 */
object EInkCover {
    fun process(src: Bitmap): Bitmap {
        val mode = UI.einkCoverAlgo
        if (mode <= 0) return src
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val lum = FloatArray(w * h)
        val hist = IntArray(256)
        for (i in px.indices) {
            val c = px[i]
            val l = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)
            lum[i] = l
            hist[l.toInt().coerceIn(0, 255)]++
        }
        // 2% / 98% 百分位自动色阶：拉满有限动态范围
        val total = w * h
        var acc = 0
        var lo = 0
        var hi = 255
        val lowTarget = (total * 0.02f).toInt()
        val highTarget = (total * 0.98f).toInt()
        for (v in 0..255) { acc += hist[v]; if (acc >= lowTarget) { lo = v; break } }
        acc = 0
        for (v in 0..255) { acc += hist[v]; if (acc >= highTarget) { hi = v; break } }
        val range = (hi - lo).coerceAtLeast(16)
        val contrast = if (mode == 1) 1.18f else 1.25f
        for (i in lum.indices) {
            var v = ((lum[i] - lo) / range).coerceIn(0f, 1f)
            v = ((v - 0.5f) * contrast + 0.5f).coerceIn(0f, 1f)
            // 轻微提亮暗部，避免暗色封面在墨水屏上糊成黑块
            v = 0.05f + 0.95f * v
            lum[i] = v * 255f
        }
        if (mode == 1) {
            for (i in px.indices) {
                val g = lum[i].roundToInt().coerceIn(0, 255)
                px[i] = Color.argb(255, g, g, g)
            }
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }
        // Floyd–Steinberg 蛇形误差扩散，量化到 16 级灰度（4-bit）
        val levels = 16
        val step = 255f / (levels - 1)
        val diffusion = 0.85f
        for (y in 0 until h) {
            val leftToRight = (y and 1) == 0
            val start = if (leftToRight) 0 else w - 1
            val end = if (leftToRight) w else -1
            val dx = if (leftToRight) 1 else -1
            var x = start
            while (x != end) {
                val idx = y * w + x
                val old = lum[idx].coerceIn(0f, 255f)
                val q = (old / step).roundToInt().coerceIn(0, levels - 1) * step
                val err = (old - q) * diffusion
                lum[idx] = q
                if (x + dx in 0 until w) lum[idx + dx] += err * 7f / 16f
                if (y + 1 < h) {
                    val below = idx + w
                    if (x - dx in 0 until w) lum[below - dx] += err * 3f / 16f
                    lum[below] += err * 5f / 16f
                    if (x + 2 * dx in 0 until w) lum[below + dx] += err * 1f / 16f
                }
                x += dx
            }
        }
        for (i in px.indices) {
            val g = lum[i].roundToInt().coerceIn(0, 255)
            px[i] = Color.argb(255, g, g, g)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

package com.cloudy.music.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 从封面取色（Cloudy cover_palette.go / silkColors 的简化版）：
 * 取封面平均色的色相，按亮度档位派生 深底 / 主色1 / 主色2 / 亮丝 四个颜色。
 * 封面图直接复用 [CoverCache]（内存 + 磁盘），不再为取色单独下一次网络。
 */
object CoverColors {
    private val cache = ConcurrentHashMap<String, List<Color>>()

    fun cached(url: String): List<Color>? = cache[url]

    /** 清理取色缓存（配合「清理缓存」使用）。 */
    fun clear() { cache.clear() }

    suspend fun palette(url: String): List<Color> = withContext(Dispatchers.IO) {
        cached(url)?.let { return@withContext it }
        try {
            val ib = CoverCache.load(url.replace("http://", "https://")) ?: return@withContext emptyList()
            val bmp = ib.asAndroidBitmap()
            // 取 24x24 采样求平均色
            val small = android.graphics.Bitmap.createScaledBitmap(bmp, 24, 24, true)
            var r = 0.0; var g = 0.0; var b = 0.0; var n = 0
            for (y in 0 until 24) for (x in 0 until 24) {
                val p = small.getPixel(x, y)
                r += (p shr 16 and 0xFF); g += (p shr 8 and 0xFF); b += (p and 0xFF); n++
            }
            val ar = (r / n).toFloat(); val ag = (g / n).toFloat(); val ab = (b / n).toFloat()
            val hsv = FloatArray(3); android.graphics.Color.RGBToHSV(ar.toInt(), ag.toInt(), ab.toInt(), hsv)
            val h = hsv[0]; val s = hsv[1].coerceAtLeast(0.25f)
            val out = listOf(
                Color(android.graphics.Color.HSVToColor(floatArrayOf(h, (s * 0.9f).coerceAtMost(1f), 0.16f))),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(h, (s * 1.1f).coerceAtMost(1f), 0.42f))),
                Color(android.graphics.Color.HSVToColor(floatArrayOf((h + 26f) % 360f, s, 0.55f))),
                Color(android.graphics.Color.HSVToColor(floatArrayOf((h + 332f) % 360f, s * 0.7f, 0.82f))),
            )
            cache[url] = out
            out
        } catch (e: Exception) { emptyList() }
    }
}

package com.cloudy.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloudy.music.LocalCloudyPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/** 极简内存封面缓存（不引第三方图片库）。 */
private val cache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 120
})

/** 同步取内存里已加载的封面（用于共享元素动画首帧不黑闪）。 */
fun cachedCover(url: String): ImageBitmap? {
    if (url.isBlank()) return null
    return synchronized(cache) { cache[url.replace("http://", "https://")] }
}

private suspend fun loadBitmap(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    synchronized(cache) { cache[url] }?.let { return@withContext it }
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        val bytes = c.inputStream.use { it.readBytes() }
        // 有些封面原图上千像素宽（解码后几百 MB）——按 512 边长降采样后再解码。
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let {
            val b = it.asImageBitmap(); synchronized(cache) { cache[url] = b }; b
        }
    } catch (e: Exception) { null }
}

@Composable
fun CoverImage(url: String, size: Dp, corner: Int = 14) {
    val p = LocalCloudyPalette.current
    val norm = url.replace("http://", "https://")
    // 先用同步缓存初始化，已经加载过的封面在重组/共享元素动画里不会先闪一帧空黑框
    var bmp by remember(norm) { mutableStateOf(cachedCover(url)) }
    LaunchedEffect(norm) {
        if (norm.isNotBlank() && bmp == null) bmp = loadBitmap(norm)
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(corner.dp)).background(p.hover)) {
        bmp?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

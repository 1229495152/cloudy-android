package com.cloudy.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.LocalCloudyPalette
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 封面缓存：内存 LRU + 磁盘 LRU（cacheDir/covers）。
 * - 列表 / 迷你条 / 播放页 / 车载页共用同一份缓存；切歌时封面直接从内存命中，不再每次重新走网络。
 * - 磁盘保存的是降采样到 <=512px 的 JPEG（几十 KB），冷启动也只需读本地文件。
 * - 同一 URL 的并发请求合并为一次下载（single-flight）。
 */
object CoverCache {
    private const val TAG = "CloudyCover"
    private const val MEM_MAX_BYTES = 48 * 1024 * 1024   // 内存上限约 48MB
    private const val DISK_MAX_BYTES = 160L * 1024 * 1024
    private const val DISK_KEEP_BYTES = 120L * 1024 * 1024
    private const val DISK_MAX_FILES = 1200
    private const val DISK_KEEP_FILES = 900
    private const val MAX_EDGE = 512

    @Volatile private var appContext: Context? = null
    private val flights = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    private val mem = object : LruCache<String, ImageBitmap>(MEM_MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val diskDir: File?
        get() = appContext?.let { File(it.cacheDir, "covers").apply { if (!exists()) mkdirs() } }

    fun init(context: Context) { appContext = context.applicationContext }

    private fun norm(url: String): String = url.replace("http://", "https://").trim()

    /** 同步读内存（共享元素动画 / 果冻动画首帧用）。 */
    fun cached(url: String): ImageBitmap? {
        val n = norm(url); if (n.isEmpty()) return null
        return mem.get(n)
    }

    /** 内存缓存里的封面张数（LruCache.size() 返回的是按 sizeOf 加权后的总字节数，这里要的是条目数）。 */
    fun memoryCount(): Int = mem.snapshot().size

    /** 预取：把封面读进内存缓存（磁盘有就读盘，没有再下载）。 */
    suspend fun preload(url: String) { load(url) }

    /** 取封面：内存 → 磁盘 → 网络，成功写回内存与磁盘。 */
    suspend fun load(url: String): ImageBitmap? {
        val n = norm(url); if (n.isEmpty()) return null
        mem.get(n)?.let { return it }
        val mine = CompletableDeferred<ImageBitmap?>()
        val other = flights.putIfAbsent(n, mine)
        if (other != null) return other.await()
        try {
            val r = withContext(Dispatchers.IO) { loadFromDisk(n) ?: loadFromNetwork(n) }
            if (r != null) mem.put(n, r)
            mine.complete(r)
            return r
        } catch (e: Exception) {
            mine.complete(null)
            return null
        } finally {
            flights.remove(n, mine)
        }
    }

    private fun fileName(n: String): String {
        val md = MessageDigest.getInstance("SHA-1").digest(n.toByteArray(Charsets.UTF_8))
        return md.joinToString("") { "%02x".format(it) } + ".jpg"
    }

    private fun loadFromDisk(n: String): ImageBitmap? {
        val dir = diskDir ?: return null
        val f = File(dir, fileName(n))
        if (!f.isFile || f.length() <= 0L) return null
        return try {
            val b = BitmapFactory.decodeFile(f.absolutePath)
            if (b == null) { f.delete(); null } else {
                f.setLastModified(System.currentTimeMillis())
                android.util.Log.d(TAG, "disk hit ${f.name.take(8)} (${f.length()}B)")
                b.asImageBitmap()
            }
        } catch (e: Exception) { null }
    }

    private fun loadFromNetwork(n: String): ImageBitmap? {
        try {
            val c = URL(n).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.setRequestProperty("Referer", "https://music.163.com/")
            val bytes = c.inputStream.use { it.readBytes() }
            // 有些封面原图上千像素宽（解码后几百 MB）——按 512 边长降采样后再解码。
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > MAX_EDGE || bounds.outHeight / sample > MAX_EDGE) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            saveToDisk(n, bmp)
            android.util.Log.d(TAG, "network ${fileName(n).take(8)} (${bytes.size}B -> ${bmp.width}x${bmp.height})")
            return bmp.asImageBitmap()
        } catch (e: Exception) { return null }
    }

    private fun saveToDisk(n: String, bmp: Bitmap) {
        val dir = diskDir ?: return
        try {
            val tmp = File(dir, fileName(n) + ".tmp")
            tmp.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 86, out) }
            val dst = File(dir, fileName(n))
            if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
            dst.setLastModified(System.currentTimeMillis())
            pruneDisk(dir)
        } catch (_: Exception) { }
    }

    private fun pruneDisk(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (total <= DISK_MAX_BYTES && count <= DISK_MAX_FILES) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total > DISK_KEEP_BYTES || count > DISK_KEEP_FILES) { total -= f.length(); count--; f.delete() }
        }
    }

    /** 磁盘缓存占用（字节）。 */
    fun diskSizeBytes(): Long =
        diskDir?.listFiles { f -> f.isFile && f.name.endsWith(".jpg") }?.sumOf { it.length() } ?: 0L

    /** 清理全部封面缓存（内存 + 磁盘）。 */
    fun clearAll() {
        mem.evictAll()
        diskDir?.listFiles()?.forEach { runCatching { it.delete() } }
    }
}

/** 同步取内存里已加载的封面（用于共享元素动画首帧不黑闪）。 */
fun cachedCover(url: String): ImageBitmap? = CoverCache.cached(url)

@Composable
fun CoverImage(url: String, size: Dp, corner: Int = 14) {
    // 墨水屏版：专辑封面是彩色图，在黑白墨水屏上会变成一团深灰/黑色块且刷新慢。
    // 换成浅灰描边占位（中间一个 ♪），让歌曲列表整页保持白底黑字、高对比可读。
    if (com.cloudy.music.EInk.enabled) {
        val shape = RoundedCornerShape(corner.dp)
        androidx.compose.foundation.layout.Box(
            Modifier.size(size).clip(shape).background(Color(0xFFE9E9E9)).border(1.dp, Color(0xFF8A8A8A), shape),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            if (size >= 28.dp) {
                androidx.compose.material3.Text(
                    "♪", color = Color(0xFF444444),
                    fontSize = (size.value * 0.38f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            }
        }
        return
    }
    val p = LocalCloudyPalette.current
    val norm = url.replace("http://", "https://")
    // 先用同步缓存初始化，已经加载过的封面在重组 / 共享元素动画里不会先闪一帧空黑框
    var bmp by remember(norm) { mutableStateOf(cachedCover(url)) }
    LaunchedEffect(norm) {
        if (norm.isNotBlank() && bmp == null) bmp = CoverCache.load(norm)
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(corner.dp)).background(p.hover)) {
        bmp?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

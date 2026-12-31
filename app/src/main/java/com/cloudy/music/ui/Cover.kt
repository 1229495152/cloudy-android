package com.cloudy.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 图片缓存的种类（不只是歌曲封面）：
 *  · SONG：歌曲 / 歌单 / 播放页 / 迷你条 / 车载用封面，磁盘沿用 cacheDir/covers，160MB / 1200 张；
 *  · ARTIST：歌手头像，磁盘 cacheDir/covers/artists，64MB / 500 张；
 *  · ALBUM：专辑封面（专辑详情页、歌手页「专辑」分页、飞行封面），磁盘 cacheDir/covers/albums，120MB / 1000 张。
 * 歌手头像与专辑封面除了写磁盘，还会进独立的内存「置顶缓存」pinned（约 24MB），
 * 不会被海量歌曲封面从 LRU 里挤掉；再次进入歌手页 / 专辑页时同步内存命中，首帧就有图，不再空白闪一下。
 */
enum class ArtworkKind(
    val dir: String,
    val diskMaxBytes: Long,
    val keepBytes: Long,
    val maxFiles: Int,
    val keepFiles: Int,
) {
    SONG("", 160L * 1024 * 1024, 120L * 1024 * 1024, 1200, 900),
    ARTIST("artists", 64L * 1024 * 1024, 48L * 1024 * 1024, 500, 350),
    ALBUM("albums", 120L * 1024 * 1024, 90L * 1024 * 1024, 1000, 700),
}

/**
 * 图片缓存：内存 LRU + 内存置顶区（歌手头像 / 专辑封面）+ 分类磁盘 LRU（cacheDir/covers[/artists|/albums]）。
 * - 列表 / 迷你条 / 播放页 / 车载页 / 歌手页 / 专辑页 / 歌手页专辑网格共用同一套缓存；
 * - 磁盘保存降采样到 <=512px 的 JPEG，冷启动直接读本地文件；
 * - 同一 URL 的并发请求合并为一次下载（single-flight）。
 */
object CoverCache {
    private const val TAG = "CloudyCover"
    private const val MEM_MAX_BYTES = 48 * 1024 * 1024
    private const val PINNED_MAX_BYTES = 24 * 1024 * 1024
    private const val MAX_EDGE = 512

    @Volatile private var appContext: Context? = null
    private val flights = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    /** 歌曲封面等大流量图片的内存 LRU。 */
    private val mem = object : LruCache<String, ImageBitmap>(MEM_MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    /** 歌手头像 / 专辑封面的置顶内存缓存：不会被歌曲封面挤出去。 */
    private val pinned = object : LruCache<String, ImageBitmap>(PINNED_MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val coversRoot: File?
        get() = appContext?.let { File(it.cacheDir, "covers").apply { if (!exists()) mkdirs() } }

    private fun dirFor(kind: ArtworkKind): File? = coversRoot?.let { root ->
        if (kind.dir.isEmpty()) root else File(root, kind.dir).apply { if (!exists()) mkdirs() }
    }

    fun init(context: Context) { appContext = context.applicationContext }

    private fun norm(url: String): String = url.replace("http://", "https://").trim()

    /** 同步读内存（共享元素动画 / 歌手页 / 专辑页首帧用）：先查置顶内存，再查普通内存。 */
    fun cached(url: String): ImageBitmap? {
        val n = norm(url); if (n.isEmpty()) return null
        return pinned.get(n) ?: mem.get(n)
    }

    /** 内存缓存里的图片张数（含歌曲封面 + 歌手头像 + 专辑封面）。 */
    fun memoryCount(): Int = mem.snapshot().size + pinned.snapshot().size

    /** 预取：把图片读进内存缓存（磁盘有就读盘，没有再下载）；歌手头像 / 专辑封面会进置顶内存。 */
    suspend fun preload(url: String, kind: ArtworkKind = ArtworkKind.SONG) { load(url, kind) }

    /** 取图片：置顶内存 → 普通内存 → 对应分类磁盘 → 网络，成功写回内存与对应分类磁盘。 */
    suspend fun load(url: String, kind: ArtworkKind = ArtworkKind.SONG): ImageBitmap? {
        val n = norm(url); if (n.isEmpty()) return null
        pinned.get(n)?.let { return it }
        mem.get(n)?.let { return it }
        val mine = CompletableDeferred<ImageBitmap?>()
        val other = flights.putIfAbsent(n, mine)
        if (other != null) return other.await()
        try {
            val r = withContext(Dispatchers.IO) { loadFromDisk(n, kind) ?: loadFromNetwork(n, kind) }
            if (r != null) {
                if (kind == ArtworkKind.SONG) mem.put(n, r) else pinned.put(n, r)
            }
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

    private fun loadFromDisk(n: String, kind: ArtworkKind): ImageBitmap? {
        val dir = dirFor(kind) ?: return null
        val f = File(dir, fileName(n))
        if (!f.isFile || f.length() <= 0L) return null
        return try {
            val b = BitmapFactory.decodeFile(f.absolutePath)
            if (b == null) { f.delete(); null } else {
                f.setLastModified(System.currentTimeMillis())
                android.util.Log.d(TAG, "${kind.name.lowercase()} disk hit ${f.name.take(8)} (${f.length()}B)")
                // 磁盘里保存的是原始彩色降采样图；墨水屏版在内存中按当前算法处理
                if (com.cloudy.music.EInk.enabled) EInkCover.process(b).asImageBitmap() else b.asImageBitmap()
            }
        } catch (e: Exception) { null }
    }

    private fun loadFromNetwork(n: String, kind: ArtworkKind): ImageBitmap? {
        try {
            val c = URL(n).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.setRequestProperty("Referer", "https://music.163.com/")
            val bytes = c.inputStream.use { it.readBytes() }
            // 有些原图上千像素宽（解码后几百 MB）——按 512 边长降采样后再解码。
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > MAX_EDGE || bounds.outHeight / sample > MAX_EDGE) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            saveToDisk(n, bmp, kind)
            android.util.Log.d(TAG, "${kind.name.lowercase()} network ${fileName(n).take(8)} (${bytes.size}B -> ${bmp.width}x${bmp.height})")
            return if (com.cloudy.music.EInk.enabled) EInkCover.process(bmp).asImageBitmap() else bmp.asImageBitmap()
        } catch (e: Exception) { return null }
    }

    private fun saveToDisk(n: String, bmp: Bitmap, kind: ArtworkKind) {
        val dir = dirFor(kind) ?: return
        try {
            val tmp = File(dir, fileName(n) + ".tmp")
            tmp.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 86, out) }
            val dst = File(dir, fileName(n))
            if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
            dst.setLastModified(System.currentTimeMillis())
            pruneDisk(dir, kind)
        } catch (_: Exception) { }
    }

    /** 每个分类独立按 LRU 淘汰（歌手头像 / 专辑封面不会被歌曲封面挤掉）。 */
    private fun pruneDisk(dir: File, kind: ArtworkKind) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (total <= kind.diskMaxBytes && count <= kind.maxFiles) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total > kind.keepBytes || count > kind.keepFiles) { total -= f.length(); count--; f.delete() }
        }
    }

    /** 磁盘缓存占用（字节）：歌曲封面 + 歌手头像 + 专辑封面全部计入。 */
    fun diskSizeBytes(): Long {
        val root = coversRoot ?: return 0L
        return root.walkTopDown().filter { it.isFile && it.name.endsWith(".jpg") }.sumOf { it.length() }
    }

    /** 只清内存（切换墨水屏封面算法时用；磁盘原始图保留，下次按新算法重新处理）。 */
    fun evictMemoryOnly() {
        pinned.evictAll()
        mem.evictAll()
    }

    /** 清理全部图片缓存（内存置顶区 + 内存 LRU + 磁盘所有分类目录）。 */
    fun clearAll() {
        pinned.evictAll()
        mem.evictAll()
        coversRoot?.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
    }
}

/** 同步取内存里已加载的图片（用于共享元素动画首帧不黑闪）。 */
fun cachedCover(url: String): ImageBitmap? = CoverCache.cached(url)

@Composable
fun CoverImage(url: String, size: Dp, corner: Int = 14, kind: ArtworkKind = ArtworkKind.SONG) {
    val p = LocalCloudyPalette.current
    val norm = url.replace("http://", "https://")
    // 墨水屏版：算法档位变化时重新从内存缓存加载（EInkCover 会做灰度增强 / 抖动处理）
    val coverAlgo = if (com.cloudy.music.EInk.enabled) com.cloudy.music.UI.einkCoverAlgo else 0
    // 先用同步缓存初始化，已经加载过的图片在重组 / 共享元素动画里不会先闪一帧空黑框
    var bmp by remember(norm, coverAlgo, kind) { mutableStateOf(cachedCover(url)) }
    LaunchedEffect(norm, coverAlgo, kind) {
        if (norm.isNotBlank() && bmp == null) bmp = CoverCache.load(norm, kind)
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(corner.dp)).background(p.hover)) {
        bmp?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

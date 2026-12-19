package com.cloudy.music.classic

// [Cloudy Fingerprint] CLOUDY-FP-2026-fb65c5fa215d3400-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.cloudy.music.LyricDoc
import com.cloudy.music.NetEase
import com.cloudy.music.Track

/**
 * 经典版播放器：MediaPlayer + 标准 LRC 歌词。
 * 与主版本相比去掉 ExoPlayer / 前台服务 / 通知 / 动态背景，只保留最核心的在线播放能力。
 */
object LegacyPlayer {
    enum class Mode(val label: String) { ORDER("顺序"), REPEAT_ALL("循环"), REPEAT_ONE("单曲"), SHUFFLE("随机") }

    var queue: List<Track> = emptyList()
    var index: Int = -1
    var current: Track? = null
    var playing: Boolean = false
    var prepared: Boolean = false
    var positionMs: Long = 0L
    var durationMs: Long = 0L
    var lyric: LyricDoc? = null
    var mode: Mode = Mode.ORDER
    var onState: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private var mp: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var ticking = false
    private val ticker = object : Runnable {
        override fun run() {
            val p = mp
            if (p != null) {
                try {
                    if (playing) positionMs = p.currentPosition.toLong()
                    val d = p.duration
                    if (d > 0) durationMs = d.toLong()
                } catch (_: Exception) { }
            }
            if (playing) onState?.invoke()
            if (ticking) handler.postDelayed(this, 200)
        }
    }

    fun init(ctx: Context) {
        if (!ticking) {
            ticking = true
            handler.post(ticker)
        }
    }

    fun release() {
        ticking = false
        handler.removeCallbacks(ticker)
        releaseMp()
    }

    fun setQueue(list: List<Track>, start: Int) {
        queue = list
        playAt(start)
    }

    fun playAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        val t = queue[i]
        current = t
        positionMs = 0L
        durationMs = t.durationMs
        playing = true
        prepared = false
        lyric = null
        releaseMp()
        onState?.invoke()
        Thread {
            val url = resolveUrl(t)
            val ly = runCatching { NetEase.lyric(t.id) }.getOrNull()
            handler.post {
                if (current?.id != t.id) return@post
                lyric = ly
                if (url == null) {
                    playing = false
                    onState?.invoke()
                    onError?.invoke("这首暂时拿不到播放地址（可能需要登录或版权受限）")
                    return@post
                }
                startUrl(url)
            }
        }.start()
    }

    private fun resolveUrl(t: Track): String? {
        val hasCookie = NetEase.cookie.isNotBlank()
        val usable: (String?) -> String? = { u ->
            u?.takeIf { it.isNotBlank() }?.let { if (Build.VERSION.SDK_INT < 21) it.replace("https://", "http://") else it }
        }
        if (hasCookie) {
            runCatching { NetEase.songUrl(t.id, "standard", withCookie = true) }.getOrNull()?.let { usable(it)?.let { u -> return u } }
        }
        runCatching { NetEase.songUrl(t.id, "standard", withCookie = false) }.getOrNull()?.let { usable(it)?.let { u -> return u } }
        return null
    }

    private fun startUrl(url: String) {
        try {
            releaseMp()
            val p = MediaPlayer()
            p.setAudioStreamType(AudioManager.STREAM_MUSIC)
            p.setOnPreparedListener { player ->
                prepared = true
                try { if (playing) player.start() } catch (_: Exception) { }
                try { durationMs = player.duration.toLong() } catch (_: Exception) { }
                onState?.invoke()
            }
            p.setOnCompletionListener { onTrackEnded() }
            p.setOnErrorListener { _, what, extra ->
                prepared = false
                playing = false
                onState?.invoke()
                onError?.invoke("播放失败（$what/$extra）")
                true
            }
            p.setDataSource(url)
            mp = p
            p.prepareAsync()
        } catch (e: Exception) {
            playing = false
            onState?.invoke()
            onError?.invoke("播放失败：${e.message}")
        }
    }

    private fun releaseMp() {
        try { mp?.release() } catch (_: Exception) { }
        mp = null
        prepared = false
    }

    fun toggle() {
        val p = mp
        if (p == null) {
            if (current != null) playAt(index)
            return
        }
        playing = !playing
        try {
            if (playing) p.start() else p.pause()
        } catch (e: Exception) {
            playing = false
            onError?.invoke("播放控制失败：${e.message}")
        }
        onState?.invoke()
    }

    fun seekTo(ms: Long) {
        val p = mp ?: return
        val target = ms.coerceIn(0L, maxOf(durationMs, 1L))
        try { p.seekTo(target.toInt()) } catch (_: Exception) { }
        positionMs = target
        onState?.invoke()
    }

    fun cycleMode() {
        mode = Mode.entries[(mode.ordinal + 1) % Mode.entries.size]
        onState?.invoke()
    }

    private fun randomOther(): Int {
        val n = queue.size
        if (n <= 1) return 0
        var r: Int
        do { r = (0 until n).random() } while (r == index)
        return r
    }

    private fun onTrackEnded() {
        if (queue.isEmpty()) return
        when (mode) {
            Mode.REPEAT_ONE -> playAt(index)
            Mode.SHUFFLE -> playAt(randomOther())
            Mode.REPEAT_ALL -> playAt((index + 1) % queue.size)
            Mode.ORDER -> {
                if (index < queue.size - 1) playAt(index + 1)
                else {
                    playing = false
                    positionMs = durationMs
                    try { mp?.pause() } catch (_: Exception) { }
                    onState?.invoke()
                }
            }
        }
    }

    fun next() {
        if (queue.isEmpty()) return
        if (mode == Mode.SHUFFLE) playAt(randomOther())
        else playAt(if (index < queue.size - 1) index + 1 else 0)
    }

    fun prev() {
        if (queue.isEmpty()) return
        if (mode == Mode.SHUFFLE) playAt(randomOther())
        else playAt(if (index > 0) index - 1 else queue.size - 1)
    }
}

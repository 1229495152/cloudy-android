package com.cloudy.music

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 最小可用的在线播放器：MediaPlayer 流式播放 + 每秒推进的进度。
 * 对应 Cloudy 的 internal/player：播控（play/pause/seek/next/prev）、进度、歌词对时。
 */
object Player {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mp: MediaPlayer? = null

    var queue by mutableStateOf<List<Track>>(emptyList())
    var index by mutableStateOf(-1)
    var current by mutableStateOf<Track?>(null)
    var playing by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var lyric by mutableStateOf<LyricDoc?>(null)
    var toast by mutableStateOf<String?>(null)

    private var tickJob: kotlinx.coroutines.Job? = null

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
        startTick()
        scope.launch {
            lyric = null
            try {
                val url = withContext(Dispatchers.IO) { NetEase.songUrl(t.id, UI.quality.level) }
                val ly = withContext(Dispatchers.IO) { NetEase.lyric(t.id) }
                lyric = ly
                if (url == null) { toast = "这首暂时拿不到播放地址（VIP 或版权受限）"; playing = false; return@launch }
                withContext(Dispatchers.IO) { startPlayer(url) }
            } catch (e: Exception) {
                toast = "加载失败：${e.message}"
                playing = false
            }
        }
    }

    private fun startPlayer(url: String) {
        try { mp?.release() } catch (_: Exception) {}
        mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(url)
            prepareAsync()
            setOnPreparedListener { it.start(); playing = true }
            setOnCompletionListener { next() }
            setOnErrorListener { _, _, _ -> playing = false; true }
        }
    }

    private fun startTick() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                delay(200)
                val p = try { mp?.currentPosition?.toLong() ?: positionMs } catch (_: Exception) { positionMs }
                if (playing) positionMs = p.coerceAtLeast(positionMs.coerceAtMost(p))
                val d = try { mp?.duration?.toLong() ?: 0L } catch (_: Exception) { 0L }
                if (d > 0) durationMs = d
                if (playing && positionMs >= durationMs && durationMs > 0) { positionMs = durationMs }
            }
        }
    }

    fun toggle() {
        val m = mp ?: run { if (current != null) playAt(index); return }
        try {
            if (m.isPlaying) { m.pause(); playing = false } else { m.start(); playing = true }
        } catch (_: Exception) {}
    }

    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0, maxOf(durationMs, 1))
        try { mp?.seekTo(positionMs.toInt()) } catch (_: Exception) {}
    }

    fun next() { if (queue.isNotEmpty()) playAt((index + 1) % queue.size) }
    fun prev() { if (queue.isNotEmpty()) playAt((index - 1 + queue.size) % queue.size) }

    fun clearToast() { toast = null }
}

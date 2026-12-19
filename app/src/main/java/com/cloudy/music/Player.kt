package com.cloudy.music

// [Cloudy Fingerprint] CLOUDY-FP-2026-a4cbe20cb83dfe18-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 在线播放器：Media3 ExoPlayer 流式播放 + 每 200ms 推进的进度。
 * （原先用 android.media.MediaPlayer 在 SM-W7024 上对网易 CDN 的 HTTPS MP3 报
 *  (1, -1005)/( -38, 0)，onPrepared 永远不到；换 ExoPlayer 走标准 HTTP 数据源。）
 */
object Player {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var exo: ExoPlayer? = null
    private var prepared = false
    private var playGeneration = 0
    private var appContext: Context? = null
    private const val TAG = "CloudyPlayer"

    var queue by mutableStateOf<List<Track>>(emptyList())
    var index by mutableStateOf(-1)
    var current by mutableStateOf<Track?>(null)
    var playing by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var lyric by mutableStateOf<LyricDoc?>(null)
    var toast by mutableStateOf<String?>(null)
    var playMode by mutableStateOf(PlayMode.ORDER)

    private var tickJob: kotlinx.coroutines.Job? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && playing) {
                toggle()
            }
        }
    }

    fun init(ctx: Context) {
        if (appContext == null) {
            appContext = ctx.applicationContext
            runCatching {
                ContextCompat.registerReceiver(
                    appContext!!, noisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }
        }
    }

    fun setQueue(list: List<Track>, start: Int) {
        queue = list
        playAt(start)
    }

    fun playAt(i: Int) {
        if (i !in queue.indices) return
        val ctx = appContext ?: return
        val gen = ++playGeneration
        index = i
        val t = queue[i]
        current = t
        positionMs = 0L
        durationMs = t.durationMs
        playing = true
        prepared = false
        PlaybackService.update(ctx, t, true)
        try { exo?.release() } catch (_: Exception) {}
        exo = null
        startTick()
        scope.launch {
            lyric = null
            try {
                val url = withContext(Dispatchers.IO) { resolveStreamUrl(t) }
                if (gen != playGeneration) return@launch
                val ly = withContext(Dispatchers.IO) { NetEase.lyric(t.id) }
                if (gen != playGeneration) return@launch
                lyric = ly
                android.util.Log.d(TAG, "lyric lines=${ly.lines.size} wordTimed=${ly.lines.count { it.words.isNotEmpty() }}")
                if (url == null) {
                    toast = "这首暂时拿不到播放地址（VIP 或版权受限）"
                    playing = false
                    PlaybackService.update(ctx, t, false)
                    android.util.Log.w(TAG, "no url for id=${t.id} ${t.name}")
                    return@launch
                }
                startPlayer(ctx, url, t)
            } catch (e: Exception) {
                if (gen == playGeneration) {
                    toast = "加载失败：${e.message}"
                    playing = false
                }
                android.util.Log.w(TAG, "load failed id=${t.id}: ${e.message}")
            }
        }
    }

    /**
     * 取流地址：带 Cookie 的高档位地址先做一次 Range 探测（非会员会拿到 CDN 403 的“假”地址），
     * 不可用就退回匿名档位（网易匿名最多给 standard，但一定能播）。
     */
    private suspend fun resolveStreamUrl(t: Track): String? = withContext(Dispatchers.IO) {
        val wanted = UI.quality
        if (NetEase.cookie.isNotBlank()) {
            val hi = runCatching { NetEase.songUrl(t.id, wanted.level, withCookie = true) }.getOrNull()
            if (hi != null && NetEase.audioReachable(hi)) {
                android.util.Log.d(TAG, "stream url: account EAPI level=${wanted.level}")
                return@withContext hi
            }
            android.util.Log.d(TAG, "stream url: account EAPI level=${wanted.level} unavailable, fallback anonymous")
        }
        val anon = runCatching { NetEase.songUrl(t.id, wanted.level, withCookie = false) }.getOrNull()
            ?: runCatching { NetEase.songUrl(t.id, "standard", withCookie = false) }.getOrNull()
        android.util.Log.d(TAG, "stream url: anonymous ${if (anon == null) "null" else "ok"}")
        anon
    }

    private fun startPlayer(ctx: Context, url: String, t: Track) {
        try { exo?.release() } catch (_: Exception) {}
        prepared = false
        try {
            android.util.Log.d(TAG, "starting exo host=${url.substringAfter("://").substringBefore("/")}")
            val attrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .setDefaultRequestProperties(mapOf(
                    "Referer" to "https://music.163.com/",
                    "Accept" to "*/*",
                ))
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(20000)
            val p = ExoPlayer.Builder(ctx)
                .setAudioAttributes(attrs, true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setMediaSourceFactory(DefaultMediaSourceFactory(http))
                .build()
            exo = p
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_READY -> {
                            prepared = true
                            if (p.duration != C.TIME_UNSET && p.duration > 0) durationMs = p.duration
                            p.playWhenReady = playing
                            PlaybackService.update(ctx, t, playing)
                            android.util.Log.d(TAG, "ready duration=${p.duration} playing=$playing")
                        }
                        Player.STATE_ENDED -> onTrackEnded()
                        Player.STATE_BUFFERING -> android.util.Log.d(TAG, "buffering")
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    android.util.Log.d(TAG, "isPlaying=$isPlaying")
                }

                override fun onPlayerError(error: PlaybackException) {
                    prepared = false
                    playing = false
                    PlaybackService.update(ctx, current, false)
                    toast = "播放失败：${error.errorCodeName}"
                    android.util.Log.w(TAG, "exo error ${error.errorCodeName} msg=${error.message} cause=${error.cause?.message}")
                }
            })
            val item = MediaItem.Builder()
                .setUri(url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.name)
                        .setArtist(t.artists)
                        .build()
                )
                .build()
            p.setMediaItem(item)
            p.prepare()
            p.playWhenReady = playing
        } catch (e: Exception) {
            prepared = false
            playing = false
            PlaybackService.update(ctx, t, false)
            toast = "播放失败：${e.message}"
            android.util.Log.w(TAG, "startPlayer failed: ${e.message}")
        }
    }

    private fun startTick() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                delay(50)
                if (playing) {
                    val p = exo?.currentPosition?.toLong() ?: positionMs
                    if (p >= 0) positionMs = p
                }
                val d = exo?.duration ?: 0L
                if (d > 0 && d != C.TIME_UNSET) durationMs = d
            }
        }
    }

    fun toggle() {
        val p = exo
        if (p == null) {
            if (current != null) {
                if (playing) playing = false else playAt(index)
            }
            return
        }
        // ExoPlayer 在缓冲/未准备好时也可以先把 playWhenReady 改好；准备好后自动按它播或停。
        playing = !playing
        appContext?.let { PlaybackService.update(it, current, playing) }
        try {
            p.playWhenReady = playing
            android.util.Log.d(TAG, if (playing) "resumed" else "paused")
        } catch (e: Exception) {
            toast = "播放控制失败：${e.message}"
            android.util.Log.w(TAG, "toggle failed: ${e.message}")
        }
    }

    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0, maxOf(durationMs, 1))
        try { exo?.seekTo(positionMs) } catch (_: Exception) {}
    }

    /** 供歌词扫光在每帧读取的当前播放位置。 */
    fun positionNow(): Long = try { exo?.currentPosition ?: positionMs } catch (_: Exception) { positionMs }

    fun cyclePlayMode() {
        playMode = PlayMode.entries[(playMode.ordinal + 1) % PlayMode.entries.size]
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
        when (playMode) {
            PlayMode.REPEAT_ONE -> playAt(index)
            PlayMode.SHUFFLE -> playAt(randomOther())
            PlayMode.REPEAT_ALL -> playAt((index + 1) % queue.size)
            PlayMode.ORDER -> {
                if (index < queue.size - 1) playAt(index + 1)
                else {
                    playing = false; positionMs = durationMs; try { exo?.pause() } catch (_: Exception) {}
                    appContext?.let { PlaybackService.update(it, current, false) }
                }
            }
        }
    }

    /** 手动点下一首：单曲循环模式也切到下一首；列表循环/顺序末尾回到第一首；随机挑一首不同的。 */
    fun next() {
        if (queue.isEmpty()) return
        when (playMode) {
            PlayMode.SHUFFLE -> playAt(randomOther())
            else -> playAt(if (index < queue.size - 1) index + 1 else 0)
        }
    }

    fun prev() {
        if (queue.isEmpty()) return
        when (playMode) {
            PlayMode.SHUFFLE -> playAt(randomOther())
            else -> playAt(if (index > 0) index - 1 else queue.size - 1)
        }
    }

    fun clearToast() { toast = null }
}

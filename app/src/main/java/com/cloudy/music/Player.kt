package com.cloudy.music

// [Cloudy Fingerprint] CLOUDY-FP-2026-a4cbe20cb83dfe18-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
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
    private var mediaSession: android.media.session.MediaSession? = null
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

    /**
     * 当前队列若是「私人FM / 心动模式」这种无限电台，这里是它的接口 mode（DEFAULT / FAMILIAR / aidj）；
     * 普通歌单 / 榜单队列为 null。FM 队列快播完时会自动再拉一批追加到队列尾，实现一直播。
     */
    var fmApi by mutableStateOf<String?>(null)
        private set
    /** 每次换队列自增：防止旧的 FM 拉取结果串到新队列里。 */
    private var fmToken = 0
    private var fmLoading = false
    private var fmFetchingNext = false
    private var fmFailStreak = 0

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
            // 车机 / 蓝牙 / 锁屏的媒体键走系统 MediaSession（Android 9 车机必需），
            // 首页/播放页在前台时 Activity.dispatchKeyEvent 也会兜一层。
            runCatching { setupMediaSession(appContext!!) }
        }
    }

    /**
     * 建立系统 MediaSession：上报播放状态与元数据，并接收上一首/下一首/播放暂停/停止/拖动。
     * 平台 API（API 21+）即可，兼容版（minSdk 23）与主版本共用。
     */
    private fun setupMediaSession(ctx: Context) {
        if (mediaSession != null) return
        val buttonIntent = Intent(Intent.ACTION_MEDIA_BUTTON).setClass(ctx, MediaKeyReceiver::class.java)
        val buttonPi = PendingIntent.getBroadcast(
            ctx, 0, buttonIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val s = android.media.session.MediaSession(ctx, "Cloudy")
        s.setMediaButtonReceiver(buttonPi)
        @Suppress("DEPRECATION")
        s.setFlags(
            android.media.session.MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                android.media.session.MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS,
        )
        s.setCallback(object : android.media.session.MediaSession.Callback() {
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                @Suppress("DEPRECATION")
                val ev = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (ev != null) return handleMediaKey(ev.keyCode, ev.action)
                return super.onMediaButtonEvent(mediaButtonIntent)
            }
            override fun onPlay() { play() }
            override fun onPause() { pause() }
            override fun onStop() { pause() }
            override fun onSkipToNext() { next() }
            override fun onSkipToPrevious() { prev() }
            override fun onSeekTo(pos: Long) { seekTo(pos) }
        }, Handler(Looper.getMainLooper()))
        runCatching {
            s.setSessionActivity(
                PendingIntent.getActivity(
                    ctx, 1,
                    Intent(ctx, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
        }
        s.isActive = true
        mediaSession = s
        syncMediaSession()
    }

    /** 把当前播放状态/歌曲信息同步给 MediaSession（车机方向盘、蓝牙、通知栏读取）。 */
    fun syncMediaSession() {
        val s = mediaSession ?: return
        runCatching {
            current?.let { t ->
                s.setMetadata(
                    android.media.MediaMetadata.Builder()
                        .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, t.name)
                        .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, t.artists)
                        .putString(android.media.MediaMetadata.METADATA_KEY_ALBUM, t.album)
                        .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, durationMs)
                        .build()
                )
            }
            val state = when {
                current == null -> android.media.session.PlaybackState.STATE_NONE
                playing -> android.media.session.PlaybackState.STATE_PLAYING
                else -> android.media.session.PlaybackState.STATE_PAUSED
            }
            val actions = android.media.session.PlaybackState.ACTION_PLAY or
                android.media.session.PlaybackState.ACTION_PAUSE or
                android.media.session.PlaybackState.ACTION_PLAY_PAUSE or
                android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT or
                android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                android.media.session.PlaybackState.ACTION_SEEK_TO or
                android.media.session.PlaybackState.ACTION_STOP
            s.setPlaybackState(
                android.media.session.PlaybackState.Builder()
                    .setActions(actions)
                    .setState(state, positionNow().coerceAtLeast(0L), if (playing) 1f else 0f, SystemClock.elapsedRealtime())
                    .build()
            )
        }
    }

    /** 播放/暂停（媒体键调用）。 */
    fun play() {
        if (current != null && !playing) toggle()
    }

    /** 暂停（媒体键调用）。 */
    fun pause() {
        if (playing) toggle()
    }

    /**
     * 车机 / 方向盘 / 蓝牙媒体键统一入口。返回 true 表示已消费。
     * 只在 ACTION_DOWN 执行一次，ACTION_UP 仅消费事件，避免一次按键切两首。
     */
    fun handleMediaKey(keyCode: Int, action: Int): Boolean {
        val handled = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND -> true
            else -> false
        }
        if (!handled) return false
        if (action == KeyEvent.ACTION_DOWN) {
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> next()
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> prev()
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> toggle()
                KeyEvent.KEYCODE_MEDIA_PLAY -> play()
                KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> pause()
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> seekTo(positionNow() + 10_000L)
                KeyEvent.KEYCODE_MEDIA_REWIND -> seekTo(positionNow() - 10_000L)
            }
        }
        return true
    }

    /** 主力版专属：点新歌时的液态玻璃果冻动画队列（兼容版不产生 cue）。 */
    var jellyCue by mutableStateOf<JellyCue?>(null)
        private set
    private var jellySeq = 0L

    /** 仅主力版（applicationId = com.cloudy.music）启用；兼容版保持原样。 */
    private val jellyEnabled: Boolean get() = BuildConfig.APPLICATION_ID == "com.cloudy.music"

    /**
     * 开始播放一个队列。
     * @param fmMode 非空表示这是「私人FM / 心动模式」电台队列（值为接口 mode），播到队尾会自动续拉下一批。
     */
    fun setQueue(list: List<Track>, start: Int, fmMode: String? = null) {
        if (list.isEmpty() || start !in list.indices) return
        val target = list[start]
        // 车载模式下直接切歌，不播果冻入仓动画
        if (jellyEnabled && !UI.carMode && target.id != current?.id) {
            // 先只弹果冻方块并飞入迷你播放器；动画结束由 commitPendingJelly 真正切换新歌
            jellyCue = JellyCue(list, start, target, ++jellySeq, fmMode)
            return
        }
        jellyCue = null
        applyQueue(list, start, fmMode)
    }

    /** 真正换队列（切换 FM 状态、作废旧 FM 拉取请求）。 */
    private fun applyQueue(list: List<Track>, start: Int, fmMode: String?) {
        fmToken++
        fmApi = fmMode
        fmLoading = false
        fmFetchingNext = false
        fmFailStreak = 0
        queue = list
        playAt(start)
    }

    /** 果冻方块落进迷你播放器后调用：此时才真正切换队列与当前歌曲。 */
    fun commitPendingJelly(seq: Long) {
        val cue = jellyCue ?: return
        if (cue.seq != seq) return
        jellyCue = null
        applyQueue(cue.queue, cue.index, cue.fmMode)
    }

    /**
     * 私人FM：队列快见底（当前歌之后不足 2 首）时后台再拉一批追加到队尾。
     * 接口每次返回 1–3 首（匿名 1 首、登录 3 首），这里循环补到至少还有 2 首待播；过滤本次队列里已有的歌。
     */
    private fun maybePrefetchFm() {
        val api = fmApi ?: return
        if (fmLoading) return
        if (queue.size - 1 - index >= 2) return
        fmLoading = true
        val token = fmToken
        scope.launch {
            val existing = queue.mapTo(HashSet()) { it.id }
            var attempts = 0
            try {
                while (attempts < 4 && fmToken == token && queue.size - 1 - index < 2) {
                    attempts++
                    val more = withContext(Dispatchers.IO) {
                        runCatching { NetEase.fmSongs(api) }.getOrDefault(emptyList())
                    }
                    if (fmToken != token) return@launch
                    if (more.isEmpty()) break
                    val fresh = more.filter { existing.add(it.id) }
                    if (fresh.isNotEmpty()) queue = queue + fresh
                }
            } finally {
                if (fmToken == token) fmLoading = false
            }
        }
    }

    /**
     * 私人FM：播放到队尾（或手动下一首到队尾）时，队列里已无下一首 → 现拉一批、追加并播新批第一首。
     */
    private fun fmFetchAndPlayNext() {
        val api = fmApi ?: return
        if (fmFetchingNext) return
        fmFetchingNext = true
        val token = fmToken
        val gen = playGeneration
        scope.launch {
            val existing = queue.mapTo(HashSet()) { it.id }
            var fresh: List<Track> = emptyList()
            var tries = 0
            while (tries < 4 && fresh.isEmpty() && fmToken == token) {
                tries++
                val more = withContext(Dispatchers.IO) {
                    runCatching { NetEase.fmSongs(api) }.getOrDefault(emptyList())
                }
                if (fmToken != token) { fmFetchingNext = false; return@launch }
                fresh = more.filter { existing.add(it.id) }
            }
            fmFetchingNext = false
            if (fmToken != token || fmApi == null) return@launch
            if (fresh.isNotEmpty()) {
                val nextIndex = queue.size
                queue = queue + fresh
                // 拉取期间用户若已手动切到别的歌，就只补充队列，不抢播放
                if (playGeneration == gen) playAt(nextIndex)
            } else if (playGeneration == gen) {
                playing = false
                appContext?.let { PlaybackService.update(it, current, false) }
                toast = "私人FM 暂时没有更多歌曲了，稍后再试"
            }
        }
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
        // 封面预取：当前歌 + 下一首的封面提前读进内存/磁盘缓存，切歌时详情页封面直接命中、不再等网络
        scope.launch {
            runCatching { com.cloudy.music.ui.CoverCache.preload(t.cover) }
            runCatching { queue.getOrNull(i + 1)?.cover?.let { com.cloudy.music.ui.CoverCache.preload(it) } }
        }
        // 私人FM / 心动模式：快播到队尾时提前补货，保证一直能播下去
        if (fmApi != null) maybePrefetchFm()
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
                    // 私人FM：遇到拿不到地址的歌自动跳过（连续失败 3 次就停下提示，避免死循环）
                    if (fmApi != null && fmFailStreak < 3) {
                        fmFailStreak++
                        scope.launch {
                            delay(700)
                            if (gen == playGeneration && fmApi != null) next()
                        }
                    }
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
        if (anon != null) {
            android.util.Log.d(TAG, "stream url: anonymous ok")
            return@withContext anon
        }
        // 匿名 web 接口被风控（如 code -462）时，退回 EAPI 协议再试：先标准档，再较高档
        for (lv in listOf("standard", "higher")) {
            val viaEapi = runCatching { NetEase.songUrlEapi(t.id, lv) }.getOrNull()
            if (viaEapi != null && NetEase.audioReachable(viaEapi)) {
                android.util.Log.d(TAG, "stream url: anonymous eapi level=$lv ok")
                return@withContext viaEapi
            }
        }
        android.util.Log.d(TAG, "stream url: anonymous null")
        null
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
                            fmFailStreak = 0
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
                appContext?.let { PlaybackService.update(it, current, playing) }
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
        syncMediaSession()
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
        if (fmApi != null) {
            // 私人FM / 心动模式：像电台一样一首接一首，不按歌单模式停；到队尾自动续拉下一批
            if (index < queue.size - 1) playAt(index + 1) else fmFetchAndPlayNext()
            return
        }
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
        jellyCue = null
        if (fmApi != null) {
            // 私人FM / 心动模式：下一首；已是队尾则先拉新一批再播
            if (index < queue.size - 1) playAt(index + 1) else fmFetchAndPlayNext()
            return
        }
        when (playMode) {
            PlayMode.SHUFFLE -> playAt(randomOther())
            else -> playAt(if (index < queue.size - 1) index + 1 else 0)
        }
    }

    fun prev() {
        if (queue.isEmpty()) return
        jellyCue = null
        if (fmApi != null) {
            // 私人FM：回到上一首；已在第一首则重播当前这首（不循环回队尾）
            playAt(if (index > 0) index - 1 else index)
            return
        }
        when (playMode) {
            PlayMode.SHUFFLE -> playAt(randomOther())
            else -> playAt(if (index > 0) index - 1 else queue.size - 1)
        }
    }

    fun clearToast() { toast = null }
}

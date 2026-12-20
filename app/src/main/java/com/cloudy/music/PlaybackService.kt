package com.cloudy.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * 播放前台服务：常驻通知（上一首 / 播放暂停 / 下一首）+ 前台服务保活。
 * 国产 ROM（ColorOS / OriginOS / MagicOS 等）在后台会冻结没有前台服务的进程，
 * 有了它回到桌面、锁屏后音乐才不会被系统停掉。
 */
class PlaybackService : Service() {
    companion object {
        const val CHANNEL_ID = "cloudy_playback"
        const val NOTIF_ID = 1001
        const val ACTION_UPDATE = "com.cloudy.music.action.PLAYBACK_UPDATE"
        const val ACTION_TOGGLE = "com.cloudy.music.action.PLAYBACK_TOGGLE"
        const val ACTION_PREV = "com.cloudy.music.action.PLAYBACK_PREV"
        const val ACTION_NEXT = "com.cloudy.music.action.PLAYBACK_NEXT"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ARTIST = "artist"
        const val EXTRA_PLAYING = "playing"

        @Volatile private var running = false

        fun update(ctx: Context, track: Track?, playing: Boolean) {
            if (track == null) {
                if (running) ctx.stopService(Intent(ctx, PlaybackService::class.java))
                running = false
                // 同步给 MediaSession：车机/蓝牙媒体控制读到停止状态
                Player.syncMediaSession()
                return
            }
            // 每次曲目/播放状态变化都刷新 MediaSession（元数据 + 播放状态 + 可用动作）
            Player.syncMediaSession()
            val i = Intent(ctx, PlaybackService::class.java).setAction(ACTION_UPDATE)
                .putExtra(EXTRA_TITLE, track.name)
                .putExtra(EXTRA_ARTIST, track.artists)
                .putExtra(EXTRA_PLAYING, playing)
            if (!running) {
                running = true
                ContextCompat.startForegroundService(ctx, i)
            } else {
                runCatching { ctx.startService(i) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> Player.toggle()
            ACTION_PREV -> Player.prev()
            ACTION_NEXT -> Player.next()
        }
        val track = Player.current
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: track?.name ?: "Cloudy"
        val artist = intent?.getStringExtra(EXTRA_ARTIST) ?: track?.artists ?: ""
        val playing = intent?.getBooleanExtra(EXTRA_PLAYING, Player.playing) ?: Player.playing
        startForeground(NOTIF_ID, buildNotification(title, artist, playing))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID, "播放控制", NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "显示当前播放并控制上一首 / 暂停 / 下一首"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    private fun action(action: String, requestCode: Int): PendingIntent {
        val i = Intent(this, PlaybackService::class.java).setAction(action)
        return PendingIntent.getService(
            this, requestCode, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildNotification(title: String, artist: String, playing: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(android.R.drawable.ic_media_previous, "上一首", action(ACTION_PREV, 1))
            .addAction(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "暂停" else "播放",
                action(ACTION_TOGGLE, 2),
            )
            .addAction(android.R.drawable.ic_media_next, "下一首", action(ACTION_NEXT, 3))
            .build()
    }
}

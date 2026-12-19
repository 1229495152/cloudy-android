package com.cloudy.music

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextPaint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 桌面歌词（Cloudy 的 ui_float.go deskView）。
 * 用 SYSTEM_ALERT_WINDOW 悬浮窗：整行歌词，唱到的字逐个点亮，下一句淡字在下面；
 * 可以按住拖动，拖到边上松手即吸附；点一下「×」关掉。
 */
object DeskLyric {
    var enabled by mutableStateOf(false)

    fun canDraw(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(ctx) else true

    fun requestPermission(ctx: Context) {
        val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(i)
        } catch (_: Exception) {
            // 个别 ROM 没有悬浮窗设置页，退回应用详情页让用户手动开权限
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun start(ctx: Context) {
        Data.current = ctx.applicationContext
        if (!canDraw(ctx)) return
        val app = ctx.applicationContext
        runCatching {
            androidx.core.content.ContextCompat.startForegroundService(
                app, Intent(app, DeskLyricService::class.java),
            )
        }
        enabled = true
        UI.desktopLyric = true
    }

    fun stop(ctx: Context) {
        ctx.applicationContext.stopService(Intent(ctx, DeskLyricService::class.java))
        enabled = false
        UI.desktopLyric = false
    }
}

internal object Data {
    var current: Context? = null
}

class DeskLyricService : Service() {
    private var wm: WindowManager? = null
    private var view: DeskLyricView? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            view?.invalidate()
            handler.postDelayed(this, 60)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val v = DeskLyricView(this)
        view = v
        val lp = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            format = android.graphics.PixelFormat.TRANSLUCENT
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.TOP or Gravity.START
            y = (resources.displayMetrics.heightPixels * 0.72f).toInt()
        }
        params = lp
        wm?.addView(v, lp)
        startForegroundCompat()
        handler.post(tick)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(android.app.NotificationManager::class.java)
        val ch = android.app.NotificationChannel(
            CHANNEL_ID, "桌面歌词", android.app.NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "桌面悬浮歌词运行中"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun startForegroundCompat() {
        val open = android.app.PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("桌面歌词")
            .setContentText("悬浮歌词正在显示，点按返回 Cloudy")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID, notif,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        view?.let { runCatching { wm?.removeView(it) } }
        view = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "cloudy_desk_lyric"
        const val NOTIF_ID = 1002
    }

    inner class DeskLyricView(ctx: Context) : View(ctx) {
        private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val sub = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val pad = (16 * resources.displayMetrics.density).toInt()
        private val closeSize = (22 * resources.displayMetrics.density).toInt()
        private val closeHit = (36 * resources.displayMetrics.density).toInt()
        private val closeRect = android.graphics.RectF()
        var dragX0 = 0f; var dragY0 = 0f; var downRawX = 0f; var downRawY = 0f; var moved = false

        override fun onDraw(canvas: android.graphics.Canvas) {
            val d = resources.displayMetrics.density
            // 背景：深色胶囊
            val bg = android.graphics.Paint().apply { color = AColor.argb(200, 16, 16, 20) }
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 18 * d, 18 * d, bg)

            val lyric = Player.lyric
            val lines = lyric?.lines ?: emptyList()
            val idx = if (lines.isEmpty()) -1 else lyric!!.indexAt(Player.positionMs)
            if (idx < 0) {
                paint.textSize = 20 * d
                paint.color = AColor.WHITE
                canvas.drawText("♪ 在放歌的时候这里会显示歌词", pad.toFloat(), (pad + paint.textSize).toInt().toFloat(), paint)
            } else {
                val cur = lines[idx].text
                val next = lines.getOrNull(idx + 1)?.text ?: ""
                paint.textSize = 22 * d
                val y = pad + paint.textSize
                val full = paint.measureText(cur)
                val x = ((width - full) / 2f).coerceAtLeast(pad.toFloat())
                // 已唱的部分亮白，后面淡白
                paint.color = AColor.WHITE
                canvas.drawText(cur, x, y, paint)
                val nextTime = lines.getOrNull(idx + 1)?.timeMs ?: (lines[idx].timeMs + 4000)
                val frac = ((Player.positionMs - lines[idx].timeMs).toFloat() / (nextTime - lines[idx].timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                val cut = (full * frac).toInt()
                if (cut < full) {
                    // 用 clip 把没唱到的部分压暗
                    canvas.save()
                    canvas.clipRect(x + cut, 0f, width.toFloat(), height.toFloat())
                    paint.color = AColor.argb(110, 255, 255, 255)
                    canvas.drawText(cur, x, y, paint)
                    canvas.restore()
                }
                sub.textSize = 15 * d
                sub.color = AColor.argb(130, 255, 255, 255)
                if (next.isNotBlank()) {
                    val nx = ((width - sub.measureText(next)) / 2f).coerceAtLeast(pad.toFloat())
                    canvas.drawText(next, nx, y + sub.textSize + 8 * d, sub)
                }
            }

            // 右上角 ×
            closeRect.set(width - closeHit.toFloat(), 0f, width.toFloat(), closeHit.toFloat())
            paint.textSize = closeSize.toFloat()
            paint.color = AColor.argb(180, 255, 255, 255)
            canvas.drawText("×", closeRect.left + closeHit * 0.28f, closeHit * 0.72f, paint)
        }

        override fun onMeasure(w: Int, h: Int) {
            val d = resources.displayMetrics.density
            val lp = params
            val wSpec = MeasureSpec.makeMeasureSpec(if (lp != null && lp.width > 0) lp.width else resources.displayMetrics.widthPixels, MeasureSpec.EXACTLY)
            setMeasuredDimension(MeasureSpec.getSize(wSpec), (96 * d).toInt())
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX; downRawY = e.rawY; moved = false
                    dragX0 = e.rawX; dragY0 = e.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - dragX0; val dy = e.rawY - dragY0
                    if (Math.abs(dx) + Math.abs(dy) > 12) moved = true
                    val lp = params ?: return true
                    lp.y = (lp.y + dy).toInt()
                    wm?.updateViewLayout(this, lp)
                    dragX0 = e.rawX; dragY0 = e.rawY
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val lp = params ?: return true
                    if (!moved) {
                        if (closeRect.contains(e.x, e.y)) {
                            DeskLyric.stop(this@DeskLyricService); return true
                        }
                        // 点歌词区：打开播放页
                        // 不强制
                    }
                    // 吸附到最近的上下边
                    val screenH = resources.displayMetrics.heightPixels
                    lp.y = if (lp.y < screenH / 2) (24 * resources.displayMetrics.density).toInt() else screenH - (140 * resources.displayMetrics.density).toInt()
                    wm?.updateViewLayout(this, lp)
                    return true
                }
            }
            return super.onTouchEvent(e)
        }
    }
}

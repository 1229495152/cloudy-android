package com.cloudy.music

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent

/**
 * 媒体键广播兜底：部分 Android 9 车机 / 蓝牙外设不按 MediaSession 路由，
 * 而是直接发 ACTION_MEDIA_BUTTON 广播。这里解析按键并交给 Player 的同一套处理逻辑。
 */
class MediaKeyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MEDIA_BUTTON) return
        val event: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
        if (event == null) return
        Player.init(context.applicationContext)
        Player.handleMediaKey(event.keyCode, event.action)
    }
}

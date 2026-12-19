package com.cloudy.music.ui

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** 申请屏幕最高刷新率（国产 ROM 常默认把应用锁在 60Hz）。 */
object HighRefresh {
    data class Info(val current: Float, val max: Float, val modeId: Int)

    private fun display(activity: Activity) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
        else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay

    fun info(activity: Activity): Info {
        val d = display(activity) ?: return Info(60f, 60f, 0)
        val modes = d.supportedModes ?: emptyArray()
        val cur = d.mode
        // 只在当前分辨率下挑最高刷新率，避免切到别的分辨率导致 UI 重排
        val sameRes = modes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
        val pool = if (sameRes.isNotEmpty()) sameRes else modes.toList()
        val best = pool.maxByOrNull { it.refreshRate }
        return Info(cur.refreshRate, best?.refreshRate ?: cur.refreshRate, best?.modeId ?: 0)
    }

    fun apply(activity: Activity, enabled: Boolean): Info {
        val window = activity.window
        val info = info(activity)
        val lp = window.attributes
        if (enabled && info.modeId != 0) {
            lp.preferredDisplayModeId = info.modeId
            lp.preferredRefreshRate = info.max
        } else {
            lp.preferredDisplayModeId = 0
            lp.preferredRefreshRate = 0f
        }
        window.attributes = lp
        // API 30+ 的 View 帧率申请（隐藏 API，反射调用），部分 MIUI/HyperOS 版本只认这个
        try {
            val m = View::class.java.getMethod(
                "setFrameRate", Float::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            )
            m.invoke(window.decorView, if (enabled) info.max else 0f, 1)
        } catch (_: Throwable) { }
        return info
    }
}

/** 全面屏沉浸：同时用 WindowInsetsController + 旧版 systemUiVisibility，兼容 MIUI/HyperOS 的手势小白条。 */
object Immersive {
    @Volatile var hidden: Boolean = false
    private var pending: Runnable? = null

    fun apply(activity: Activity, hide: Boolean) {
        hidden = hide
        val window = activity.window
        val view = window.decorView
        applyNow(window, view, hide)
        pending?.let { view.removeCallbacks(it) }
        pending = null
        if (hide) {
            // 部分国产 ROM 在页面切换/下拉通知后会把系统栏弹回来，延迟再隐藏两次兜底
            val r = Runnable { if (hidden) applyNow(window, view, true) }
            pending = r
            view.postDelayed(r, 500)
            view.postDelayed(r, 1500)
        }
    }

    private fun applyNow(window: Window, view: View, hide: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val ctrl = WindowCompat.getInsetsController(window, view)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        val lp = window.attributes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // ALWAYS 才能把内容画进挖孔/圆角区域，MIUI 横屏隐藏小白条时更可靠
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        window.attributes = lp
        if (hide) {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            ctrl.hide(WindowInsetsCompat.Type.navigationBars())
            ctrl.hide(WindowInsetsCompat.Type.statusBars())
            @Suppress("DEPRECATION")
            view.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            @Suppress("DEPRECATION")
            view.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }
}

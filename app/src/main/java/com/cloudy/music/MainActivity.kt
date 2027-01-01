package com.cloudy.music

// [Cloudy Fingerprint] CLOUDY-FP-2026-b3a844a4c5fdecba-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.cloudy.music.ui.CarPlaylistPickerScreen
import com.cloudy.music.ui.CloudyApp
import com.cloudy.music.ui.CoverCache
import com.cloudy.music.ui.CommentsScreen
import com.cloudy.music.ui.DonateScreen
import com.cloudy.music.ui.HighRefresh
import com.cloudy.music.ui.Immersive
import com.cloudy.music.ui.JellyHost
import com.cloudy.music.ui.LoginDialog
import com.cloudy.music.ui.MiniPlayerBar
import com.cloudy.music.ui.NowPlayingScreen
import com.cloudy.music.ui.PlaylistScreen
import com.cloudy.music.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        // 封面缓存（内存 + 磁盘 cacheDir/covers）需要应用 Context 定位磁盘目录
        CoverCache.init(applicationContext)
        Player.init(applicationContext)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        // 设置持久化：退出 / 重启后恢复上次的外观、动效、音质、背景、界面缩放等所有选项
        // 墨水屏版默认：浅色、静态界面/背景、关高刷/沉浸；用户在设置里改过则按保存值恢复
        UI.dark = Prefs.getBool("dark_mode", !EInk.enabled)
        UI.showHotComments = Prefs.getBool("show_comments", true)
        UI.carPlaylistIds = Prefs.getString("car_playlist_ids")
            .split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
        UI.carFmShow = Prefs.getBool("car_fm_show", true)
        UI.highRefresh = Prefs.getBool("high_refresh", !EInk.enabled)
        UI.immersive = Prefs.getBool("immersive", !EInk.enabled)
        UI.landscapeAutoCar = Prefs.getBool("landscape_auto_car", false)
        UI.liquidGlass = Prefs.getBool("liquid_glass_advanced", true)
        UI.motion = runCatching {
            MotionLevel.valueOf(Prefs.getString("motion", if (EInk.enabled) MotionLevel.OFF.name else MotionLevel.FULL.name))
        }.getOrDefault(if (EInk.enabled) MotionLevel.OFF else MotionLevel.FULL)
        UI.backdrop = runCatching {
            BackdropStyle.valueOf(Prefs.getString("backdrop", if (EInk.enabled) BackdropStyle.STATIC.name else BackdropStyle.SILK.name))
        }.getOrDefault(if (EInk.enabled) BackdropStyle.STATIC else BackdropStyle.SILK)
        UI.quality = runCatching { QualityLevel.valueOf(Prefs.getString("quality", QualityLevel.EXHIGH.name)) }.getOrDefault(QualityLevel.EXHIGH)
        UI.einkCoverAlgo = Prefs.getInt("eink_cover_algo", 2).coerceIn(0, 2)
        UI.uiScale = Prefs.getFloat("ui_scale", 1f).coerceIn(0.7f, 2f)
        UI.uiScaleHome = Prefs.getFloat("ui_scale_home", 1f).coerceIn(0.7f, 2f)
        UI.uiScaleFm = Prefs.getFloat("ui_scale_fm", 1f).coerceIn(0.7f, 2f)
        UI.uiScaleMine = Prefs.getFloat("ui_scale_mine", 1f).coerceIn(0.7f, 2f)
        UI.uiScalePlayer = Prefs.getFloat("ui_scale_player", 1f).coerceIn(0.7f, 2f)
        UI.uiScaleSettings = Prefs.getFloat("ui_scale_settings", 1f).coerceIn(0.7f, 2f)
        UI.desktopLyric = Prefs.getBool("desktop_lyric", false)
        if (UI.desktopLyric) {
            runCatching { if (DeskLyric.canDraw(this)) DeskLyric.start(this) else UI.desktopLyric = false }
        }
        enableEdgeToEdge()
        setContent { Root() }
        HighRefresh.apply(this, UI.highRefresh)
    }

    /**
     * 车机 / 方向盘 / 蓝牙媒体键：有些车机 Android 9 把上一首 / 下一首 / 播放暂停
     * 直接作为按键事件发给前台 Activity，[android.app.Activity.dispatchKeyEvent] 能兜住。
     * 系统级媒体键（锁屏、通知栏、蓝牙 AVRCP）另由 Player 的 MediaSession 处理。
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (Player.handleMediaKey(event.keyCode, event.action)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        HighRefresh.apply(this, UI.highRefresh)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            HighRefresh.apply(this, UI.highRefresh)
            if (Immersive.hidden) Immersive.apply(this, true)
        }
    }
}

@Composable
private fun Root() {
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Account.boot() } }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        // 低密度 / 超宽车机的自动界面放大：
        //  · 超宽低密度车机（如 1920×720、density=1.0 → 720dp 高）：统一到约 400dp 高的设计空间；
        //  · 常规 16:9 低密度车机（如 Android 7.1.2 1280×720、density=1.0 → 720dp 高）：按 ~420dp 高放大；
        // 手机（横屏约 360dp 高）不触发；再乘用户设置的「整体缩放」。
        val aspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 1f
        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        val autoUiScale = when {
            landscape && aspect >= 2.4f && maxHeight >= 420.dp -> (maxHeight.value / 400f).coerceAtMost(2.4f)
            landscape && maxHeight >= 420.dp && baseDensity.density <= 1.5f -> (maxHeight.value / 420f).coerceIn(1f, 2.0f)
            else -> 1f
        }
        val uiScale = autoUiScale * UI.uiScale.coerceIn(0.7f, 2f)
        val rootBg = if (com.cloudy.music.EInk.enabled) {
            if (UI.dark) com.cloudy.music.EInkDarkPalette.bg else com.cloudy.music.EInkPalette.bg
        } else if (UI.dark) com.cloudy.music.DarkPalette.bg else com.cloudy.music.LightPalette.bg

        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(baseDensity.density * uiScale, baseDensity.fontScale),
            com.cloudy.music.ui.LocalWideLayout provides landscape,
        ) {
            var npClosing by remember { mutableStateOf(false) }
            LaunchedEffect(UI.nowPlayingOpen, npClosing, landscape) {
                if (!UI.nowPlayingOpen || npClosing || landscape) {
                    UI.npSettled = false
                    return@LaunchedEffect
                }
                // 展开动画 520ms，结束后底层首页 / 迷你条完全被盖住，可以跳过绘制
                delay(650)
                UI.npSettled = true
            }
            LaunchedEffect(UI.nowPlayingOpen, landscape) {
                // 横屏收起同样走页面内动画（npClosing 由 NowPlayingLandscapeReveal 动画结束后 onClosed 清理）
                if (!UI.nowPlayingOpen) npClosing = false
            }
            // 进入车载模式时收起所有二级页 / 弹层，避免车载画面被覆盖
            LaunchedEffect(UI.carMode) {
                if (UI.carMode) {
                    npClosing = false
                    UI.nowPlayingOpen = false
                    UI.npSettled = false
                    UI.settingsOpen = false
                    UI.commentsOpen = false
                    UI.donateOpen = false
                    UI.loginDialogOpen = false
                    UI.carPlaylistPickerOpen = false
                    UI.playlistOpen = null
                    UI.searchOpen = false
                    UI.albumOpen = null
                    UI.artistAlbumOpen = null
                    UI.artistOpen = null
                    UI.flight = null
                }
            }
            // 横竖屏切换：短暂停掉动态背景刷新，把 GPU 留给过渡
            LaunchedEffect(landscape) {
                UI.orientationAnimating = true
                delay(480)
                UI.orientationAnimating = false
            }

            // 返回键：车载模式优先退出；其余页面在横屏/竖屏下都能正常返回
            val canBack = UI.songMenuTrack != null || UI.artistAlbumOpen != null || UI.artistOpen != null || UI.albumOpen != null || UI.carMode ||
                UI.settingsOpen || UI.carPlaylistPickerOpen || UI.commentsOpen || UI.nowPlayingOpen ||
                UI.playlistOpen != null || UI.loginDialogOpen || UI.donateOpen || UI.searchOpen || UI.tab != RootTab.HOME
            BackHandler(enabled = canBack) {
                when {
                    UI.songMenuTrack != null -> { UI.songMenuTrack = null; UI.songMenuContext = null }
                    UI.artistAlbumOpen != null -> UI.artistAlbumOpen = null
                    UI.artistOpen != null -> { UI.artistOpen = null; UI.artistAlbumOpen = null }
                    UI.albumOpen != null -> closeAlbumWithFlight()
                    UI.carMode -> {
                        UI.carAutoEntered = false
                        UI.carMode = false
                    }
                    UI.settingsOpen -> UI.settingsOpen = false
                    UI.carPlaylistPickerOpen -> UI.carPlaylistPickerOpen = false
                    UI.commentsOpen -> UI.commentsOpen = false
                    UI.nowPlayingOpen -> if (!npClosing) npClosing = true
                    UI.playlistOpen != null -> UI.playlistOpen = null
                    UI.loginDialogOpen -> UI.loginDialogOpen = false
                    UI.donateOpen -> UI.donateOpen = false
                    UI.searchOpen -> UI.searchOpen = false
                    UI.tab != RootTab.HOME -> UI.tab = RootTab.HOME
                }
            }
            // 横竖屏切换过渡：新方向的布局以轻微缩放 + 从方向倾斜回正 + 淡入出现（动效关时直接切换）
            val orientAnim = remember { Animatable(1f) }
            var prevLandscape by remember { mutableStateOf(landscape) }
            LaunchedEffect(landscape) {
                if (prevLandscape != landscape) {
                    prevLandscape = landscape
                    if (UI.motion == MotionLevel.OFF) {
                        orientAnim.snapTo(1f)
                    } else {
                        orientAnim.snapTo(0f)
                        orientAnim.animateTo(1f, tween(460, easing = MotionTokens.ease))
                    }
                }
            }
            CompositionLocalProvider(
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = CloudySans),
            ) {
            Box(
                Modifier.fillMaxSize().background(rootBg).navigationBarsPadding().graphicsLayer {
                    val f = orientAnim.value
                    val e = 1f - f
                    val rot = if (landscape) 4.5f else -4.5f
                    val sc = 0.90f + 0.10f * f
                    scaleX = sc
                    scaleY = sc
                    rotationZ = rot * e
                    alpha = 0.25f + 0.75f * f
                }
            ) {
            CloudyApp()

            val overlay = !UI.carMode

            // 歌单 / 我喜欢的音乐 曲目页：放在正在播放页之下，这样在歌单页点底部迷你播放器
            // 可以直接在其上方展开正在播放页；关闭播放页后仍回到歌单页。
            val pref = UI.playlistOpen
            // 歌单详情页的进入 / 退出动画：整页从顶部往下拉出（slideInVertically 从 -it 到 0）+ 淡入；退出反向向上收回
            val lastPlaylistRef = remember { mutableStateOf<PlaylistRef?>(null) }
            if (pref != null) lastPlaylistRef.value = pref
            AnimatedVisibility(
                visible = pref != null && overlay,
                enter = if (UI.motion == MotionLevel.OFF) EnterTransition.None
                else slideInVertically(tween(420, easing = MotionTokens.ease)) { -it } + fadeIn(tween(260, easing = MotionTokens.ease)),
                exit = if (UI.motion == MotionLevel.OFF) ExitTransition.None
                else slideOutVertically(tween(MotionTokens.LEAVE, easing = MotionTokens.ease)) { -it } + fadeOut(tween(MotionTokens.LEAVE)),
            ) {
                lastPlaylistRef.value?.let { pRef ->
                    com.cloudy.music.ui.ScaledArea(UI.uiScaleMine) {
                        PlaylistScreen(pRef, onClose = { UI.playlistOpen = null })
                    }
                }
            }

            // 专辑详情页 / 歌手主页：在普通页面与歌单页之上、共享迷你播放器之下。
            // 播放页点封面 / 歌手时先收起播放页再打开这里；迷你播放器保持可见、可继续点开播放页。
            // 专辑详情页：进入 / 退出都有丝滑过渡（竖屏从下方滑入 + 淡入 + 轻微放大；横屏从右侧滑入），退出反向收回。
            val albumRef = UI.albumOpen
            val lastAlbumRef = remember { mutableStateOf<AlbumRef?>(null) }
            if (albumRef != null) lastAlbumRef.value = albumRef
            val albumFlight = UI.flight != null
            AnimatedVisibility(
                visible = albumRef != null,
                modifier = Modifier.fillMaxSize(),
                // 共享封面飞行时：页面本体直接垫在正在播放页下方（正在播放页淡出、封面从原位置飞到专辑头部），
                // 内容等封面落位后再错峰浮现；没有飞行（如从歌手页专辑分页进入）时走滑入 + 淡入 + 轻微放大。
                enter = if (UI.motion == MotionLevel.OFF || albumFlight) EnterTransition.None
                else (if (landscape) slideInHorizontally(tween(460, easing = MotionTokens.ease)) { it / 4 }
                    else slideInVertically(tween(460, easing = MotionTokens.ease)) { it / 5 }) +
                    fadeIn(tween(300, easing = MotionTokens.ease)) +
                    scaleIn(spring(dampingRatio = 0.82f, stiffness = 320f), initialScale = 0.93f),
                exit = if (UI.motion == MotionLevel.OFF) ExitTransition.None
                else if (albumFlight) fadeOut(tween(260, easing = MotionTokens.ease))
                else (if (landscape) slideOutHorizontally(tween(340, easing = MotionTokens.ease)) { it / 5 }
                    else slideOutVertically(tween(340, easing = MotionTokens.ease)) { it / 6 }) +
                    fadeOut(tween(260, easing = MotionTokens.ease)) +
                    scaleOut(tween(340, easing = MotionTokens.ease), targetScale = 0.97f),
            ) {
                lastAlbumRef.value?.let { ref ->
                    com.cloudy.music.ui.ScaledArea(UI.uiScaleMine) {
                        com.cloudy.music.ui.AlbumScreen(
                            ref = ref,
                            onClose = { closeAlbumWithFlight() },
                            onOpenArtist = { id, name -> if (id > 0L) { UI.flight = null; UI.artistOpen = ArtistRef(id, name) } },
                        )
                    }
                }
            }
            // 歌手主页：从右侧推入（专辑页之上叠加），退出向右滑出 + 淡出，露出下面的专辑页 / 原页面。
            val artistRef = UI.artistOpen
            val lastArtistRef = remember { mutableStateOf<ArtistRef?>(null) }
            if (artistRef != null) lastArtistRef.value = artistRef
            AnimatedVisibility(
                visible = artistRef != null,
                modifier = Modifier.fillMaxSize(),
                enter = if (UI.motion == MotionLevel.OFF) EnterTransition.None
                else slideInHorizontally(tween(480, easing = MotionTokens.ease)) { it / 3 } +
                    fadeIn(tween(260, easing = MotionTokens.ease)) +
                    scaleIn(spring(dampingRatio = 0.80f, stiffness = 300f), initialScale = 0.92f),
                exit = if (UI.motion == MotionLevel.OFF) ExitTransition.None
                else slideOutHorizontally(tween(340, easing = MotionTokens.ease)) { it / 4 } +
                    fadeOut(tween(240, easing = MotionTokens.ease)) +
                    scaleOut(tween(340, easing = MotionTokens.ease), targetScale = 0.96f),
            ) {
                lastArtistRef.value?.let { ref ->
                    com.cloudy.music.ui.ScaledArea(UI.uiScaleMine) {
                        com.cloudy.music.ui.ArtistScreen(
                            ref = ref,
                            onClose = { UI.artistOpen = null; UI.artistAlbumOpen = null },
                            onOpenAlbum = { albumRef -> UI.artistAlbumOpen = albumRef },
                        )
                    }
                }
            }
            // 歌手页 → 专辑分页点开的专辑详情：叠在歌手页之上，返回时回到歌手页
            val artistAlbumRef = UI.artistAlbumOpen
            val lastArtistAlbumRef = remember { mutableStateOf<AlbumRef?>(null) }
            if (artistAlbumRef != null) lastArtistAlbumRef.value = artistAlbumRef
            AnimatedVisibility(
                visible = artistAlbumRef != null,
                modifier = Modifier.fillMaxSize(),
                enter = if (UI.motion == MotionLevel.OFF) EnterTransition.None
                else slideInHorizontally(tween(460, easing = MotionTokens.ease)) { it / 3 } +
                    fadeIn(tween(280, easing = MotionTokens.ease)) +
                    scaleIn(spring(dampingRatio = 0.82f, stiffness = 320f), initialScale = 0.93f),
                exit = if (UI.motion == MotionLevel.OFF) ExitTransition.None
                else slideOutHorizontally(tween(340, easing = MotionTokens.ease)) { it / 4 } +
                    fadeOut(tween(240, easing = MotionTokens.ease)) +
                    scaleOut(tween(340, easing = MotionTokens.ease), targetScale = 0.96f),
            ) {
                lastArtistAlbumRef.value?.let { ref ->
                    com.cloudy.music.ui.ScaledArea(UI.uiScaleMine) {
                        com.cloudy.music.ui.AlbumScreen(
                            ref = ref,
                            onClose = { UI.artistAlbumOpen = null },
                            onOpenArtist = { id, name ->
                                if (id > 0L && id != lastArtistRef.value?.id) {
                                    UI.artistAlbumOpen = null
                                    UI.artistOpen = ArtistRef(id, name)
                                }
                            },
                        )
                    }
                }
            }

            // 全局唯一的迷你播放器：普通页面与歌单详情页共用同一个实例（不是重建一个新的），
            // 打开 / 关闭歌单页时位置、宽度平滑过渡到详情页 / 普通页面的目标位置。
            val wideLayout = landscape
            val playlistShowing = overlay && (UI.playlistOpen != null || UI.albumOpen != null || UI.artistOpen != null)
            val miniBottom by animateDpAsState(
                targetValue = if (!wideLayout && !playlistShowing) 58.dp else 0.dp,
                animationSpec = if (UI.motion == MotionLevel.OFF) snap() else tween(440, easing = MotionTokens.ease),
                label = "miniBottom",
            )
            val miniStart by animateDpAsState(
                targetValue = if (wideLayout && !playlistShowing) 84.dp else 0.dp,
                animationSpec = if (UI.motion == MotionLevel.OFF) snap() else tween(440, easing = MotionTokens.ease),
                label = "miniStart",
            )
            if (overlay) {
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .padding(start = miniStart, bottom = miniBottom)
                        .fillMaxWidth()
                ) {
                    MiniPlayerBar()
                }
            }

            // 正在播放页：横竖屏都在页面内部做「从迷你条位置展开」的揭示动画，
            // 外层 AnimatedVisibility 不再叠淡入/缩放（避免动画被盖掉或叠加）。
            AnimatedVisibility(
                visible = UI.nowPlayingOpen && overlay,
                enter = androidx.compose.animation.EnterTransition.None,
                exit = if (UI.motion == MotionLevel.OFF || landscape) androidx.compose.animation.ExitTransition.None
                else fadeOut(tween(240, easing = MotionTokens.ease)) + scaleOut(tween(240, easing = MotionTokens.ease), targetScale = 0.96f),
            ) {
                com.cloudy.music.ui.ScaledArea(UI.uiScalePlayer) {
                    NowPlayingScreen(
                        closing = npClosing,
                        skipIntro = false,
                        onClose = { if (!npClosing) npClosing = true },
                        onClosed = {
                            npClosing = false
                            UI.nowPlayingOpen = false
                            UI.commentsOpen = false
                        },
                    )
                }
            }

            // 设置二级页（从「我的」右上角齿轮进入）
            AnimatedVisibility(
                visible = UI.settingsOpen && overlay,
                enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
                else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
                exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
                else fadeOut(tween(MotionTokens.LEAVE)),
            ) {
                com.cloudy.music.ui.ScaledArea(UI.uiScaleSettings) {
                    SettingsScreen(onBack = { UI.settingsOpen = false })
                }
            }

            // 全部评论二级页（最热/最新评论、点赞、登录后发评论）
            AnimatedVisibility(
                visible = UI.commentsOpen && overlay,
                enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
                else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)),
                exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
                else fadeOut(tween(MotionTokens.LEAVE)),
            ) { CommentsScreen(onClose = { UI.commentsOpen = false }) }

            // 打赏作者页：同一套进出场
            AnimatedVisibility(
                visible = UI.donateOpen && overlay,
                enter = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.EnterTransition.None
                else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)) +
                    scaleIn(tween(MotionTokens.PANE, easing = MotionTokens.ease), initialScale = 0.94f),
                exit = if (UI.motion == MotionLevel.OFF) androidx.compose.animation.ExitTransition.None
                else fadeOut(tween(MotionTokens.LEAVE)) +
                    scaleOut(tween(MotionTokens.LEAVE), targetScale = 0.96f),
            ) { DonateScreen(onClose = { UI.donateOpen = false }) }

            // 横屏歌单栏挑选（设置 → 横屏歌单栏）
            if (UI.carPlaylistPickerOpen && overlay) {
                CarPlaylistPickerScreen(onClose = { UI.carPlaylistPickerOpen = false })
            }

            // 登录对话框（扫码 / Cookie）：横屏同样可用（登录入口 我的 / 设置 / 私人FM）
            if (UI.loginDialogOpen && overlay) LoginDialog(onClose = { UI.loginDialogOpen = false })

            // 主力版专属：点新歌时液态玻璃小方块以果冻质感弹出、飞入迷你播放器后再切歌（车载模式不播）
            JellyHost()

            // 共享封面飞行层（最顶层）：NowPlaying/车载大封面 → 专辑页头部封面；关闭专辑时 → 迷你播放器封面
            UI.flight?.let { flight ->
                com.cloudy.music.ui.CoverFlightOverlay(
                    flight = flight,
                    onDone = { if (UI.flight?.token == flight.token) UI.flight = null },
                )
            }

            // 全局歌曲操作面板（红心 / 收藏到歌单 / 从歌单移除；无需播放）——最顶层
            com.cloudy.music.ui.SongActionHost()
            }
            }
        }
    }
}

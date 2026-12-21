package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.app.Activity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.DarkPalette
import com.cloudy.music.LightPalette
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MiniGeom
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.Player
import com.cloudy.music.RootTab
import com.cloudy.music.UI
import kotlinx.coroutines.isActive

/** 是否处于横屏（宽 > 高）。由 MainActivity 按屏幕实际方向提供，屏幕内布局据此切换。 */
val LocalWideLayout = androidx.compose.runtime.compositionLocalOf { false }

/** 首页右上角「车载模式」按钮的统一入口：手动进入，不再由横屏强制触发。 */
fun enterCarMode() {
    UI.carAutoEntered = false
    UI.carMode = true
    UI.nowPlayingOpen = false
}

/** 退出车载模式（关闭按钮、系统返回键共用）。 */
fun exitCarMode() {
    UI.carAutoEntered = false
    UI.carMode = false
}

@Composable
fun CloudyApp() {
    // 播放时驱动液态玻璃随音律流动（全局唯一一份帧循环，暂停/动效关时自动停下）
    LiquidGlassFlowDriver()
    val palette = if (UI.dark) DarkPalette else LightPalette
    val ctx = LocalContext.current
    val view = LocalView.current
    CompositionLocalProvider(LocalCloudyPalette provides palette) {
        ThemeRevealHost {
            BoxWithConstraints(Modifier.fillMaxSize().background(palette.bg)) {
                val wide = maxWidth > maxHeight
                // 车载模式完全由 UI.carMode 决定：首页按钮手动进入；只有设置里打开
                // 「横屏自动打开车载模式」时，横屏才自动进入（默认关闭）。
                val carActive = UI.carMode

                // 横屏 + 自动开关：进入车载；转回竖屏或开关关闭：退出自动进入的车载模式。
                // 注意 key 不含 UI.carMode —— 用户手动退出后不会立刻被自动逻辑重新拉回去。
                LaunchedEffect(wide, UI.landscapeAutoCar) {
                    if (UI.landscapeAutoCar && wide) {
                        if (!UI.carMode) {
                            UI.carAutoEntered = true
                            UI.carMode = true
                        }
                    } else if (UI.carAutoEntered) {
                        UI.carAutoEntered = false
                        UI.carMode = false
                    }
                }

                // 车载模式是横屏体验：进入时请求横屏，退出恢复跟随系统（不锁定方向）。
                LaunchedEffect(carActive) {
                    val act = ctx as? Activity ?: return@LaunchedEffect
                    runCatching {
                        act.requestedOrientation = if (carActive) {
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        } else {
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }
                }

                // 车载模式 / 横屏 / 播放页：隐藏系统栏（状态栏/导航栏），划边缘可临时呼出；竖屏普通界面恢复。
                // 横屏普通界面同样沉浸，超宽车机屏幕能拿到完整高度；同时下方用 statusBarsPadding 兜底，
                // 万一某些 ROM 隐藏失败也不会被状态栏盖住控件。
                DisposableEffect(carActive, UI.nowPlayingOpen, UI.immersive, wide) {
                    val act = ctx as? Activity
                    if (act != null) {
                        Immersive.apply(act, UI.immersive && (carActive || UI.nowPlayingOpen || wide))
                    }
                    onDispose { }
                }
                // 旋转 / 首次进入后重新申请最高刷新率（部分 ROM 切分辨率/方向后会回落到 60Hz）
                LaunchedEffect(wide, UI.highRefresh) {
                    val act = ctx as? Activity ?: return@LaunchedEffect
                    HighRefresh.apply(act, UI.highRefresh)
                }

                // 车载模式/普通模式之间切换用淡入 + 轻微缩放（动效关则直接切）
                AnimatedContent(
                    targetState = carActive,
                    transitionSpec = {
                        if (UI.motion == MotionLevel.OFF) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)) togetherWith
                            fadeOut(tween(MotionTokens.PANE, easing = MotionTokens.ease))
                    },
                    label = "orientationMode",
                ) { isCar ->
                    if (isCar) {
                        // 车载模式：超级沉浸（歌单侧栏 + 封面 + 歌词）
                        CarModeScreen()
                    } else {
                        // 普通界面：竖屏底部导航；横屏左侧导航栏 + 右侧内容（登录/设置/搜索横屏都能用）
                        val landscape = LocalWideLayout.current
                        if (landscape) {
                            Row(Modifier.fillMaxSize().statusBarsPadding()) {
                                SideRail(Modifier.width(84.dp).fillMaxHeight())
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    Box(Modifier.fillMaxSize().drawWithContent {
                                        if (!(UI.nowPlayingOpen && UI.npSettled)) drawContent()
                                    }) {
                                        PageHost(Modifier.fillMaxSize())
                                    }
                                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                        MiniPlayerBar()
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxSize().drawWithContent {
                                // 播放页完全展开并盖住底层后，跳过首页 / 迷你条 / 底栏的绘制
                                if (!(UI.nowPlayingOpen && UI.npSettled)) drawContent()
                            }) {
                                PageHost(Modifier.fillMaxSize())
                                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                    // 迷你条始终保留在底层：播放页从它展开/收回时，两端的画面完全重合，移除覆盖层不闪
                                    MiniPlayerBar()
                                    BottomNav()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 页面切换的动效（Cloudy pageMotion）：新页面从侧边滑入 34 单位并淡入，**没有**旧页面的退出动画
 * （原项目：两个页面叠在一起会都不像）。动效关闭时不走动画。
 */
@Composable
private fun PageHost(modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = UI.tab,
        modifier = modifier,
        transitionSpec = {
            if (UI.motion == MotionLevel.OFF) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val dir = targetState.ordinal - initialState.ordinal
                val enter =
                    if (UI.motion == MotionLevel.LITE) fadeIn(tween(MotionTokens.FADE))
                    else fadeIn(tween(MotionTokens.PAGE, easing = MotionTokens.ease)) +
                        slideInHorizontally(tween(MotionTokens.PAGE, easing = MotionTokens.ease)) { w ->
                            if (dir > 0) w / 14 else -w / 18
                        }
                // 旧页面立刻退场：没有 page Exit（Cloudy docs/ui.md 的规则）
                enter togetherWith ExitTransition.None
            }
        },
        label = "page",
    ) { tab ->
        when (tab) {
            RootTab.HOME -> HomeScreen()
            RootTab.FM -> FmScreen()
            RootTab.MINE -> MineScreen()
        }
    }
}

private data class NavSpec(val label: String, val icon: ImageVector, val tab: RootTab)

private val navSpecs = listOf(
    NavSpec("首页", Icons.Rounded.Home, RootTab.HOME),
    NavSpec("私人FM", Icons.Rounded.Radio, RootTab.FM),
    NavSpec("我的", Icons.Rounded.Person, RootTab.MINE),
)

/** 竖屏底部导航：选中的胶囊滑块带动画（Cloudy 的 lensSlide 340ms）。 */
@Composable
private fun BottomNav() {
    val p = LocalCloudyPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp).background(p.sidebar)) {
        val itemW = maxWidth / navSpecs.size
        val x by animateDpAsState(
            targetValue = itemW * UI.tab.ordinal,
            animationSpec = if (UI.motion == MotionLevel.OFF) snap() else tween(MotionTokens.LENS, easing = MotionTokens.ease),
            label = "navPill",
        )
        // 滑块
        Box(
            Modifier.offset(x = x).width(itemW).fillMaxHeight().padding(horizontal = 18.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(Corners.card.dp)).background(p.hover)
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            navSpecs.forEach { spec ->
                NavItem(spec, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** 横屏左侧导航栏：整列三等分，每个按钮在自己的 1/3 区域里居中。 */
@Composable
private fun SideRail(modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    Column(
        modifier.background(p.sidebar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        navSpecs.forEach { spec ->
            val chosen = UI.tab == spec.tab
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(68.dp).clip(RoundedCornerShape(Corners.card.dp))
                        .background(if (chosen) p.hover else Color.Transparent)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { UI.tab = spec.tab }
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(spec.icon, contentDescription = spec.label, tint = if (chosen) p.accent else p.muted,
                        modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(2.dp))
                    Label(spec.label, 11, if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        if (chosen) p.accent else p.muted)
                }
            }
        }
    }
}

@Composable
private fun NavItem(spec: NavSpec, modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    val chosen = UI.tab == spec.tab
    val tint by androidx.compose.animation.animateColorAsState(
        if (chosen) p.accent else p.muted,
        animationSpec = tween(MotionTokens.HOVER), label = "navTint",
    )
    Column(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { UI.tab = spec.tab },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(spec.icon, contentDescription = spec.label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Label(spec.label, 11, if (chosen) FontWeight.SemiBold else FontWeight.Normal, tint)
    }
}

@Composable
internal fun MiniPlayerBar(modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    val t = Player.current
    androidx.compose.animation.AnimatedVisibility(
        visible = t != null,
        modifier = modifier,
        enter = slideInVertically(tween(MotionTokens.PANE, easing = MotionTokens.ease)) { it } + fadeIn(tween(MotionTokens.PANE)),
        exit = slideOutVertically(tween(MotionTokens.LEAVE)) { it } + fadeOut(tween(MotionTokens.LEAVE)),
    ) {
        val track = Player.current ?: return@AnimatedVisibility
        val interaction = remember { MutableInteractionSource() }
        val press = rememberPressScale(interaction, 0.97f)
        val shape = RoundedCornerShape(Corners.pane.dp)
        // 液态玻璃：半透明渐变底 + 顶部高光 + 渐变描边，跟首页不透明的台历卡片明显区分
        val glassFill = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0xF216171C), Color(0xEB191A20), Color(0xF217181E), Color(0xF01B1C22),
            ) else listOf(
                Color(0xF2FFFFFF), Color(0xEDF2F3F7), Color(0xF0FFFFFF), Color(0xF4F7F7FA),
            ),
            start = Offset(0f, 0f),
            end = Offset(1200f, 260f),
        )
        val glassEdge = Brush.linearGradient(
            colors = if (p.dark) listOf(
                Color(0x8CFFFFFF), Color(0x1FFFFFFF), Color(0x33FFFFFF), Color(0x66FFFFFF),
            ) else listOf(
                Color(0xFFFFFFFF), Color(0x66FFFFFF), Color(0x99FFFFFF), Color(0xE6FFFFFF),
            ),
            start = Offset(0f, 0f),
            end = Offset(1200f, 260f),
        )
        // 发光/毛玻璃底单独一层：歌词逐帧重绘时不会连带重画玻璃底
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .onGloballyPositioned { MiniGeom.bar = it.boundsInRoot() }
                .graphicsLayer { scaleX = press; scaleY = press },
        ) {
            Box(
                // 主力版：静态 Liquid Glass 表面（通透白霜 + 镜面边缘光/色散）；兼容版：原来的渐变玻璃底
                if (LiquidGlass.enabled) Modifier.matchParentSize().liquidGlass(corner = Corners.pane.dp, intensity = 1.1f, topWaveGap = true)
                else Modifier.matchParentSize().clip(shape).background(glassFill).border(1.dp, glassEdge, shape),
            ) {
                if (LiquidGlass.enabled) {
                    // 音律律动只画在上边界中间一小段：随音律流动的水波波形（让出静态顶边，只有一层波形）
                    MusicWaveEdge(Modifier.matchParentSize().clip(shape))
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(shape)
                    .clickable(interactionSource = interaction, indication = null) { UI.nowPlayingOpen = true }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.onGloballyPositioned { MiniGeom.cover = it.boundsInRoot() }) {
                    CoverImage(track.cover, 42.dp, 13)
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier.widthIn(max = 120.dp).onGloballyPositioned { MiniGeom.title = it.boundsInRoot() },
                ) {
                    Label(track.name, 13, FontWeight.Medium, p.text, maxLines = 1, letterSpacing = (-0.1).sp)
                    Label(track.artists, 11, FontWeight.Normal, p.muted, maxLines = 1)
                }
                Spacer(Modifier.width(10.dp))
                MiniLyricLine(
                    Modifier.weight(1f).height(34.dp).onGloballyPositioned { MiniGeom.lyric = it.boundsInRoot() }
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = p.text,
                    modifier = Modifier.size(30.dp)
                        .onGloballyPositioned { MiniGeom.play = it.boundsInRoot() }
                        .clickable { Player.toggle() },
                )
            }
        }
    }
}

/**
 * 迷你播放条中间空隙里的动态歌词：当前句逐字点亮。
 *
 * 修复：以前用「整行宽度 × 时间进度」裁剪，英文歌是比例字体、每个字母宽度不同，
 * 扫光边界会和实际唱到的位置错位。现在：
 *  - 用 TextMeasurer 按同一套 style 实测每个字符右边界的像素位置；
 *  - 优先按逐字/逐词时间戳（YRC 或按字数分摊的 words）定位当前词，再按词内进度插值像素位置；
 *  - 没有 words 时按字符数进度映射到实测像素宽度。
 * 中英文都按真实字形宽度走，不再有偏差。
 */
@Composable
private fun MiniLyricLine(modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    val lyric = Player.lyric
    val lines = lyric?.lines ?: emptyList()
    val idx by remember(lyric) {
        derivedStateOf { if (lyric == null || lines.isEmpty()) -1 else lyric.indexAt(Player.positionMs) }
    }
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (idx >= 0) {
            val line = lines[idx]
            val next = lines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4000)
            // 与逐字歌词一致：有分词时用分词拼接出的文本，下标才能和 words 对齐
            val display = remember(line) {
                if (line.words.isNotEmpty()) line.words.joinToString("") { it.text } else line.text
            }
            val baseStyle = TextStyle(
                color = p.muted.copy(alpha = 0.62f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = CloudySans,
                letterSpacing = 0.sp,
            )
            val litStyle = baseStyle.copy(color = p.text.copy(alpha = 0.95f), fontWeight = FontWeight.Medium)
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            // 实测整行布局（不约束宽度，取每个字符的真实横坐标；超出可视区的部分由 clipRect 自动截断）
            val layout = remember(display, baseStyle) {
                measurer.measure(
                    text = display,
                    style = baseStyle,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    maxLines = 1,
                )
            }
            // charX[i] = 第 i 个字符左边界的像素 x（charX[len] 为整行宽度）
            val charX = remember(display, layout) {
                val n = display.length
                FloatArray(n + 1) { i -> layout.getHorizontalPosition(i.coerceIn(0, n), true) }
            }
            val boundary = remember(line, next) { mutableFloatStateOf(0f) }
            val playing = Player.playing
            LaunchedEffect(line, next, playing, charX) {
                val n = display.length
                val words = line.words
                fun boundaryAt(pos: Double): Float {
                    if (n == 0) return 0f
                    if (words.isEmpty()) {
                        val frac = ((pos - line.timeMs) / (next - line.timeMs).coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f)
                        val f = frac * n
                        val i = f.toInt().coerceIn(0, n - 1)
                        val t = f - i
                        return charX[i] + (charX[i + 1] - charX[i]) * t
                    }
                    var ci = 0
                    for (w in words) {
                        val len = w.text.length
                        val s = charX[ci.coerceIn(0, n)]
                        val e = charX[(ci + len).coerceIn(0, n)]
                        if (pos < w.startMs) return s
                        if (pos <= w.endMs || ci + len >= n) {
                            val span = (w.endMs - w.startMs).coerceAtLeast(1L)
                            val t = ((pos - w.startMs) / span).toFloat().coerceIn(0f, 1f)
                            return s + (e - s) * t
                        }
                        ci += len
                    }
                    return charX[n]
                }
                val init = LyricClock.frame(System.nanoTime(), Player.current?.id ?: -1L, Player.positionNow(), playing)
                boundary.floatValue = boundaryAt(init)
                if (!playing) return@LaunchedEffect
                while (isActive) {
                    withFrameNanos { ns ->
                        val pos = LyricClock.frame(ns, Player.current?.id ?: -1L, Player.positionNow(), true)
                        boundary.floatValue = boundaryAt(pos)
                    }
                }
            }
            Box(Modifier.fillMaxWidth()) {
                BasicText(
                    text = display, style = baseStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                BasicText(
                    text = display, style = litStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.matchParentSize().drawWithContent {
                        val w = this@drawWithContent.size.width
                        clipRect(right = boundary.floatValue.coerceIn(0f, w)) {
                            this@drawWithContent.drawContent()
                        }
                    },
                )
            }
        }
    }
}

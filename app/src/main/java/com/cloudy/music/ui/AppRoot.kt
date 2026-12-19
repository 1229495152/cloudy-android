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
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.isActive

@Composable
fun CloudyApp() {
    val palette = if (UI.dark) DarkPalette else LightPalette
    val ctx = LocalContext.current
    val view = LocalView.current
    CompositionLocalProvider(LocalCloudyPalette provides palette) {
        ThemeRevealHost {
            BoxWithConstraints(Modifier.fillMaxSize().background(palette.bg)) {
                val wide = maxWidth > maxHeight

                // 横屏 = 车载沉浸模式：隐藏系统栏（状态栏/导航栏），划边缘可临时呼出；竖屏恢复。
                DisposableEffect(wide) {
                    val window = (ctx as? Activity)?.window
                    val ctrl = window?.let { WindowCompat.getInsetsController(it, view) }
                    if (window != null && ctrl != null) {
                        if (wide) {
                            WindowCompat.setDecorFitsSystemWindows(window, false)
                            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            ctrl.hide(WindowInsetsCompat.Type.systemBars())
                        } else {
                            ctrl.show(WindowInsetsCompat.Type.systemBars())
                        }
                    }
                    onDispose {
                        if (window != null) WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
                    }
                }

                // 竖屏/横屏之间切换用淡入 + 轻微缩放（动效关则直接切）
                AnimatedContent(
                    targetState = wide,
                    transitionSpec = {
                        if (UI.motion == MotionLevel.OFF) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(MotionTokens.PANE, easing = MotionTokens.ease)) togetherWith
                            fadeOut(tween(MotionTokens.PANE, easing = MotionTokens.ease))
                    },
                    label = "orientationMode",
                ) { isWide ->
                    if (isWide) {
                        // 横屏：超级沉浸车载模式（歌单侧栏 + 封面 + 歌词，没有其他元素）
                        CarModeScreen()
                    } else {
                        val hazeState = rememberHazeState()
                        val blurStyle = remember { HazeBlurStyle { blurRadius(18.dp) } }
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                                PageHost(Modifier.fillMaxSize())
                            }
                            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                // 迷你条始终保留在底层：播放页从它展开/收回时，两端的画面完全重合，移除覆盖层不闪
                                MiniPlayerBar(hazeState, blurStyle)
                                BottomNav()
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

/** 横屏左侧导航栏。 */
@Composable
private fun SideRail(modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    Column(
        modifier.background(p.sidebar).padding(top = 40.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        navSpecs.forEach { spec ->
            val chosen = UI.tab == spec.tab
            Column(
                Modifier.width(68.dp).clip(RoundedCornerShape(Corners.card.dp))
                    .background(if (chosen) p.hover else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { UI.tab = spec.tab }
                    .padding(vertical = 10.dp),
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
private fun MiniPlayerBar(hazeState: HazeState, blurStyle: HazeBlurStyle, modifier: Modifier = Modifier) {
    val p = LocalCloudyPalette.current
    val t = Player.current
    val ctx = LocalContext.current
    val lowEnd = remember { isLowEndDevice(ctx) }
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
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .onGloballyPositioned { MiniGeom.bar = it.boundsInRoot() }
                .graphicsLayer { scaleX = press; scaleY = press }
                .clip(shape)
                .then(if (lowEnd) Modifier else Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = blurStyle))
                .background(glassFill)
                .border(1.dp, glassEdge, shape)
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

/** 迷你播放条中间空隙里的动态歌词：当前句逐字点亮。 */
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
            val progress = remember(line, next) { mutableFloatStateOf(0f) }
            val playing = Player.playing
            LaunchedEffect(line, next, playing) {
                fun calc(pos: Double): Float =
                    ((pos - line.timeMs) / (next - line.timeMs).coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
                val init = LyricClock.frame(System.nanoTime(), Player.current?.id ?: -1L, Player.positionNow(), playing)
                progress.floatValue = calc(init)
                if (!playing) return@LaunchedEffect
                while (isActive) {
                    withFrameNanos { ns ->
                        val pos = LyricClock.frame(ns, Player.current?.id ?: -1L, Player.positionNow(), true)
                        progress.floatValue = calc(pos)
                    }
                }
            }
            val baseStyle = TextStyle(
                color = p.muted.copy(alpha = 0.62f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = CloudySans,
                letterSpacing = 0.sp,
            )
            val litStyle = baseStyle.copy(color = p.text.copy(alpha = 0.95f), fontWeight = FontWeight.Medium)
            Box(Modifier.fillMaxWidth()) {
                BasicText(
                    text = line.text, style = baseStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                BasicText(
                    text = line.text, style = litStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.matchParentSize().drawWithContent {
                        val w = this@drawWithContent.size.width
                        clipRect(right = w * progress.floatValue) {
                            this@drawWithContent.drawContent()
                        }
                    },
                )
            }
        }
    }
}

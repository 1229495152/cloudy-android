package com.cloudy.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 正在播放页 —— Cloudy 的 ui_nowplaying.go / ui_nowplaying_portrait.go：
 *  · 背景是 Cloudy 的动态背景着色器（Backdrop.kt，8 个场景）
 *  · 竖屏：手机播放器布局 —— 大封面在上，标题在下，歌词居中，进度条，播放控制
 *  · 横屏：左边封面 + 信息 + 控制，右边歌词（Cloudy 的宽窗布局）
 *  · 逐字歌词、进度可点、点击封面区域可收起
 */
@Composable
fun NowPlayingScreen(closing: Boolean = false, skipIntro: Boolean = false, onClose: () -> Unit, onClosed: () -> Unit = {}) {
    val t = Player.current ?: return
    var coverColors by remember(t.cover) { mutableStateOf<List<Color>>(emptyList()) }
    LaunchedEffect(t.cover) {
        coverColors = CoverColors.cached(t.cover) ?: CoverColors.palette(t.cover)
    }
    val tint = coverColors.getOrNull(1) ?: Color(0xFF666A88)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxHeight > maxWidth * 1.2f) {
            NowPlayingPortrait(t, tint, onClose, closing, onClosed, skipIntro)
        } else {
            // 横屏：界面复用「车载模式」（歌单条 + 封面 + 歌词），
            // 展开/收起沿用竖屏同样的「从迷你播放条位置揭示全屏」动画。
            NowPlayingLandscapeReveal(closing, onClose, onClosed)
        }
    }
}

/**
 * 横屏播放页的展开/收起动画：
 * 以迷你播放条在根布局里的矩形为起点，圆角揭示窗口逐渐放大到全屏（内容随之前 20% 行程淡入）；
 * 收起时反向缩回迷你条位置，动画结束后再移除覆盖层。
 */
@Composable
private fun NowPlayingLandscapeReveal(
    closing: Boolean,
    onClose: () -> Unit,
    onClosed: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val bar = MiniGeom.bar
    LaunchedEffect(Unit) {
        if (UI.motion == MotionLevel.OFF) progress.snapTo(1f)
        else progress.animateTo(1f, tween(430, easing = MotionTokens.ease))
    }
    LaunchedEffect(closing) {
        if (closing) {
            if (UI.motion == MotionLevel.OFF) progress.snapTo(0f)
            else progress.animateTo(0f, tween(300, easing = MotionTokens.ease))
            onClosed()
        }
    }
    Box(
        Modifier.fillMaxSize()
            .drawWithContent {
                val p = progress.value.coerceIn(0f, 1f)
                if (bar != null && p < 1f) {
                    val cw = size.width
                    val ch = size.height
                    val q = 1f - p
                    val l = bar.left * q
                    val t = bar.top * q
                    val r = cw * p + bar.right * q
                    val bt = ch * p + bar.bottom * q
                    val rad = 20.dp.toPx() * q
                    val rect = Rect(l, t, r.coerceAtLeast(l + 0.01f), bt.coerceAtLeast(t + 0.01f))
                    val path = Path().apply {
                        addRoundRect(RoundRect(rect, CornerRadius(rad, rad)))
                    }
                    clipPath(path) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            }
            .graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                alpha = (p / 0.2f).coerceIn(0f, 1f)
            }
    ) {
        CarModeScreen(onExit = onClose, exitLabel = "收起播放页")
    }
}

/* ------------------------------------------------------------------ 竖屏 */

@Composable
private fun NowPlayingPortrait(
    t: Track,
    tint: Color,
    onClose: () -> Unit,
    closing: Boolean,
    onClosed: () -> Unit,
    skipIntro: Boolean = false,
) {
    var coverFinal by remember { mutableStateOf<Rect?>(null) }
    var titleFinal by remember { mutableStateOf<Rect?>(null) }
    var lyricsFinal by remember { mutableStateOf<Rect?>(null) }
    var playFinal by remember { mutableStateOf<Rect?>(null) }
    val progress = remember { Animatable(if (skipIntro) 1f else 0f) }
    LaunchedEffect(coverFinal, titleFinal, lyricsFinal, closing) {
        if (!closing && progress.value < 1f && coverFinal != null && titleFinal != null && lyricsFinal != null) {
            if (MiniGeom.cover == null) progress.snapTo(1f)
            else progress.animateTo(1f, tween(520, easing = MotionTokens.ease))
        }
    }
    // 收起：反向把封面/歌名/歌词移回迷你播放条的位置，再通知外层移除覆盖层
    LaunchedEffect(closing) {
        if (closing) {
            if (progress.value > 0f) progress.animateTo(0f, tween(440, easing = MotionTokens.ease))
            onClosed()
        }
    }
    // 不要在 composition 里读 progress.value：动画值只在 graphicsLayer / draw 阶段读取，
    // 这样展开收起 520ms 内整页不重组，只有绘制层在变。
    val open: () -> Float = { progress.value }
    // 飞行副本与静态元素在两端交接：0→1 起步、1→0 收尾各用 3.5% 行程交叉淡入淡出。
    // 整页（背景/静态内容）在最后 3% 淡出到下面的真实迷你条，避免端点跳变。
    fun smooth01(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val flightWeight: () -> Float = {
        val p = progress.value
        smooth01(p / 0.035f) * smooth01((1f - p) / 0.035f)
    }
    val staticWeight: () -> Float = { 1f - flightWeight() }
    val pageWeight: () -> Float = { smooth01(progress.value / 0.03f) }
    val scope = rememberCoroutineScope()
    val liked = t.id in Account.likedIds

    var comments by remember(t.id) {
        mutableStateOf(if (CommentCache.songId == t.id) CommentCache.comments else emptyList())
    }
    var commentsLoaded by remember(t.id) {
        mutableStateOf(CommentCache.songId == t.id && CommentCache.loaded)
    }
    LaunchedEffect(t.id, UI.showHotComments) {
        // 关闭热评时不清空已加载的数据：让退场动画仍能带着真实热评卡片一起淡出 / 收起；
        // 重新打开时若已有缓存直接入场，否则在此加载。
        if (!UI.showHotComments) return@LaunchedEffect
        if (CommentCache.songId == t.id && CommentCache.loaded) {
            comments = CommentCache.comments
            commentsLoaded = true
            return@LaunchedEffect
        }
        commentsLoaded = false
        val list = withContext(Dispatchers.IO) {
            runCatching { NetEase.hotComments(t.id, 8) }.getOrDefault(emptyList())
        }
        comments = list
        commentsLoaded = true
        CommentCache.songId = t.id
        CommentCache.comments = list
        CommentCache.loaded = true
    }

    val bar = MiniGeom.bar
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        // 按屏幕高度自适应：长屏（如 20:9 / 21:9）减小封面占比、给歌词更多空间；
        // 普通比例 / 平板保持封面大一些。整块中部仍可上下滑动。
        val aspect = maxHeight / maxWidth
        val coverFrac = when {
            aspect >= 2.0f -> 0.22f
            aspect >= 1.7f -> 0.25f
            else -> 0.28f
        }
        val coverSize: Dp = minOf(maxWidth - 80.dp, maxHeight * coverFrac, 280.dp)
        // 歌词区域高度随热评开关联动：
        //  · 热评开：紧凑高度（约 30%，至少 220dp），下方留给热评卡片；
        //  · 热评关：热评收起后，歌词区顺势向下扩充到约 46%（至少 340dp），配合双语 5 行歌词更舒展。
        val compactLyricsH: Dp = (maxHeight * 0.30f).coerceAtLeast(220.dp)
        val expandedLyricsH: Dp = (maxHeight * 0.46f).coerceAtLeast(340.dp).coerceAtMost(maxHeight * 0.52f)
        val lyricsH: Dp by animateDpAsState(
            targetValue = if (UI.showHotComments) compactLyricsH else expandedLyricsH,
            animationSpec = if (UI.motion == MotionLevel.OFF) snap() else tween(480, easing = MotionTokens.ease),
            label = "lyricsAreaHeight",
        )
        val playSize: Dp = if (maxHeight < 700.dp) 56.dp else 66.dp
        val scroll = rememberScrollState()
        val density = LocalDensity.current

        // 整页层：内容保持最终尺寸不动，用从迷你条圆角矩形生长到全屏的揭示窗口裁切。
        // 首尾 3% 整页层淡出，真实迷你条从下面接管，避免端点跳变。
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = pageWeight() }
                .drawWithContent {
                    val p = open().coerceIn(0f, 1f)
                    val b = bar
                    val cw = this@drawWithContent.size.width
                    val ch = this@drawWithContent.size.height
                    if (b != null && p < 1f && cw > 0f && ch > 0f) {
                        val q = 1f - p
                        val l = b.left * q
                        val t = b.top * q
                        val r = cw * p + b.right * q
                        val bt = ch * p + b.bottom * q
                        val rad = 20.dp.toPx() * q
                        val rect = Rect(l, t, r.coerceAtLeast(l + 0.01f), bt.coerceAtLeast(t + 0.01f))
                        val path = Path().apply {
                            addRoundRect(RoundRect(rect, CornerRadius(rad, rad)))
                        }
                        clipPath(path) { this@drawWithContent.drawContent() }
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
        // 背景保持全尺寸（不缩放、不拉伸）
        Backdrop(UI.backdrop, tint, Player.playing)

        // 液态玻璃卡片本体：从迷你条位置向四周放大铺满屏幕，随后淡出露出动态背景
        Canvas(Modifier.fillMaxSize()) {
            val b = bar ?: return@Canvas
            val p = open().coerceIn(0f, 1f)
            val q = 1f - p
            val l = b.left * q
            val t = b.top * q
            val r = size.width * p + b.right * q
            val bt = size.height * p + b.bottom * q
            val w = (r - l).coerceAtLeast(1f)
            val h = (bt - t).coerceAtLeast(1f)
            val corner = 20.dp.toPx() * q
            // 半透明玻璃层：底层真实迷你条同时可见，端点颜色不会跳
            val alpha = q.coerceIn(0f, 1f) * 0.55f
            val topLeft = Offset(l, t)
            val sz = Size(w, h)
            if (alpha > 0.01f) {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xF216171C), Color(0xEB191A20), Color(0xF01B1C22)),
                        start = topLeft,
                        end = Offset(r, t + h * 0.4f),
                    ),
                    topLeft = topLeft, size = sz,
                    cornerRadius = CornerRadius(corner, corner),
                    alpha = alpha,
                )
                drawRoundRect(
                    color = Color(0x66FFFFFF),
                    topLeft = topLeft, size = sz,
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 1.dp.toPx()),
                    alpha = alpha,
                )
            }
        }

        // 关闭「全面屏沉浸」时状态栏可见：顶部让出状态栏高度，避免「收起 / 更多」贴在状态栏上；
        // 底部控件区加大留白（底部导航栏安全区由 Root 的 navigationBarsPadding 统一处理），不再贴着屏幕底边。
        Column(
            Modifier.fillMaxSize()
                .then(if (UI.immersive) Modifier else Modifier.statusBarsPadding())
                .padding(
                    top = if (UI.immersive) 24.dp else 10.dp,
                    bottom = 28.dp,
                    start = 22.dp, end = 22.dp,
                )
        ) {
            // 顶栏：只留收起，歌名和歌手都放到封面下面居中
            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = open() }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.KeyboardArrowDown, "收起", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { onClose() })
                Spacer(Modifier.weight(1f))
                // 右上角「⋯」：可点击，弹出小气泡设置（封面动效 / 网易云热评开关）
                NowPlayingSettingsButton(tint = Color.White.copy(alpha = 0.68f))
            }

            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)) {
                // 封面 + 歌名 + 艺术家整体往下挪一点点（原来只有 2dp）
                Spacer(Modifier.height(18.dp))

                // 封面静态占位（测量最终位置）；飞行时由外层 flight 副本接管
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // 主力版高级液态玻璃：给竖屏封面加一圈静态液态玻璃边框（不做律动）
                    Box(
                        Modifier
                            .then(
                                if (LiquidGlass.enabled) Modifier
                                    .liquidGlass(corner = (Corners.pane + 9).dp, intensity = 1.05f, rim = 1.6.dp)
                                else Modifier
                            )
                            .graphicsLayer { alpha = staticWeight() }
                    ) {
                        Box(Modifier.then(if (LiquidGlass.enabled) Modifier.padding(9.dp) else Modifier)) {
                            Box(
                                Modifier.onGloballyPositioned { coverFinal = it.boundsInRoot() }
                                    // 点封面 → 专辑详情页（封面保持静止，不做旋转/呼吸等动效）
                                    .clip(RoundedCornerShape(Corners.pane.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openAlbumFromPlayer(t, coverFinal) }
                            ) {
                                // 切歌：旧封面向外淡出缩小、新封面带轻微放大淡入
                                AnimatedContent(
                                    targetState = t,
                                    contentKey = { it.id },
                                    transitionSpec = {
                                        if (UI.motion == MotionLevel.OFF) EnterTransition.None togetherWith ExitTransition.None
                                        else (fadeIn(tween(360, easing = MotionTokens.ease)) +
                                            scaleIn(tween(420, easing = MotionTokens.ease), initialScale = 0.88f)) togetherWith
                                            (fadeOut(tween(200, easing = MotionTokens.ease)) +
                                                scaleOut(tween(260, easing = MotionTokens.ease), targetScale = 1.06f))
                                    },
                                    label = "npCoverChange",
                                ) { tr -> CoverImageFade(tr.cover, coverSize, Corners.pane) }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 歌名 / 歌手：居中放在封面下方
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.onGloballyPositioned { titleFinal = it.boundsInRoot() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.graphicsLayer { alpha = staticWeight() },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AnimatedContent(
                                targetState = t,
                                contentKey = { it.id },
                                transitionSpec = {
                                    if (UI.motion == MotionLevel.OFF) EnterTransition.None togetherWith ExitTransition.None
                                    else (fadeIn(tween(340, easing = MotionTokens.ease)) +
                                        slideInVertically(tween(380, easing = MotionTokens.ease)) { it / 3 }) togetherWith
                                        (fadeOut(tween(180, easing = MotionTokens.ease)) +
                                            slideOutVertically(tween(240, easing = MotionTokens.ease)) { -it / 4 })
                                },
                                label = "npTitleChange",
                            ) { tr ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Label(tr.name, 23, FontWeight.Bold, Color.White, maxLines = 1, letterSpacing = (-0.4).sp)
                                    Spacer(Modifier.height(2.dp))
                                    // 点歌手名 → 歌手主页（带一个小 › 提示可点）
                                    Label(
                                        tr.artists + if (tr.artistId > 0L) " ›" else "",
                                        13, FontWeight.Medium, color = Color.White.copy(alpha = 0.72f), maxLines = 1,
                                        modifier = Modifier.clip(RoundedCornerShape(999.dp))
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                                openArtistFromPlayer(tr)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // 歌词：上下、左右都居中，并在区域上下留空
                Box(
                    Modifier.fillMaxWidth().height(lyricsH).onGloballyPositioned { lyricsFinal = it.boundsInRoot() },
                ) {
                    Box(
                        Modifier.graphicsLayer { alpha = staticWeight() },
                    ) {
                        AnimatedCenteredLyrics(
                            Modifier.fillMaxSize().padding(vertical = 6.dp),
                            // 竖屏播放页歌词放大一档 + 5 行 + 中英文双语对照（英文歌显示中文翻译，中文歌显示英文翻译等）
                            activeSize = 26, nearSize = 16, farSize = 12, showFar = true,
                            showTranslation = true,
                        )
                    }
                }

                // 热评入场 / 退场：展开收起高度 + 淡入淡出 + 轻微上滑/下滑；关闭时保留数据以完成退场动画。
                AnimatedVisibility(
                    // 数据未就绪时先不显示（等 commentsLoaded 再触发入场动画），避免首次加载完内容「啪」地出现；
                    // 关闭时保留 comments / commentsLoaded，让真实热评卡片完整走退场动画。
                    visible = UI.showHotComments && (commentsLoaded || comments.isNotEmpty()),
                    enter = if (UI.motion == MotionLevel.OFF) EnterTransition.None else
                        expandVertically(tween(460, easing = MotionTokens.ease), expandFrom = Alignment.Top) +
                            fadeIn(tween(320, easing = MotionTokens.ease)) +
                            slideInVertically(tween(460, easing = MotionTokens.ease)) { it / 8 },
                    exit = if (UI.motion == MotionLevel.OFF) ExitTransition.None else
                        shrinkVertically(tween(400, easing = MotionTokens.ease), shrinkTowards = Alignment.Top) +
                            fadeOut(tween(260, easing = MotionTokens.ease)) +
                            slideOutVertically(tween(400, easing = MotionTokens.ease)) { -it / 8 },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        if (comments.isNotEmpty()) {
                            HotCommentsPreview(
                                comments = comments,
                                open = open,
                                slidePx = with(density) { 340.dp.toPx() },
                                onOpen = { UI.commentsOpen = true },
                            )
                        } else if (commentsLoaded) {
                            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                Label("暂时没有热评", 12, FontWeight.Normal, Color.White.copy(alpha = 0.38f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            LiveProgressBar(Modifier.graphicsLayer { alpha = open() })
            Spacer(Modifier.height(6.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // 左边：红心（喜欢 / 取消喜欢，加入「我喜欢的音乐」）
                Icon(
                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (liked) "取消喜欢" else "喜欢",
                    tint = if (liked) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(26.dp).graphicsLayer { alpha = open() }.clickable {
                        if (!Account.loggedIn) UI.loginDialogOpen = true
                        else scope.launch { Account.toggleLike(t.id) }
                    },
                )
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.SkipPrevious, "上一首", tint = Color.White,
                    modifier = Modifier.size(34.dp).graphicsLayer { alpha = open() }.clickable { Player.prev() })
                Spacer(Modifier.width(18.dp))
                // 播放键：从迷你播放条的播放键位置平滑移到下方正中
                Box(Modifier.onGloballyPositioned { playFinal = it.boundsInRoot() }) {
                    Box(
                        Modifier.size(playSize)
                            .graphicsLayer { alpha = staticWeight() }
                            .clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
                            .clickable { Player.toggle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放/暂停",
                            tint = Color.White, modifier = Modifier.size(playSize * 0.52f))
                    }
                }
                Spacer(Modifier.width(18.dp))
                Icon(Icons.Rounded.SkipNext, "下一首", tint = Color.White,
                    modifier = Modifier.size(34.dp).graphicsLayer { alpha = open() }.clickable { Player.next() })
                Spacer(Modifier.weight(1f))
                // 右边：播放模式按钮，点一下按 顺序→循环→单曲→随机 轮换
                val mode = Player.playMode
                Column(
                    Modifier.graphicsLayer { alpha = open() }
                        .clip(RoundedCornerShape(10.dp)).clickable { Player.cyclePlayMode() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(modeIcon(mode), mode.label, tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(22.dp))
                    Label(mode.label, 9, FontWeight.Medium, Color.White.copy(alpha = 0.62f), maxLines = 1)
                }
            }
        }
        } // 整页层结束

        /* ---------------- 飞行层：在滚动裁剪和揭示窗口之外绘制 ----------------
         * 封面 / 歌名+歌手 / 歌词 / 播放键 从详情页最终位置平滑飞回迷你播放条（或反向）。
         * 之前这些元素画在 verticalScroll 里面，飞向底部迷你条时会被滚动视口裁掉，
         * 看起来像“缩进迷你条后忽然闪出来”；这里提到根层后不再被滚动区裁剪。 */
        val cf = coverFinal
        val tf = titleFinal
        val lf = lyricsFinal
        val pf = playFinal
        if (cf != null) {
            Box(
                Modifier.offset { IntOffset(cf.left.roundToInt(), cf.top.roundToInt()) }
                    .size(with(density) { cf.width.toDp() }, with(density) { cf.height.toDp() })
                    .graphicsLayer { alpha = flightWeight() },
            ) {
                Box(Modifier.fillMaxSize().fromMini(MiniGeom.cover, cf, open)) {
                    CoverImageFade(t.cover, coverSize, Corners.pane)
                }
            }
        }
        if (tf != null) {
            Box(
                Modifier.offset { IntOffset(tf.left.roundToInt(), tf.top.roundToInt()) }
                    .size(with(density) { tf.width.toDp() }, with(density) { tf.height.toDp() })
                    .graphicsLayer { alpha = flightWeight() },
            ) {
                Column(
                    Modifier.fillMaxSize().fromMini(MiniGeom.title, tf, open),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Label(t.name, 23, FontWeight.Bold, Color.White, maxLines = 1, letterSpacing = (-0.4).sp)
                    Spacer(Modifier.height(2.dp))
                    Label(t.artists, 13, FontWeight.Medium, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                }
            }
        }
        if (lf != null) {
            Box(
                Modifier.offset { IntOffset(lf.left.roundToInt(), lf.top.roundToInt()) }
                    .size(with(density) { lf.width.toDp() }, with(density) { lf.height.toDp() })
                    .graphicsLayer { alpha = flightWeight() },
            ) {
                Box(
                    Modifier.fillMaxSize().fromMini(MiniGeom.lyric, lf, open, minScale = 0.35f, startAlpha = 0.25f),
                ) {
                    LyricsFlightPreview()
                }
            }
        }
        if (pf != null) {
            Box(
                Modifier.offset { IntOffset(pf.left.roundToInt(), pf.top.roundToInt()) }
                    .size(with(density) { pf.width.toDp() }, with(density) { pf.height.toDp() })
                    .graphicsLayer { alpha = flightWeight() },
            ) {
                Box(
                    Modifier.fillMaxSize().fromMini(MiniGeom.play, pf, open, minScale = 0.3f)
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "播放/暂停",
                        tint = Color.White, modifier = Modifier.size(playSize * 0.52f))
                }
            }
        }
    }
}

/** 飞行用的轻量歌词快照（不做扫光，避免和整页歌词同时跑两套逐帧循环）。 */
@Composable
private fun LyricsFlightPreview() {
    val lyric = Player.lyric ?: return
    val lines = lyric.lines
    if (lines.isEmpty()) return
    val idx by remember(lyric) {
        derivedStateOf { lyric.indexAt(Player.positionMs) }
    }
    val prev = lines.getOrNull(idx - 1)?.text
    val cur = lines.getOrNull(idx)?.text
    val next = lines.getOrNull(idx + 1)?.text
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (prev != null) {
            Label(prev, 14, FontWeight.Bold, Color.White.copy(alpha = 0.42f), maxLines = 1)
            Spacer(Modifier.height(6.dp))
        }
        if (cur != null) {
            Label(cur, 22, FontWeight.Bold, Color.White, maxLines = 1)
            Spacer(Modifier.height(6.dp))
        }
        if (next != null) {
            Label(next, 14, FontWeight.Bold, Color.White.copy(alpha = 0.42f), maxLines = 1)
        }
    }
}

/** 把元素从迷你播放条里的 start 矩形平滑过渡到播放页里的 final 矩形。 */
private fun Modifier.fromMini(
    start: Rect?,
    final: Rect?,
    progress: () -> Float,
    minScale: Float = 0.2f,
    startAlpha: Float = 1f,
): Modifier {
    if (start == null || final == null || final.width <= 0f || final.height <= 0f) return this
    val startScale = minOf(start.width / final.width, start.height / final.height).coerceIn(minScale, 1f)
    val dx = start.center.x - final.center.x
    val dy = start.center.y - final.center.y
    return this.graphicsLayer {
        val p = progress()
        val q = 1f - p
        val sc = 1f + (startScale - 1f) * q
        scaleX = sc
        scaleY = sc
        translationX = dx * q
        translationY = dy * q
        alpha = startAlpha + (1f - startAlpha) * p
    }
}

@Composable
private fun HotCommentsPreview(comments: List<HotComment>, open: () -> Float, slidePx: Float, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().graphicsLayer { alpha = open() }.clip(RoundedCornerShape(10.dp))
                .clickable { onOpen() }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(11.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFFF6B70)))
            Spacer(Modifier.width(6.dp))
            Label("网易云热评", 12, FontWeight.Bold, Color.White.copy(alpha = 0.75f), letterSpacing = 0.2.sp)
            Spacer(Modifier.weight(1f))
            Label("查看全部 ›", 11, FontWeight.Normal, Color.White.copy(alpha = 0.45f))
        }
        Spacer(Modifier.height(4.dp))
        comments.take(2).forEachIndexed { idx, c ->
            Box(
                Modifier.graphicsLayer {
                    val p = open()
                    translationX = (if (idx == 0) -1f else 1f) * slidePx * (1f - p)
                    alpha = p
                },
            ) {
                CommentPreviewCard(c, onClick = onOpen)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CommentPreviewCard(c: HotComment, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Corners.card.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Color(0x1AFFFFFF))
            .border(1.dp, Color(0x26FFFFFF), shape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CoverImage(c.avatar, 28.dp, 14)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(c.user, 12, FontWeight.Medium, Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.weight(1f), maxLines = 1)
                Icon(
                    Icons.Rounded.Favorite, null,
                    tint = if (c.isLiked) Color(0xFFFF6B70) else Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(3.dp))
                Label(fmtLiked(c.liked), 10, FontWeight.Normal, Color.White.copy(alpha = 0.5f))
            }
            Spacer(Modifier.height(4.dp))
            Label(
                c.content, 12, FontWeight.Normal, Color.White.copy(alpha = 0.9f),
                modifier = Modifier.fillMaxWidth(), maxLines = 2, letterSpacing = 0.1.sp,
            )
        }
    }
}

private fun fmtLiked(n: Int): String = when {
    n >= 10000 -> "%.1f万".format(n / 10000f)
    else -> n.toString()
}

/* ------------------------------------------------------------- 共同小件 */

/** 封面：加载完淡入（Cloudy 的 loadedIn）。 */
@Composable
internal fun CoverImageFade(url: String, size: Dp, corner: Int) {
    val cached = remember(url) { cachedCover(url) }
    val a = remember(url) { Animatable(if (cached != null) 1f else 0f) }
    LaunchedEffect(url) { if (a.value < 1f) a.animateTo(1f, tween(MotionTokens.FADE, easing = MotionTokens.ease)) }
    Box(Modifier.graphicsLayer { alpha = if (cached != null) 1f else 0.35f + 0.65f * a.value }) {
        CoverImage(url, size, corner)
    }
}

@Composable
internal fun LyricsView(lineIdx: Int, listState: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier, big: Int) {
    val lyric = Player.lyric
    if (lyric == null || lyric.lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Label("暂无歌词", 14, color = Color.White.copy(alpha = 0.5f)) }
        return
    }
    LazyColumn(state = listState, modifier = modifier) {
        items(lyric.lines.size) { i ->
            val line = lyric.lines[i]
            val active = i == lineIdx
            val progress = if (active) {
                val next = lyric.lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                ((Player.positionMs - line.timeMs).toFloat() / (next - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            } else 0f
            SweepLyricLine(line.text, active, progress, big)
        }
    }
}

/**
 * 逐字点亮的歌词行（Cloudy lyric_sweep.go 的思路）。当前行放大加粗，其它行弱化。
 */
@Composable
private fun SweepLyricLine(text: String, active: Boolean, progress: Float, big: Int) {
    if (!active) {
        Label(text, (big * 0.72f).toInt(), FontWeight.Normal, Color.White.copy(alpha = 0.40f), letterSpacing = 0.sp)
        return
    }
    val chars = text.length
    val n = (chars * progress).toInt().coerceIn(0, chars)
    val lit = text.substring(0, n)
    val rest = text.substring(n)
    androidx.compose.foundation.text.BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(lit) }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f))) { append(rest) }
        },
        style = androidx.compose.ui.text.TextStyle(
            fontSize = big.sp,
            lineHeight = (big * 1.45f).sp,
            fontFamily = CloudySans,
            letterSpacing = 0.sp,
        ),
    )
}

@Composable
internal fun LiveProgressBar(modifier: Modifier = Modifier) {
    Box(modifier) {
        ProgressBar(Player.positionMs, Player.durationMs, onSeek = { Player.seekTo(it) })
    }
}

@Composable
internal fun ProgressBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column {
        Box(
            Modifier.fillMaxWidth().height(20.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { off -> if (durationMs > 0) onSeek((off.x / size.width * durationMs).toLong()) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)))
            Box(Modifier.fillMaxWidth(frac).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
            // 进度点
            Box(
                Modifier.fillMaxWidth(frac).height(3.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(fmtDuration(positionMs), 11, color = Color.White.copy(alpha = 0.5f))
            Label(fmtDuration(durationMs), 11, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

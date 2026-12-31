package com.cloudy.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.BackdropStyle
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.UI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val p = LocalCloudyPalette.current
    var themeCenter by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val act = ctx as? android.app.Activity
    var rate by remember { mutableStateOf(act?.let { HighRefresh.info(it).current } ?: 60f) }
    val maxRate = act?.let { HighRefresh.info(it).max } ?: 60f
    val wideLayout = LocalWideLayout.current

    @Composable fun card(content: @Composable ColumnScope.() -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane),
            content = content,
        )
    }
    @Composable fun section(title: String) {
        Label(title, 12, FontWeight.SemiBold, p.muted, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp))
    }

    @Composable fun Header() {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Icon(
                    Icons.Rounded.ArrowBack, "返回",
                    tint = p.text,
                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(999.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBack() },
                )
                Spacer(Modifier.width(10.dp))
            }
            Label("设置", 30, FontWeight.Bold, letterSpacing = (-0.5).sp)
        }
    }

    @Composable fun AccountSection() {
        section("账号")
        card {
            val prof = com.cloudy.music.Account.profile
            SettingsRow(
                if (prof != null) prof.nickname else "未登录",
                if (prof != null) "已登录 · 我的歌单 / 我喜欢的音乐 / 会员" else "登录后可使用每日推荐、私人FM 与歌单",
            ) {
                if (prof != null) {
                    Label("退出登录", 12, color = p.muted, modifier = Modifier.clickable { com.cloudy.music.Account.logout() })
                } else {
                    PressableCapsule(onClick = { UI.loginDialogOpen = true }) { Label("登录", 13, FontWeight.SemiBold, p.accent) }
                }
            }
        }
    }

    @Composable fun PlaySection() {
        section("播放与歌词")
        card {
            SettingsRow("音质", "标准 / 较高 / 极高 / 无损 / Hi-Res / 超清母带（无损以上为会员音质）") {
                SegmentedControl(
                    options = com.cloudy.music.QualityLevel.entries.map { it.label },
                    selected = UI.quality.ordinal,
                    onSelect = {
                        UI.quality = com.cloudy.music.QualityLevel.entries[it]
                        com.cloudy.music.Prefs.putString("quality", UI.quality.name)
                    },
                    scrollable = true,
                )
            }
            DividerLine()
            SettingsRow("桌面歌词", "在系统桌面显示悬浮歌词，边听边看") {
                SwitchBox(checked = UI.desktopLyric, onChange = { on ->
                    if (on) {
                        if (!com.cloudy.music.DeskLyric.canDraw(ctx)) {
                            com.cloudy.music.DeskLyric.requestPermission(ctx)
                            UI.desktopLyric = false
                        } else {
                            com.cloudy.music.DeskLyric.start(ctx); UI.desktopLyric = true
                        }
                    } else { com.cloudy.music.DeskLyric.stop(ctx); UI.desktopLyric = false }
                    com.cloudy.music.Prefs.putBool("desktop_lyric", UI.desktopLyric)
                })
            }
            DividerLine()
            SettingsRow("网易云热评", "竖屏播放页显示热评，可查看全部、点赞、发评论") {
                SwitchBox(checked = UI.showHotComments, onChange = { on ->
                    UI.showHotComments = on
                    com.cloudy.music.Prefs.putBool("show_comments", on)
                })
            }
        }
    }

    @Composable fun AppearanceSection() {
        section("外观与动效")
        card {
            SettingsRow(
                "深色模式",
                if (com.cloudy.music.EInk.enabled) "深色 / 浅色（墨水屏专用高对比配色：纯黑底白字 / 纯白底黑字）" else "深色 / 浅色",
            ) {
                Row(Modifier.onGloballyPositioned { themeCenter = it.boundsInRoot().center }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        ThemeReveal.toggle(themeCenter)
                    }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Label(if (UI.dark) "开" else "关", 13, FontWeight.SemiBold, p.accent)
                }
            }
            if (LiquidGlass.supported) {
                DividerLine()
                SettingsRow(
                    "高级液态玻璃",
                    "Apple Liquid Glass 风格：半透明白霜玻璃体、镜面边缘光与折光色散（主力版专属；关闭后使用经典渐变玻璃）",
                ) {
                    SwitchBox(checked = UI.liquidGlass, onChange = { on ->
                        UI.liquidGlass = on
                        com.cloudy.music.Prefs.putBool("liquid_glass_advanced", on)
                    })
                }
            }
            DividerLine()
            SettingsRow("动效", "关：全部静态 · 精简：省电 · 完整：背景跟随屏幕刷新率（120Hz 屏即 120Hz）") {
                SegmentedControl(
                    options = listOf("关", "精简", "完整"),
                    selected = UI.motion.ordinal,
                    onSelect = {
                        UI.motion = MotionLevel.entries[it]
                        com.cloudy.music.Prefs.putString("motion", UI.motion.name)
                    },
                )
            }
            if (!com.cloudy.music.EInk.enabled) {
                DividerLine()
                SettingsRow("播放页背景", "静态省电；其余 8 种为 Cloudy 同款动态背景") {
                    SegmentedControl(
                        options = BackdropStyle.entries.map { it.label },
                        selected = UI.backdrop.ordinal,
                        onSelect = {
                            UI.backdrop = BackdropStyle.entries[it]
                            com.cloudy.music.Prefs.putString("backdrop", UI.backdrop.name)
                        },
                        scrollable = true,
                    )
                }
                DividerLine()
                SettingsRow("高刷新率", "当前 ${rate.toInt()}Hz · 最高 ${maxRate.toInt()}Hz · 跟随屏幕最高刷新率") {
                    SwitchBox(checked = UI.highRefresh, onChange = { on ->
                        UI.highRefresh = on
                        com.cloudy.music.Prefs.putBool("high_refresh", on)
                        act?.let { HighRefresh.apply(it, on); rate = HighRefresh.info(it).current }
                    })
                }
            }
            DividerLine()
            SettingsRow("全面屏沉浸", "车载模式与播放页隐藏状态栏 / 手势小白条") {
                SwitchBox(checked = UI.immersive, onChange = { on ->
                    UI.immersive = on
                    com.cloudy.music.Prefs.putBool("immersive", on)
                })
            }
        }
    }

    @Composable fun ScaleSection() {
        val globalOptions = listOf("85%", "100%", "115%", "130%", "150%")
        val globalValues = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f)
        val pageOptions = listOf("标准", "大", "特大", "超大")
        val pageValues = listOf(1f, 1.15f, 1.32f, 1.5f)
        fun idx(v: Float, vals: List<Float>): Int = vals.indices.minByOrNull { kotlin.math.abs(vals[it] - v) } ?: 1
        section("界面大小")
        card {
            SettingsRow("整体缩放", "所有界面一起缩放；低密度车机屏（如 1280×720）还会在基础层自动放大") {
                SegmentedControl(globalOptions, idx(UI.uiScale, globalValues), onSelect = { i ->
                    UI.uiScale = globalValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale", UI.uiScale)
                }, scrollable = true)
            }
            DividerLine()
            SettingsRow("首页", "只调首页（搜索栏 / 台历卡片 / 歌曲列表）") {
                SegmentedControl(pageOptions, idx(UI.uiScaleHome, pageValues), onSelect = { i ->
                    UI.uiScaleHome = pageValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale_home", UI.uiScaleHome)
                })
            }
            DividerLine()
            SettingsRow("私人 FM", "只调私人 FM 页面") {
                SegmentedControl(pageOptions, idx(UI.uiScaleFm, pageValues), onSelect = { i ->
                    UI.uiScaleFm = pageValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale_fm", UI.uiScaleFm)
                })
            }
            DividerLine()
            SettingsRow("我的 / 歌单", "只调「我的」与歌单详情页") {
                SegmentedControl(pageOptions, idx(UI.uiScaleMine, pageValues), onSelect = { i ->
                    UI.uiScaleMine = pageValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale_mine", UI.uiScaleMine)
                })
            }
            DividerLine()
            SettingsRow("播放页 / 车载", "只调竖屏正在播放页、横屏完整播放页与车载模式") {
                SegmentedControl(pageOptions, idx(UI.uiScalePlayer, pageValues), onSelect = { i ->
                    UI.uiScalePlayer = pageValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale_player", UI.uiScalePlayer)
                })
            }
            DividerLine()
            SettingsRow("设置页", "只调设置页（这里改完立即生效，可实时预览）") {
                SegmentedControl(pageOptions, idx(UI.uiScaleSettings, pageValues), onSelect = { i ->
                    UI.uiScaleSettings = pageValues[i]
                    com.cloudy.music.Prefs.putFloat("ui_scale_settings", UI.uiScaleSettings)
                })
            }
        }
    }

    @Composable fun EInkSection() {
        if (!com.cloudy.music.EInk.enabled) return
        section("墨水屏显示")
        card {
            SettingsRow(
                "封面优化算法",
                "墨水屏版专用：对比度增强 + Floyd–Steinberg 误差扩散（16 级灰度，误差系数 0.85，抑制高光噪点）；切换后已缓存封面会重新处理",
            ) {
                SegmentedControl(
                    options = listOf("关闭", "灰度增强", "灰度抖动"),
                    selected = UI.einkCoverAlgo,
                    onSelect = { i ->
                        UI.einkCoverAlgo = i.coerceIn(0, 2)
                        com.cloudy.music.Prefs.putInt("eink_cover_algo", UI.einkCoverAlgo)
                        CoverCache.evictMemoryOnly()
                    },
                )
            }
            DividerLine()
            SettingsRow("提示", "深色 / 浅色模式可在「外观与动效」里切换；墨水屏版默认静态界面，动效、音质、界面大小、缓存清理等设置都可正常使用并保存") {}
        }
    }

    @Composable fun CarSection() {
        section("横屏与车载")
        card {
            SettingsRow(
                "横屏自动打开车载模式",
                "默认关闭。关闭时横屏保持普通界面（可登录、设置）；也可随时点首页右上角「车载模式」手动进入",
            ) {
                SwitchBox(checked = UI.landscapeAutoCar, onChange = { on ->
                    UI.landscapeAutoCar = on
                    com.cloudy.music.Prefs.putBool("landscape_auto_car", on)
                })
            }
            DividerLine()
            SettingsRow(
                "横屏歌单栏",
                if (UI.carPlaylistIds.isEmpty()) "当前显示全部歌单" else "已选 ${UI.carPlaylistIds.size} 个歌单",
            ) {
                PressableCapsule(onClick = { UI.carPlaylistPickerOpen = true }) {
                    Label("选择歌单", 13, FontWeight.SemiBold, p.accent)
                }
            }
        }
    }

    @Composable fun BackgroundSection() {
        section("后台与兼容")
        card {
            SettingsRow(
                "后台播放 / 保活",
                "小米/红米 省电策略→无限制 · OPPO/一加/realme ColorOS 电池→应用耗电管理→允许后台活动 · vivo/iQOO OriginOS 电池→后台耗电管理→允许后台高耗电 · 荣耀/华为 应用启动管理→手动管理",
            ) {
                PressableCapsule(onClick = {
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:" + ctx.packageName),
                            )
                        )
                    }
                }) { Label("应用设置", 13, FontWeight.SemiBold, p.accent) }
            }
        }
    }

    @Composable fun CacheSection() {
        var cacheSize by remember { mutableStateOf(CoverCache.diskSizeBytes()) }
        var memCount by remember { mutableStateOf(CoverCache.memoryCount()) }
        var busy by remember { mutableStateOf(false) }
        var cleared by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        section("存储与缓存")
        card {
            SettingsRow(
                "图片缓存（封面 · 歌手头像 · 专辑封面）",
                "内存 $memCount 张 · 磁盘 ${formatCacheSize(cacheSize)}。歌曲封面、歌手头像、专辑封面都缓存；头像与专辑封面单独置顶内存 + 分类磁盘，切歌 / 重进歌手页、专辑页直接命中，不重新下载",
            ) {
                PressableCapsule(onClick = {
                    if (!busy) scope.launch {
                        busy = true
                        withContext(Dispatchers.IO) {
                            CoverCache.clearAll()
                            CoverColors.clear()
                        }
                        cacheSize = CoverCache.diskSizeBytes()
                        memCount = CoverCache.memoryCount()
                        busy = false
                        cleared = true
                    }
                }) { Label(if (busy) "清理中…" else if (cleared) "已清理 ✓" else "清理缓存", 13, FontWeight.SemiBold, p.accent) }
            }
        }
    }

    @Composable fun AboutSection() {
        section("支持与关于")
        card {
            SettingsRow("打赏作者", "觉得好用？请白菜不是Cabbage 喝杯咖啡") {
                PressableCapsule(onClick = { UI.donateOpen = true }) { Label("打赏", 13, FontWeight.SemiBold, p.accent) }
            }
            DividerLine()
            SettingsRow("作者", "白菜不是Cabbage") {}
            DividerLine()
            SettingsRow("特别鸣谢", "B站用户 亚星纤维") {}
            DividerLine()
            SettingsRow(
                "关于",
                if (com.cloudy.music.EInk.enabled) "Cloudy 墨水屏版 v2.1.30-eink · 源自 nya-owo/cloudy（AGPL-3.0）"
                else "Cloudy 安卓版 v2.1.30 · 源自 nya-owo/cloudy（AGPL-3.0）",
            ) {}
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg)) {
        if (wideLayout) {
            // 横屏：两栏布局，各自独立滚动；顶部返回条横跨整屏
            Column(
                Modifier.fillMaxSize().then(if (wideLayout) Modifier.statusBarsPadding() else Modifier)
                    .padding(top = 12.dp, bottom = 14.dp, start = 24.dp, end = 24.dp)
            ) {
                Header()
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        AccountSection(); Spacer(Modifier.height(8.dp))
                        PlaySection(); Spacer(Modifier.height(8.dp))
                        AppearanceSection(); Spacer(Modifier.height(8.dp))
                        if (com.cloudy.music.EInk.enabled) { EInkSection(); Spacer(Modifier.height(8.dp)) }
                        ScaleSection(); Spacer(Modifier.height(8.dp))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        CarSection(); Spacer(Modifier.height(8.dp))
                        BackgroundSection(); Spacer(Modifier.height(8.dp))
                        CacheSection(); Spacer(Modifier.height(8.dp))
                        AboutSection(); Spacer(Modifier.height(8.dp))
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(top = 32.dp, bottom = 100.dp, start = 16.dp, end = 16.dp),
            ) {
                Header()
                Spacer(Modifier.height(6.dp))
                AccountSection(); Spacer(Modifier.height(8.dp))
                PlaySection(); Spacer(Modifier.height(8.dp))
                AppearanceSection(); Spacer(Modifier.height(8.dp))
                if (com.cloudy.music.EInk.enabled) { EInkSection(); Spacer(Modifier.height(8.dp)) }
                ScaleSection(); Spacer(Modifier.height(8.dp))
                CarSection(); Spacer(Modifier.height(8.dp))
                BackgroundSection(); Spacer(Modifier.height(8.dp))
                CacheSection(); Spacer(Modifier.height(8.dp))
                AboutSection(); Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun SettingsRow(title: String, sub: String, control: @Composable () -> Unit) {
    val p = LocalCloudyPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 窄（手机竖屏）时：标题在上、控件另起一行；宽（横屏一栏）时：左右一行
        if (maxWidth < 480.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Label(title, 14, FontWeight.SemiBold)
                Label(sub, 11, color = p.muted)
                Spacer(Modifier.height(8.dp))
                control()
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Label(title, 14, FontWeight.SemiBold)
                    Label(sub, 11, color = p.muted)
                }
                Spacer(Modifier.width(8.dp))
                control()
            }
        }
    }
}

@Composable
private fun DividerLine() {
    val p = LocalCloudyPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
}

/** 一个小开关（Cloudy 的 k.toggle）。 */
@Composable
fun SwitchBox(checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalCloudyPalette.current
    val bg by animateColorAsState(if (checked) p.accent else p.hover, animationSpec = tween(MotionTokens.HOVER), label = "switchBg")
    Box(
        Modifier.width(46.dp).height(26.dp).clip(RoundedCornerShape(Corners.capsule.dp)).background(bg)
            .clickable { onChange(!checked) }.padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(20.dp).clip(RoundedCornerShape(Corners.capsule.dp)).background(androidx.compose.ui.graphics.Color.White))
    }
}

/**
 * 分段控件：胶囊滑块在选项间滑动（Cloudy 的 segmentedControl / lensSlide 340ms）。
 * scrollable = true 时选项多，可横向滚动（「播放页背景」9 个场景）。
 */
@Composable
fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, scrollable: Boolean = false) {
    val p = LocalCloudyPalette.current
    val rowState = rememberScrollState()
    val capsule = RoundedCornerShape(Corners.capsule.dp)
    // 每一项在窗口里的位置（boundsInRoot）→ 算出胶囊滑块相对控件左上角的位置。
    val itemRects = remember { mutableStateMapOf<Int, Rect>() }
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val indLeft = remember { Animatable(0f) }
    val indTop = remember { Animatable(0f) }
    val indWidth = remember { Animatable(0f) }
    val indHeight = remember { Animatable(0f) }
    var indicatorReady by remember { mutableStateOf(false) }
    val selectedRect = itemRects[selected]
    val origin = boxOrigin

    // 选中项滚进视野（多选项背景 / 音质行）
    LaunchedEffect(selected) {
        if (scrollable) {
            val target = (selected * 56).coerceAtLeast(0)
            rowState.animateScrollTo(target.coerceAtMost(rowState.maxValue))
        }
    }

    // 果冻胶囊：滑块的位置 / 宽度 / 高度分别用不同阻尼的 spring 追向新选项——
    // 滑动途中会被「拉长 / 挤压」一点，到达后过冲再回落，像果冻一样 Q 弹。
    LaunchedEffect(selected, selectedRect, origin) {
        val r = selectedRect ?: return@LaunchedEffect
        val targetLeft = r.left - origin.x
        val targetTop = r.top - origin.y
        if (UI.motion == MotionLevel.OFF) {
            indLeft.snapTo(targetLeft); indTop.snapTo(targetTop)
            indWidth.snapTo(r.width); indHeight.snapTo(r.height)
            indicatorReady = true
            return@LaunchedEffect
        }
        if (!indicatorReady) {
            indLeft.snapTo(targetLeft); indTop.snapTo(targetTop)
            indWidth.snapTo(r.width); indHeight.snapTo(r.height)
            indicatorReady = true
        } else {
            launch { indLeft.animateTo(targetLeft, spring(dampingRatio = 0.55f, stiffness = 430f)) }
            launch { indTop.animateTo(targetTop, spring(dampingRatio = 0.62f, stiffness = 520f)) }
            launch { indWidth.animateTo(r.width, spring(dampingRatio = 0.42f, stiffness = 300f)) }
            launch { indHeight.animateTo(r.height, spring(dampingRatio = 0.52f, stiffness = 420f)) }
        }
    }

    Box(
        Modifier.clip(capsule).background(p.hover)
            .onGloballyPositioned { boxOrigin = it.positionInRoot() }
            .drawBehind {
                if (indicatorReady) {
                    val w = indWidth.value.coerceAtLeast(1f)
                    val h = indHeight.value.coerceAtLeast(1f)
                    drawRoundRect(
                        color = p.accent,
                        topLeft = Offset(indLeft.value, indTop.value),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(h / 2f, h / 2f),
                    )
                }
            }
            .padding(3.dp)
    ) {
        Row(Modifier.then(if (scrollable) Modifier.fillMaxWidth().horizontalScroll(rowState) else Modifier)) {
            options.forEachIndexed { i, o ->
                val chosen = i == selected
                // 文字颜色平滑过渡；滑块本身由上面的果冻胶囊绘制
                val textColor by animateColorAsState(
                    if (chosen) p.onAccent else p.muted,
                    animationSpec = tween(MotionTokens.HOVER), label = "segText",
                )
                Box(
                    Modifier.onGloballyPositioned { itemRects[i] = it.boundsInRoot() }
                        .clip(capsule)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Label(o, 12, if (chosen) FontWeight.SemiBold else FontWeight.Normal, textColor)
                }
            }
        }
    }
}

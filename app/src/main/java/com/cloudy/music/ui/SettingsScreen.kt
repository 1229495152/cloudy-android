package com.cloudy.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.BackdropStyle
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.MotionTokens
import com.cloudy.music.UI

@Composable
fun SettingsScreen() {
    val p = LocalCloudyPalette.current
    var themeCenter by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 44.dp, bottom = 100.dp, start = 16.dp, end = 16.dp)) {
        Label("设置", 30, FontWeight.Bold, letterSpacing = (-0.5).sp)
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane)) {
            // 账号
            val prof = com.cloudy.music.Account.profile
            SettingsRow(
                if (prof != null) prof.nickname else "未登录",
                if (prof != null) "已登录 · 我的歌单 / 我喜欢的音乐 / 会员" else "登录后，每日推荐与歌单将根据你的口味生成",
            ) {
                if (prof != null) {
                    Label("退出", 12, color = p.muted, modifier = Modifier.clickable { com.cloudy.music.Account.logout() })
                } else {
                    PressableCapsule(onClick = { UI.loginDialogOpen = true }) { Label("登录", 13, FontWeight.SemiBold, p.accent) }
                }
            }
            DividerLine()
            // 音质：6 档，横滑分段
            SettingsRow("音质", "标准 · 较高 · 极高 · 无损 · Hi-Res · 超清母带（无损以上需黑胶会员）") {
                SegmentedControl(
                    options = com.cloudy.music.QualityLevel.entries.map { it.label },
                    selected = UI.quality.ordinal,
                    onSelect = { UI.quality = com.cloudy.music.QualityLevel.entries[it] },
                    scrollable = true,
                )
            }
            DividerLine()
            // 桌面歌词
            SettingsRow("桌面歌词", "歌词浮在屏幕上，边听边看") {
                SwitchBox(checked = UI.desktopLyric, onChange = { on ->
                    if (on) {
                        if (!com.cloudy.music.DeskLyric.canDraw(ctx)) {
                            com.cloudy.music.DeskLyric.requestPermission(ctx)
                            UI.desktopLyric = false
                        } else {
                            com.cloudy.music.DeskLyric.start(ctx); UI.desktopLyric = true
                        }
                    } else { com.cloudy.music.DeskLyric.stop(ctx); UI.desktopLyric = false }
                })
            }
            DividerLine()
            // 网易云热评开关
            SettingsRow("网易云热评", "竖屏播放页显示热评，可点开看全部 / 发评论 / 点赞") {
                SwitchBox(checked = UI.showHotComments, onChange = { on ->
                    UI.showHotComments = on
                    com.cloudy.music.Prefs.putBool("show_comments", on)
                })
            }
            DividerLine()
            // 横屏歌单栏：只显示勾选的歌单
            SettingsRow(
                "横屏歌单栏",
                if (UI.carPlaylistIds.isEmpty()) "当前显示全部歌单 · 点击挑选要显示的歌单"
                else "已选 ${UI.carPlaylistIds.size} 个歌单",
            ) {
                PressableCapsule(onClick = { UI.carPlaylistPickerOpen = true }) {
                    Label("选择", 13, FontWeight.SemiBold, p.accent)
                }
            }
            DividerLine()
            // 深色模式：点这一行，新主题从这一行圆形扩散（themeReveal）
            SettingsRow("深色模式", "点击切换 · 新主题从这一行圆形扩散") {
                Row(Modifier.onGloballyPositioned { themeCenter = it.boundsInRoot().center }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        ThemeReveal.toggle(themeCenter)
                    }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Label(if (UI.dark) "开" else "关", 13, FontWeight.SemiBold, p.accent)
                }
            }
            DividerLine()
            SettingsRow("动效", "off / lite / full 三档（Cloudy motionLevel）") {
                SegmentedControl(
                    options = listOf("关", "精简", "完整"),
                    selected = UI.motion.ordinal,
                    onSelect = { UI.motion = MotionLevel.entries[it] },
                )
            }
            DividerLine()
            SettingsRow("播放页背景", "静态 · 烟雾 · 丝绸 · 光斑 · 极光 · 星空 · 深海 · 波纹 · 月夜") {
                // 九个选项：用可横向滚动的分段
                SegmentedControl(
                    options = BackdropStyle.entries.map { it.label },
                    selected = UI.backdrop.ordinal,
                    onSelect = { UI.backdrop = BackdropStyle.entries[it] },
                    scrollable = true,
                )
            }
            DividerLine()
            SettingsRow("打赏作者", "觉得好用？请白菜不是Cabbage 喝杯咖啡") {
                PressableCapsule(onClick = { UI.donateOpen = true }) { Label("打赏", 13, FontWeight.SemiBold, p.accent) }
            }
            DividerLine()
            SettingsRow("作者", "白菜不是Cabbage") {}
            DividerLine()
            SettingsRow("关于", "Cloudy 安卓版 v2.0.5 · 作者 白菜不是Cabbage · 源自 nya-owo/cloudy（AGPL-3.0）") {}
        }
    }
}

@Composable
private fun SettingsRow(title: String, sub: String, control: @Composable () -> Unit) {
    val p = LocalCloudyPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 竖屏（窄）时：标题在上、控件另起一行；横屏（宽）时：左右一行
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
private fun SwitchBox(checked: Boolean, onChange: (Boolean) -> Unit) {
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
    // 选中项滚进视野
    LaunchedEffect(selected) {
        if (scrollable) {
            val target = (selected * 56).coerceAtLeast(0)
            rowState.animateScrollTo(target.coerceAtMost(rowState.maxValue))
        }
    }

    Row(
        Modifier.clip(RoundedCornerShape(Corners.capsule.dp)).background(p.hover).padding(3.dp)
            .then(if (scrollable) Modifier.fillMaxWidth().horizontalScroll(rowState) else Modifier)
    ) {
        options.forEachIndexed { i, o ->
            val chosen = i == selected
            val bg by animateColorAsState(
                if (chosen) p.accent else androidx.compose.ui.graphics.Color.Transparent,
                animationSpec = if (UI.motion == MotionLevel.OFF) snap() else tween(MotionTokens.LENS / 2, easing = MotionTokens.ease),
                label = "segBg",
            )
            val textColor by animateColorAsState(
                if (chosen) p.onAccent else p.muted,
                animationSpec = tween(MotionTokens.HOVER), label = "segText",
            )
            Box(
                Modifier.clip(RoundedCornerShape(Corners.capsule.dp)).background(bg)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Label(o, 12, if (chosen) FontWeight.SemiBold else FontWeight.Normal, textColor)
            }
        }
    }
}

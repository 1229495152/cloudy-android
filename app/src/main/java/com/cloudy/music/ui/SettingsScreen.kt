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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 44.dp, bottom = 100.dp, start = 16.dp, end = 16.dp)) {
        Label("设置", 30, FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corners.pane.dp)).background(p.pane)) {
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
            SettingsRow("关于", "Cloudy 安卓版 v1.2.0 · 作者 白菜不是Cabbage · 源自 nya-owo/cloudy（AGPL-3.0）") {}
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

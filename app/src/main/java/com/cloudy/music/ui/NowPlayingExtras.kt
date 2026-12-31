package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.PopupPositionProvider
import com.cloudy.music.BackdropStyle
import com.cloudy.music.DarkPalette
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MotionLevel
import com.cloudy.music.Prefs
import com.cloudy.music.QualityLevel
import com.cloudy.music.UI

/**
 * 播放页右上角「⋯」按钮：点开是一个**液态玻璃**小气泡设置窗（带弹性弹出 / 收回动画），集成：
 *  · 播放页背景（静态 / 烟雾 / 丝绸 / 光斑 / 极光 / 星空 / 深海 / 波纹 / 月夜）；
 *  · 音质（标准 / 较高 / 极高 / 无损 / Hi-Res / 超清母带）；
 *  · 网易云热评开关（竖屏播放页显示/隐藏热评）。
 * 竖屏正在播放页顶栏与车载 / 横屏完整播放页右上角共用；选择立即生效并保存到 Prefs。
 */
@Composable
fun NowPlayingSettingsButton(modifier: Modifier = Modifier, tint: Color = Color.White.copy(alpha = 0.72f)) {
    var open by remember { mutableStateOf(false) }
    var rendered by remember { mutableStateOf(false) }
    // 0 = 收起，1 = 完全展开；spring 过冲到 >1 再回落 → 果冻弹出感
    val pop = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) {
            rendered = true
            if (UI.motion == MotionLevel.OFF) {
                pop.snapTo(1f)
            } else {
                pop.snapTo(0f)
                pop.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 430f))
            }
        } else if (rendered) {
            if (UI.motion == MotionLevel.OFF) pop.snapTo(0f)
            else pop.animateTo(0f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
            rendered = false
        }
    }
    val density = LocalDensity.current
    val provider = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val margin = with(density) { 12.dp.roundToPx() }
                val gap = with(density) { 6.dp.roundToPx() }
                val x = (anchorBounds.right - popupContentSize.width)
                    .coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
                var y = anchorBounds.bottom + gap
                if (y + popupContentSize.height > windowSize.height - margin) {
                    y = (anchorBounds.top - gap - popupContentSize.height).coerceAtLeast(margin)
                }
                return IntOffset(x, y)
            }
        }
    }
    val pushPx = with(density) { 16.dp.toPx() }
    Box(modifier) {
        Box(
            Modifier.size(38.dp).clip(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MoreHoriz, contentDescription = "播放页设置", tint = tint, modifier = Modifier.size(24.dp))
        }
        if (rendered) {
            Popup(
                popupPositionProvider = provider,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                // 非墨水屏：气泡始终使用深色液态玻璃（与播放页深色背景一致，白字清晰）；
                // 墨水屏版：保持高对比实色面板（不使用液态玻璃）。
                if (com.cloudy.music.EInk.enabled) {
                    Box(
                        Modifier.graphicsLayer {
                            val v = pop.value
                            scaleX = 0.80f + 0.20f * v
                            scaleY = 0.80f + 0.20f * v
                            alpha = (v * 1.5f).coerceIn(0f, 1f)
                            translationY = (1f - v).coerceAtLeast(0f) * pushPx
                            transformOrigin = TransformOrigin(1f, 0f)
                        }
                    ) { SettingsBubbleBody() }
                } else {
                    CompositionLocalProvider(LocalCloudyPalette provides DarkPalette) {
                        Box(
                            Modifier.graphicsLayer {
                                val v = pop.value
                                // 从右上角「⋯」位置弹出来：0.82 → 1，spring 过冲略大于 1 再回落
                                scaleX = 0.82f + 0.18f * v
                                scaleY = 0.82f + 0.18f * v
                                alpha = (v * 1.6f).coerceIn(0f, 1f)
                                translationY = (1f - v).coerceAtLeast(0f) * pushPx
                                transformOrigin = TransformOrigin(1f, 0f)
                            }
                        ) { SettingsBubbleBody() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBubbleBody() {
    val p = LocalCloudyPalette.current
    val shape = RoundedCornerShape(24.dp)
    val surface: Modifier = when {
        com.cloudy.music.EInk.enabled -> Modifier.clip(shape).background(p.pane).border(1.dp, p.hairline, shape)
        LiquidGlass.enabled -> Modifier
            .clip(shape)
            // 底部压一层深色半透底，保证星空等高亮背景上白字依旧清晰；上层是主力版静态液态玻璃（白霜 + 镜面边缘光 + 色散）
            .background(Color(0x7A0A0B10))
            .liquidGlass(corner = 24.dp, intensity = 1.22f, rim = 1.7.dp)
        else -> Modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xF21A1C24), Color(0xEC171922), Color(0xF220222B))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0x4DFFFFFF), Color(0x33FFFFFF))),
                shape,
            )
    }
    Column(Modifier.width(322.dp).then(surface).padding(horizontal = 16.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("播放页设置", 14, FontWeight.Bold, color = p.text)
            Spacer(Modifier.weight(1f))
            Label("Quick", 9, color = p.faint)
        }

        Spacer(Modifier.height(12.dp))
        Label("播放页背景", 12, FontWeight.SemiBold, color = p.text)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            options = BackdropStyle.entries.map { it.label },
            selected = UI.backdrop.ordinal,
            onSelect = { i ->
                UI.backdrop = BackdropStyle.entries[i]
                Prefs.putString("backdrop", UI.backdrop.name)
            },
            scrollable = true,
        )
        Spacer(Modifier.height(5.dp))
        Label(
            if (UI.backdrop == BackdropStyle.STATIC) "静态省电：不播放动态背景，纯色 + 当前封面取色"
            else "动态背景 · ${UI.backdrop.label}（与设置 → 外观与动效 → 播放页背景同步）",
            10, color = p.muted,
        )

        Spacer(Modifier.height(12.dp))
        Label("音质", 12, FontWeight.SemiBold, color = p.text)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            options = QualityLevel.entries.map { it.label },
            selected = UI.quality.ordinal,
            onSelect = { i ->
                UI.quality = QualityLevel.entries[i]
                Prefs.putString("quality", UI.quality.name)
            },
            scrollable = true,
        )
        Spacer(Modifier.height(5.dp))
        Label(
            if (UI.quality.ordinal >= QualityLevel.LOSSLESS.ordinal) "当前 ${UI.quality.label} · 无损以上为会员音质，下一首取流生效"
            else "当前 ${UI.quality.label} · 下一首取流生效",
            10, color = p.muted,
        )

        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.hairline))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("网易云热评", 12, FontWeight.SemiBold, color = p.text)
                Label("竖屏播放页显示热评，可查看全部", 10, color = p.muted)
            }
            SwitchBox(checked = UI.showHotComments, onChange = { on ->
                UI.showHotComments = on
                Prefs.putBool("show_comments", on)
            })
        }
        Spacer(Modifier.height(10.dp))
        Label("点封面看专辑 · 点歌手名看艺人主页", 10, color = p.muted)
    }
}

package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cloudy.music.CoverFlight
import com.cloudy.music.MotionLevel
import com.cloudy.music.UI
import kotlin.math.roundToInt

/**
 * 共享元素封面飞行层（Root 顶层）：
 *  · 打开专辑：封面从正在播放页（或车载大封面）的原位置 / 原尺寸，平滑飞到专辑页头部封面位置，
 *    飞行过程用 spring 缓动（带一点点落位回弹），圆角、阴影随高度变化；到达后专辑页内容再错峰浮现。
 *  · 关闭专辑：封面从专辑页头部飞回底部迷你播放器的封面缩略图（缩小的同时落位）。
 * 坐标直接用 boundsInRoot（px），因此竖屏 / 横屏 / 不同 UI 缩放倍率下都精确对齐。
 */
@Composable
fun CoverFlightOverlay(flight: CoverFlight, onDone: () -> Unit) {
    val target = flight.to
    val progress = remember(flight.token) { Animatable(0f) }
    var started by remember(flight.token) { mutableStateOf(false) }
    LaunchedEffect(flight.token, target) {
        if (target != null && !started) {
            started = true
            if (UI.motion == MotionLevel.OFF) {
                progress.snapTo(1f)
                onDone()
            } else {
                progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 300f))
                onDone()
            }
        }
    }
    if (target == null) return
    val density = LocalDensity.current
    val startW = with(density) { flight.from.width.toDp() }
    val startH = with(density) { flight.from.height.toDp() }
    val shadowMax = with(density) { 18.dp.toPx() }
    Box(
        Modifier
            .offset { IntOffset(flight.from.left.roundToInt(), flight.from.top.roundToInt()) }
            .size(startW, startH)
            .graphicsLayer {
                val p = progress.value
                val w = flight.from.width + (target.width - flight.from.width) * p
                val h = flight.from.height + (target.height - flight.from.height) * p
                scaleX = (w / flight.from.width).coerceAtLeast(0.01f)
                scaleY = (h / flight.from.height).coerceAtLeast(0.01f)
                translationX = (target.left - flight.from.left) * p
                translationY = (target.top - flight.from.top) * p
                transformOrigin = TransformOrigin(0f, 0f)
                shape = RoundedCornerShape(20.dp)
                clip = true
                // 飞行中途微微抬高（阴影变大），起落两端收敛
                val lift = (1f - kotlin.math.abs(p - 0.5f) * 2f).coerceIn(0f, 1f)
                shadowElevation = lift * shadowMax
            }
    ) {
        CoverImage(flight.url, startW, 0, ArtworkKind.ALBUM)
    }
}

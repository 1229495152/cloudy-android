package com.cloudy.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cloudy.music.BuildConfig
import com.cloudy.music.CarGeom
import com.cloudy.music.JellyCue
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.MiniGeom
import com.cloudy.music.Player
import com.cloudy.music.UI
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 主力版专属开关：兼容版 applicationId 不同，不启用这个动画。 */
private val JELLY_ENABLED = BuildConfig.APPLICATION_ID == "com.cloudy.music"

private data class JellyPose(
    val cx: Float,
    val cy: Float,
    val sx: Float,
    val sy: Float,
    val rot: Float,
    val alpha: Float,
)

/**
 * 主力版专属「果冻入仓」动画：
 * 点一首新歌后，先独立弹出一个液态玻璃小方块（带过冲 + 挤压回弹的果冻感），
 * 再飞进迷你播放器封面（车载/横屏完整播放页里飞向大封面），落位淡出后才真正切换新歌。
 * 动画全部在 layout/draw 阶段读取进度，不触发每帧重组。
 */
@Composable
fun JellyHost() {
    if (!JELLY_ENABLED) return
    // 车载模式下不显示果冻入仓动画（直接切歌）
    if (UI.carMode) return
    val cue = Player.jellyCue ?: return
    key(cue.seq) { JellyTile(cue) }
}

@Composable
private fun JellyTile(cue: JellyCue) {
    val p = LocalCloudyPalette.current
    val density = LocalDensity.current
    val wide = LocalWideLayout.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(cue.seq) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(840, easing = LinearEasing))
        // 方块融入迷你播放器之后才真正切歌（迷你条随之换成新歌封面）
        Player.commitPendingJelly(cue.seq)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tileDp = 96.dp
        val tilePx = with(density) { tileDp.toPx() }
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val popCenter = Offset(wPx * 0.5f, hPx * 0.42f)
        // 目标位置：车载 / 横屏完整播放页 → 大封面；普通界面 → 迷你播放器封面
        val carUi = UI.carMode || (wide && UI.nowPlayingOpen)
        val measured: Rect? = if (carUi) CarGeom.cover else MiniGeom.cover
        val fallbackCenter = if (wide) {
            Offset(with(density) { 129.dp.toPx() }, hPx - with(density) { 36.dp.toPx() })
        } else {
            Offset(with(density) { 45.dp.toPx() }, hPx - with(density) { 94.dp.toPx() })
        }
        val targetCenter = measured?.center ?: fallbackCenter
        val targetScale = (measured?.width ?: with(density) { 42.dp.toPx() }) / tilePx

        fun poseAt(v: Float): JellyPose {
            val popEnd = 0.34f
            val holdEnd = 0.44f
            // 1) 果冻弹出：backOut 过冲 + 挤压回弹（squash & stretch）
            val pp = (v / popEnd).coerceIn(0f, 1f)
            val c1 = 1.70158f
            val c3 = c1 + 1f
            val back = 1f + c3 * (pp - 1f) * (pp - 1f) * (pp - 1f) + c1 * (pp - 1f) * (pp - 1f)
            val wobble = if (pp < 1f) sin(pp * PI.toFloat() * 2.5f) * (1f - pp) * 0.24f else 0f
            // 2) 飞向目标：smoothstep 插值位置与缩放，最后 14% 淡出融入
            val q = ((v - holdEnd) / (1f - holdEnd)).coerceIn(0f, 1f)
            val e = q * q * (3f - 2f * q)
            val cx = popCenter.x + (targetCenter.x - popCenter.x) * e
            val cy = popCenter.y + (targetCenter.y - popCenter.y) * e
            val flyScale = 1f + (targetScale - 1f) * e
            val sx = flyScale * (1f + wobble)
            val sy = flyScale * (1f - wobble)
            val rot = wobble * 7f
            val alpha = 1f - ((q - 0.86f) / 0.14f).coerceIn(0f, 1f)
            return JellyPose(cx, cy, sx, sy, rot, alpha)
        }

        val shape = RoundedCornerShape(26.dp)
        // 高级液态玻璃（主力版且开关开启）或关闭后的经典渐变玻璃
        val tileSurface = if (LiquidGlass.enabled) {
            Modifier.liquidGlass(corner = 26.dp, intensity = 1.3f, rim = 1.6.dp)
        } else {
            Modifier.clip(shape).background(
                Brush.linearGradient(
                    colors = if (p.dark) listOf(
                        Color(0xF22B2D38), Color(0xD91B1D25), Color(0xF22D2F3A), Color(0xE621232C),
                    ) else listOf(
                        Color(0xF7FFFFFF), Color(0xE6EDEFF5), Color(0xF7FFFFFF), Color(0xEDF6F7FA),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(420f, 420f),
                )
            ).border(
                1.5.dp,
                Brush.linearGradient(
                    colors = if (p.dark) listOf(
                        Color(0xB3FFFFFF), Color(0x2EFFFFFF), Color(0x4DFFFFFF), Color(0x80FFFFFF),
                    ) else listOf(
                        Color(0xFFFFFFFF), Color(0x99FFFFFF), Color(0xCCFFFFFF), Color(0xE6FFFFFF),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(420f, 420f),
                ),
                shape,
            )
        }

        Box(
            Modifier
                .offset {
                    val st = poseAt(progress.value)
                    IntOffset(
                        (st.cx - tilePx / 2f).roundToInt(),
                        (st.cy - tilePx / 2f).roundToInt(),
                    )
                }
                .size(tileDp)
                .graphicsLayer {
                    val st = poseAt(progress.value)
                    scaleX = st.sx
                    scaleY = st.sy
                    rotationZ = st.rot
                    alpha = st.alpha
                }
                .shadow(
                    18.dp, shape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f),
                )
                .then(tileSurface)
                .padding(8.dp),
        ) {
            CoverImage(cue.track.cover, 80.dp, 18)
            // 顶部高光，做出液态玻璃的通透感
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).background(
                    Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)))
                )
            )
        }
    }
}

package com.cloudy.music.ui

import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.PlayMode

/** 播放模式对应的图标：顺序 / 列表循环 / 单曲循环 / 随机。 */
fun modeIcon(mode: PlayMode): ImageVector = when (mode) {
    PlayMode.ORDER -> Icons.Rounded.PlaylistPlay
    PlayMode.REPEAT_ALL -> Icons.Rounded.Repeat
    PlayMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
    PlayMode.SHUFFLE -> Icons.Rounded.Shuffle
}

/**
 * 按压姿态：按下去缩小、松手弹回（Cloudy 的 pressPose）。
 * 原值：圆按钮 0.88 / 胶囊 0.96 / 卡片 0.97 / 行 0.99。
 */
@Composable
fun rememberPressScale(interaction: MutableInteractionSource, pressedScale: Float): Float {
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 900f),
        label = "pressPose",
    )
    return s
}

@Composable
fun PressableCapsule(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val interaction = remember { MutableInteractionSource() }
    val s = rememberPressScale(interaction, 0.96f)
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = s; scaleY = s }
            .clip(RoundedCornerShape(Corners.capsule.dp))
            .background(palette.hover)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(PaddingValues(horizontal = 16.dp, vertical = 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun Label(
    text: String,
    size: Int = 13,
    weight: FontWeight = FontWeight.Normal,
    color: androidx.compose.ui.graphics.Color = LocalCloudyPalette.current.text,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text = text,
        fontSize = size.sp,
        fontWeight = weight,
        fontFamily = CloudySans,
        letterSpacing = letterSpacing,
        color = color,
        modifier = modifier,
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) androidx.compose.ui.text.style.TextOverflow.Clip else androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}

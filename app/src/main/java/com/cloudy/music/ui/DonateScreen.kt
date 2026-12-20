package com.cloudy.music.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.cloudy.music.Corners
import com.cloudy.music.R

/**
 * 打赏页（onDark，永远是深色）：
 *  · 背景是深紫→墨黑→暗红的柔和渐变，两团色晕慢慢游走（16s 一来一回）
 *  · 两张玻璃卡片：支付宝 / 微信支付，各自一张纯二维码
 *  · 横竖屏自适应：卡片大小跟着可用高度走
 */
@Composable
fun DonateScreen(onClose: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "donateGlow")
    val t by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "glowT",
    )

    Box(Modifier.fillMaxSize().background(Color(0xFF0C0B10))) {
        // 优雅渐变背景：斜向深紫→墨黑→暗红 + 两团缓慢游走的色晕
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF231523), Color(0xFF0D0B12), Color(0xFF1C1014)),
                    start = Offset(0f, 0f), end = Offset(size.width, size.height),
                )
            )
            val c1 = Offset(size.width * (0.18f + 0.2f * t), size.height * (0.2f + 0.12f * t))
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x66F45058), Color(0x22F45058), Color.Transparent),
                    center = c1, radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f, center = c1,
            )
            val c2 = Offset(size.width * (0.85f - 0.2f * t), size.height * (0.78f - 0.1f * t))
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x4D8E6CFF), Color(0x1A8E6CFF), Color.Transparent),
                    center = c2, radius = size.width * 0.7f,
                ),
                radius = size.width * 0.7f, center = c2,
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            // 卡片（含二维码）最大边长：横竖屏都跟着可用宽度/高度走（扣掉左右 24 padding 和 16 间距）
            val cardMax = min(min((w - 48.dp - 16.dp) / 2, h * 0.42f), 260.dp)

            val wideLayout = LocalWideLayout.current
            Column(
                Modifier.fillMaxSize()
                    .then(if (wideLayout) Modifier.statusBarsPadding() else Modifier)
                    .padding(top = if (wideLayout) 12.dp else 40.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown, null, tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { onClose() },
                    )
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Label("打赏作者", 22, FontWeight.Bold, Color.White, letterSpacing = (-0.4).sp)
                        Label("如果 Cloudy 安卓版让你听得开心，请白菜不是Cabbage 喝杯咖啡", 12, color = Color.White.copy(alpha = 0.6f))
                    }
                }

                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        DonateCard(
                            width = cardMax,
                            qrRes = R.drawable.qr_alipay,
                            title = "支付宝",
                            tint = Color(0xFF3C8CFF),
                        )
                        DonateCard(
                            width = cardMax,
                            qrRes = R.drawable.qr_wechat,
                            title = "微信支付",
                            tint = Color(0xFF2BBE6C),
                        )
                    }
                }

                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Label("感谢每一位愿意支持的人 · 一分一毫都是心意", 12, color = Color.White.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun DonateCard(width: androidx.compose.ui.unit.Dp, qrRes: Int, title: String, tint: Color) {
    Column(
        Modifier.width(width).clip(RoundedCornerShape(Corners.dialog.dp))
            .background(Color(0x14FFFFFF))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(Corners.pane.dp))
                .background(Color(0xFFFFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(qrRes),
                contentDescription = "$title 收款码",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(tint))
            Spacer(Modifier.width(6.dp))
            Label(title, 15, FontWeight.Bold, Color.White)
        }
        Label("扫一扫，任意金额", 11, color = Color.White.copy(alpha = 0.5f))
    }
}

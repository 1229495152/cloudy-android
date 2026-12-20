package com.cloudy.music.ui

import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Account
import com.cloudy.music.CloudySans
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.NetEase
import com.cloudy.music.Prefs
import com.cloudy.music.UI
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 扫码登录（照 Cloudy 的 loginDialog）：
 *  /api/login/qrcode/unikey → 二维码 https://music.163.com/login?codekey=KEY
 *  每 2s 轮询 /api/login/qrcode/client/login：800 过期 · 801 等待 · 802 已扫码待确认 · 803 成功
 *  成功后响应头 Set-Cookie 里拿 MUSIC_U → /api/nuser/account/get
 */
@Composable
fun LoginDialog(onClose: () -> Unit) {
    val p = LocalCloudyPalette.current
    val scope = rememberCoroutineScope()

    var unikey by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    var state by remember { mutableStateOf(0) }       // 0 loading, 800 expired, 801 waiting, 802 scanned, 803 ok
    var scanner by remember { mutableStateOf("") }
    var scannerAvatar by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var cookieMode by remember { mutableStateOf(false) }
    var cookieText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun startQr() {
        state = 0; error = null; qr = null
        try {
            val k = withContext(Dispatchers.IO) { NetEase.qrUnikey() }
            if (k.isBlank()) { error = "无法获取二维码，请检查网络"; return }
            unikey = k
            qr = withContext(Dispatchers.IO) { makeQrBitmap("https://music.163.com/login?codekey=$k") }
            state = 801
        } catch (e: Exception) { error = "无法获取二维码：${e.message}" }
    }

    suspend fun loginWithCookie(text: String) {
        busy = true; error = null
        try {
            val c = text.trim()
            val cookie = if (!c.contains("=")) "MUSIC_U=$c" else c
            NetEase.cookie = cookie
            val prof = withContext(Dispatchers.IO) { NetEase.accountGet() }
            if (prof == null) { error = "Cookie 无效或已过期"; NetEase.cookie = ""; return }
            Account.onLoggedIn(cookie, prof)
            withContext(Dispatchers.IO) { Account.refresh() }
            UI.loginDialogOpen = false
            onClose()
        } catch (e: Exception) { error = "登录失败：${e.message}" }
        busy = false
    }

    LaunchedEffect(Unit) { startQr() }

    // 轮询：只以 unikey 作为 key，避免 state 801→802 时重启协程打断 803 的确认
    LaunchedEffect(unikey) {
        if (unikey.isBlank()) return@LaunchedEffect
        while (isActive) {
            val st = state
            if (st == 800 || st == 803) break
            delay(1500)
            val r = withContext(Dispatchers.IO) {
                runCatching { NetEase.qrPoll(unikey) }
                    .onFailure { android.util.Log.w("CloudyLogin", "qrPoll failed: ${it.message}") }
                    .getOrNull()
            } ?: continue
            if (r.code == 801 && state != 801) state = 801
            when (r.code) {
                800 -> { state = 800; break }
                801 -> { /* 继续等待扫码 */ }
                802 -> { if (state != 802) { state = 802; scanner = r.nickname; scannerAvatar = r.avatar } }
                803 -> {
                    state = 803
                    val cookie = r.cookie
                    if (cookie.isNotBlank()) NetEase.cookie = cookie
                    val prof = withContext(Dispatchers.IO) {
                        runCatching { NetEase.accountGet() }.getOrNull()
                    }
                    if (prof != null) {
                        Account.onLoggedIn(cookie, prof)
                        withContext(Dispatchers.IO) { Account.refresh() }
                        delay(500)
                        UI.loginDialogOpen = false
                        onClose()
                    } else {
                        error = "登录确认成功，但没拿到登录凭证，请刷新后重试"
                    }
                    break
                }
            }
        }
    }

    val shape = RoundedCornerShape(Corners.dialog.dp)

    @Composable fun DialogTitle() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label(if (cookieMode) "Cookie 登录" else "扫码登录", 19, FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.Close, "关闭", tint = p.muted, modifier = Modifier.size(22.dp).clickable { UI.loginDialogOpen = false; onClose() })
        }
    }

    @Composable fun StatusLabel() {
        when {
            state == 803 -> Label("登录成功，欢迎回来 ${Account.profile?.nickname ?: ""}", 13, color = p.accent)
            state == 802 -> Label("扫描成功 · 请在手机上点确认登录 · ${scanner.ifBlank { "" }}", 13, color = p.accent)
            state == 800 -> Label("二维码已过期，请刷新", 13, color = p.muted)
            else -> Label("打开网易云音乐 App，扫一扫登录", 12, color = p.muted)
        }
    }

    @Composable fun QrBox(size: Dp) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(Corners.card.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            val img = qr
            if (img != null && state != 800) {
                Image(bitmap = img, contentDescription = "登录二维码", modifier = Modifier.size(size - 16.dp))
            } else {
                Label(if (state == 800) "点「刷新二维码」" else "生成二维码中…", 12, color = Color(0xFF666666))
            }
            if (state == 802 || state == 803) {
                Box(Modifier.fillMaxSize().background(Color(0xE6FFFFFF)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (scannerAvatar.isNotBlank()) CoverImage(scannerAvatar, 64.dp, 32)
                        Spacer(Modifier.height(6.dp))
                        Label(scanner.ifBlank { "已扫描" }, 14, FontWeight.SemiBold, Color(0xFF1D1D1F))
                    }
                }
            }
        }
    }

    @Composable fun QrActions() {
        if (error != null) Label(error!!, 12, color = Color(0xFFF45058))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state == 800) {
                PressableCapsule(onClick = { scope.launch { startQr() } }) { Label("刷新二维码", 12, FontWeight.SemiBold, p.accent) }
                Spacer(Modifier.width(10.dp))
            }
            Label("没有手机 App？使用 Cookie 登录", 12, color = p.muted, modifier = Modifier.clickable { cookieMode = true; error = null })
        }
        Spacer(Modifier.height(4.dp))
        Label("登录后，每日推荐与歌单将根据你的口味生成", 11, color = p.faint)
    }

    @Composable fun CookiePanel() {
        Spacer(Modifier.height(6.dp))
        Label("在浏览器登录 music.163.com，从开发者工具复制 Cookie 里的 MUSIC_U，粘贴到下面", 12, color = p.muted, maxLines = 4)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(Corners.card.dp)).background(p.hover).padding(10.dp)) {
            BasicTextField(
                value = cookieText, onValueChange = { cookieText = it },
                textStyle = TextStyle(color = p.text, fontSize = 12.sp, fontFamily = CloudySans), cursorBrush = SolidColor(p.accent),
                modifier = Modifier.fillMaxSize(),
            )
            if (cookieText.isEmpty()) Label("MUSIC_U=… 或整段 Cookie", 12, color = p.faint)
        }
        Spacer(Modifier.height(8.dp))
        if (error != null) Label(error!!, 12, color = Color(0xFFF45058))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("返回扫码登录", 12, color = p.muted, modifier = Modifier.clickable { cookieMode = false; error = null })
            Spacer(Modifier.weight(1f))
            PressableCapsule(onClick = { if (!busy) scope.launch { loginWithCookie(cookieText) } }) {
                Label(if (busy) "登录中…" else "登录", 13, FontWeight.SemiBold, p.accent)
            }
        }
        Spacer(Modifier.height(6.dp))
        Label("Cookie 等同于账号密码，不要发给任何人。只存在本机。", 10.5f.toInt(), color = p.faint, maxLines = 3)
    }

    // 横屏（含 1920×720 车机）高度很短：扫码模式改为「二维码在左、文案和按钮在右」的横向排版，
    // Cookie 模式加宽输入框，避免竖排弹窗被屏幕上下裁掉。
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable(enabled = true) { },
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth > maxHeight
        val pad = if (wide) 18.dp else 22.dp
        if (cookieMode) {
            Column(
                Modifier.width(if (wide) 520.dp else 330.dp).clip(shape).background(p.pane).padding(pad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DialogTitle()
                CookiePanel()
            }
        } else if (wide) {
            Row(
                Modifier.widthIn(max = 620.dp).fillMaxWidth(0.86f).clip(shape).background(p.pane).padding(pad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QrBox(168.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    DialogTitle()
                    Spacer(Modifier.height(8.dp))
                    StatusLabel()
                    Spacer(Modifier.height(10.dp))
                    QrActions()
                }
            }
        } else {
            Column(
                Modifier.width(330.dp).clip(shape).background(p.pane).padding(pad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DialogTitle()
                Spacer(Modifier.height(6.dp))
                StatusLabel()
                Spacer(Modifier.height(12.dp))
                QrBox(212.dp)
                Spacer(Modifier.height(10.dp))
                QrActions()
            }
        }
    }
}

/** 用 zxing core 生成二维码位图。 */
private fun makeQrBitmap(text: String, size: Int = 512): ImageBitmap? {
    return try {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val w = m.width; val h = m.height
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) px[y * w + x] = if (m.get(x, y)) AColor.BLACK else AColor.WHITE
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    } catch (e: Exception) { null }
}

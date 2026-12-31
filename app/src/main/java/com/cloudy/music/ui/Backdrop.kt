package com.cloudy.music.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.cloudy.music.BackdropStyle
import com.cloudy.music.MotionLevel
import com.cloudy.music.UI
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.ceil

/** 设备是否属于低性能车机/低内存机：低内存模式或总内存 ≤ 4GB。 */
private object DeviceTier {
    private var queried = false
    private var low = false

    fun isLowEnd(ctx: Context): Boolean {
        if (queried) return low
        queried = true
        low = try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (am.isLowRamDevice) true else {
                val mi = ActivityManager.MemoryInfo()
                am.getMemoryInfo(mi)
                mi.totalMem <= 4L * 1024 * 1024 * 1024
            }
        } catch (_: Exception) { false }
        return low
    }
}

/** 供其他组件做低端机降级：低内存模式或总内存 ≤ 4GB。 */
fun isLowEndDevice(ctx: Context): Boolean = DeviceTier.isLowEnd(ctx)

/**
 * 播放页背景：Cloudy 的「动态背景」着色器（internal/app/backdrop*.go）的安卓移植。
 * 原项目用 MyGo 的着色器方言写 GLSL；Shaders.kt 里是逐行翻译过来的 AGSL（Android RuntimeShader，API 33+）。
 *
 * 场景与 Cloudy 的 backdropScenes 一致：烟雾（默认，fog）、丝绸（silk）、光斑（bokeh）、
 * 极光（aurora）、星空（stars）、深海（deep）、波纹（ripple/pool）、月夜（moon）。
 * 每个场景都按封面色（tint）即时算出 Deep / A / B / C 四色，和原项目 sceneColors 一样。
 * 星空和极光还叠一层 starsOver（星星），波纹叠一层 poolOver（光网 + 水纹 + 叶子）。
 */
@Composable
fun Backdrop(style: BackdropStyle, tint: Color, playing: Boolean) {
    // 切换播放页背景（如 丝绸 ↔ 星空）：只做平滑的交叉淡入淡出（不做缩放/旋转/果冻），
    // 旧背景留在下面淡出、新背景在上面淡入，约 480ms；动效「关」时直接切换。
    if (UI.motion == MotionLevel.OFF) {
        BackdropLayer(style, tint, playing, Modifier)
        return
    }
    var displayed by remember { mutableStateOf(style) }
    var outgoing by remember { mutableStateOf<BackdropStyle?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(style) {
        if (style != displayed) {
            outgoing = displayed
            displayed = style
            fade.snapTo(0f)
            try {
                fade.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
            } finally {
                outgoing = null
                fade.snapTo(1f)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D)).clipToBounds()) {
        val old = outgoing
        if (old != null) {
            BackdropLayer(old, tint, playing, Modifier.graphicsLayer {
                alpha = 1f - (fade.value * 0.55f).coerceIn(0f, 1f)
            })
        }
        BackdropLayer(displayed, tint, playing, Modifier.graphicsLayer {
            alpha = fade.value.coerceIn(0f, 1f)
        })
    }
}

@Composable
private fun BackdropLayer(style: BackdropStyle, tint: Color, playing: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lowEnd = remember { DeviceTier.isLowEnd(ctx) }
    val motionOff = UI.motion == MotionLevel.OFF
    val useShader = style != BackdropStyle.STATIC && Build.VERSION.SDK_INT >= 33 && !motionOff

    // 动效「完整」模式：高端设备直接按屏幕原生刷新率（120Hz 屏就跑 120Hz）逐帧更新；
    // 精简/低端设备才做降频。暂停/动效关时不跑帧循环。
    val nativeRefresh = UI.motion == MotionLevel.FULL && !lowEnd
    val loopFps = if (lowEnd) 30 else 60
    var drift by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, useShader, nativeRefresh, loopFps) {
        if (!playing || !useShader) return@LaunchedEffect
        if (nativeRefresh) {
            // 每个 vsync 一帧，不设人为帧率上限，跟随屏幕刷新率
            var lastNs = 0L
            while (isActive) {
                androidx.compose.runtime.withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 0f else ((ns - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                    lastNs = ns
                    drift += dt
                }
            }
        } else {
            val intervalMs = (1000L / loopFps).coerceAtLeast(8L)
            val step = intervalMs / 1000f
            while (isActive) {
                delay(intervalMs)
                drift += step
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFF0B0B0D)).clipToBounds()) {
        if (!useShader) {
            StaticBackdrop(tint)
        } else {
            // 把 AGSL 画在一张小得多的离屏层里（长边约 480px；低端机 320px），再整体放大铺满。
            // 背景是抽象流体，低分辨率放大后肉眼几乎看不出差别，但片元数少 20~40 倍。
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val target = when {
                lowEnd -> 320f
                UI.motion == MotionLevel.LITE -> 360f
                else -> 480f
            }
            val factor = maxOf(1f, ceil(maxOf(wPx, hPx) / target))
            Box(
                Modifier.requiredSize(maxWidth / factor, maxHeight / factor)
                    .graphicsLayer {
                        scaleX = factor
                        scaleY = factor
                        transformOrigin = TransformOrigin(0f, 0f)
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
            ) {
                ShaderBackdrop(style, tint, drift)
            }
        }
    }
}

/** 静态：封面色的深底渐变（Cloudy 的 backdrop 静止版：上亮下深）。 */
@Composable
private fun StaticBackdrop(tint: Color) {
    val hs = SceneColors.hsvOf(tint)
    val deep = SceneColors.hsvColor(hs[0], hs[1] * 0.6f, 0.22f)
    val light = SceneColors.hsvColor(hs[0], hs[1] * 0.7f, 0.34f)
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(light.copy(alpha = 0.85f), deep, Color(0xFF0B0B0D)))
        )
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ShaderBackdrop(style: BackdropStyle, tint: Color, drift: Float) {
    val base = remember(style) {
        runCatching { RuntimeShader(Shaders.source(style)!!) }
            .onFailure { android.util.Log.e("CloudyShader", "compile ${style.name} failed", it) }
            .getOrNull()
    }
    val over = remember(style) {
        runCatching { Shaders.overSource(style)?.let { RuntimeShader(it) } }
            .onFailure { android.util.Log.e("CloudyShader", "compile over ${style.name} failed", it) }
            .getOrNull()
    }
    if (base == null) { StaticBackdrop(tint); return }
    val paint = remember { android.graphics.Paint() }
    val pal = remember(style, tint) { SceneColors.scene(style, tint) }

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            try {
                setSceneUniforms(base, style, pal, w, h, drift)
                paint.shader = base
                nc.drawRect(0f, 0f, w, h, paint)
                if (over != null) {
                    setSceneOverUniforms(over, style, pal, w, h, drift)
                    paint.shader = over
                    nc.drawRect(0f, 0f, w, h, paint)
                }
            } catch (e: Throwable) {
                android.util.Log.e("CloudyShader", "draw ${style.name} failed", e)
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun setSceneUniforms(sh: RuntimeShader, style: BackdropStyle, pal: SceneColors.Pal, w: Float, h: Float, drift: Float) {
    sh.setFloatUniform("Size", w, h)
    sh.setFloatUniform("Time", drift)
    sh.setFloatUniform("Bass", 0f)
    when (style) {
        BackdropStyle.FOG -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("Fog", pal.fog ?: pal.a)
        }
        BackdropStyle.SILK -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("C1", pal.silkC[0])
            sh.setFloatUniform("C2", pal.silkC[1])
            sh.setFloatUniform("C3", pal.silkC[2])
            sh.setFloatUniform("C4", pal.silkC[3])
            sh.setFloatUniform("High", 0f)
            sh.setFloatUniform("Pointer", 0f, 0f, 0f, 0f)
            sh.setFloatUniform("Pull", 0f, 0f)
        }
        BackdropStyle.BOKEH -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("A", pal.a)
            sh.setFloatUniform("B", pal.b)
            sh.setFloatUniform("C", pal.c)
            sh.setFloatUniform("Lights", bokehLights())
        }
        BackdropStyle.MOON -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("A", pal.a)
            sh.setFloatUniform("B", pal.b)
            sh.setFloatUniform("C", pal.c)
            sh.setFloatUniform("Drops", demoDrops(drift))
        }
        BackdropStyle.RIPPLE -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("A", pal.a)
            sh.setFloatUniform("B", pal.b)
            sh.setFloatUniform("C", pal.c)
            sh.setFloatUniform("Drops", demoDrops(drift))
            sh.setFloatUniform("Leaves", demoLeaves(drift))
        }
        else -> {
            sh.setFloatUniform("Deep", pal.deep)
            sh.setFloatUniform("A", pal.a)
            sh.setFloatUniform("B", pal.b)
            sh.setFloatUniform("C", pal.c)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun setSceneOverUniforms(sh: RuntimeShader, style: BackdropStyle, pal: SceneColors.Pal, w: Float, h: Float, drift: Float) {
    sh.setFloatUniform("Size", w, h)
    sh.setFloatUniform("Time", drift)
    sh.setFloatUniform("Bass", 0f)
    sh.setFloatUniform("C", pal.c)
    sh.setFloatUniform("Opacity", 1f)
    if (style == BackdropStyle.RIPPLE) {
        sh.setFloatUniform("Drops", demoDrops(drift))
        sh.setFloatUniform("Leaves", demoLeaves(drift))
    }
    if (style == BackdropStyle.STARS || style == BackdropStyle.AURORA || style == BackdropStyle.MOON) {
        sh.setFloatUniform("Dense", when (style) { BackdropStyle.AURORA -> 0.75f; else -> 1f })
        sh.setFloatUniform("Horizon", when (style) { BackdropStyle.AURORA -> 0.8f; BackdropStyle.MOON -> 0.27f; else -> 1.3f })
        sh.setFloatUniform("Shoot", if (style == BackdropStyle.STARS) 1f else 0f)
        if (style == BackdropStyle.MOON) sh.setFloatUniform("Moon", 0.6f, 0.215f, 0.028f, 0f)
        else sh.setFloatUniform("Moon", 0f, 0f, 0f, 0f)
    }
}

/** Cloudy bokehLights()：28 盏灯的哈希，在 CPU 上算好（GPU 上不同显卡会不一样，#470）。 */
private fun bokehLights(): FloatArray {
    fun hash1(n: Double): Float {
        val x = n * 1.37
        val y = 17.0 - n * 0.61
        val s = kotlin.math.sin(x * 127.1 + y * 311.7) * 43758.5453
        var f = s - kotlin.math.floor(s)
        if (f < 0) f += 1.0
        return f.toFloat()
    }
    val out = FloatArray(28 * 4)
    for (i in 0 until 28) {
        val n = i * 4.0
        out[i * 4] = hash1(n + 0.3)
        out[i * 4 + 1] = hash1(n + 1.1)
        out[i * 4 + 2] = hash1(n + 2.7)
        out[i * 4 + 3] = hash1(n + 3.9)
    }
    return out
}

/** Cloudy demoDrops：没在放歌时（或演示图里）让水面上落的雨点。 */
private fun demoDrops(drift: Float): FloatArray {
    val spots = arrayOf(
        floatArrayOf(0.3f, 0.26f), floatArrayOf(0.74f, 0.11f), floatArrayOf(0.52f, 0.78f),
        floatArrayOf(0.16f, 0.87f), floatArrayOf(0.86f, 0.57f), floatArrayOf(0.45f, 0.04f),
    )
    val out = FloatArray(8 * 4)
    for (i in spots.indices) {
        out[i * 4] = spots[i][0]
        out[i * 4 + 1] = spots[i][1]
        out[i * 4 + 2] = drift - 0.5f - 0.7f * i
        out[i * 4 + 3] = 1f - 0.08f * i
    }
    return out
}

/** Cloudy demoLeaves：平静水面上飘着的叶子。 */
private fun demoLeaves(drift: Float): FloatArray {
    val spots = arrayOf(
        floatArrayOf(0.2f, 0.26f, 0.6f, 0.048f), floatArrayOf(0.83f, 0.6f, 2.9f, 0.057f),
        floatArrayOf(0.46f, 0.86f, 5.2f, 0.066f), floatArrayOf(0.66f, 0.18f, 4.1f, 0.05f),
    )
    val out = FloatArray(6 * 4)
    for (i in spots.indices) {
        out[i * 4] = spots[i][0]
        out[i * 4 + 1] = spots[i][1]
        out[i * 4 + 2] = spots[i][2] + 0.3f * kotlin.math.sin(drift * 0.2f + i)
        out[i * 4 + 3] = spots[i][3]
    }
    return out
}

/** Cloudy 的调色数学：hsvColor / sceneColors / silkColors / poolColors 的 Kotlin 版。 */
object SceneColors {
    class Pal(
        val deep: FloatArray,
        val a: FloatArray,
        val b: FloatArray,
        val c: FloatArray,
        val fog: FloatArray? = null,
        val silkC: List<FloatArray> = emptyList(),
    )

    private fun normHue(h: Float): Float { var x = h % 360f; if (x < 0) x += 360f; return x }

    fun hsvColor(h: Float, s: Float, v: Float): Color =
        Color(android.graphics.Color.HSVToColor(floatArrayOf(normHue(h), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

    fun hsvOf(c: Color): FloatArray {
        val i = android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        val a = FloatArray(3); android.graphics.Color.colorToHSV(i, a); return a
    }

    private fun f4(c: Color) = floatArrayOf(c.red, c.green, c.blue, 1f)
    private fun turn(h: Float, d: Float) = normHue(h + d)
    private fun lum(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

    /** Cloudy sceneColors(sc, tint)：场景自己的配色；灰封面时灯更暗。 */
    fun scene(style: BackdropStyle, tint: Color): Pal {
        val hs = hsvOf(tint); val h = hs[0]; var s = hs[1]
        if (style == BackdropStyle.RIPPLE) {
            val p = poolColors(h, s); return Pal(f4(p[0]), f4(p[1]), f4(p[2]), f4(p[3]))
        }
        if (style == BackdropStyle.SILK) return silkColors(tint)
        if (style == BackdropStyle.FOG) {
            if (s > 0.12f) s = (s * 1.3f).coerceIn(0.6f, 0.85f)
            val deep = hsvColor(h, s, 0.30f)
            val fog = hsvColor(h, s * 0.6f, 0.72f)
            return Pal(f4(deep), f4(fog), f4(fog), f4(fog), fog = f4(fog))
        }
        if (s > 0.12f) s = (s * 1.3f).coerceIn(0.6f, 0.85f)
        var deep: Color; var a: Color; var b: Color; var c: Color
        when (style) {
            BackdropStyle.BOKEH -> {
                deep = hsvColor(h, s, 0.19f); a = hsvColor(h, s * 0.85f, 0.95f)
                b = hsvColor(turn(h, 14f), s * 0.6f, 0.95f); c = hsvColor(turn(h, -10f), s * 0.25f, 1f)
            }
            BackdropStyle.AURORA -> {
                deep = hsvColor(h, s * 0.9f, 0.12f); a = hsvColor(h, s, 0.95f)
                b = hsvColor(turn(h, 28f), s * 0.6f, 0.85f); c = hsvColor(h, s * 0.25f, 1f)
            }
            BackdropStyle.STARS -> {
                deep = hsvColor(h, s * 0.85f, 0.09f); a = hsvColor(h, s * 0.75f, 0.46f)
                b = hsvColor(h, s * 0.45f, 0.8f); c = hsvColor(h, s * 0.4f, 1f)
            }
            BackdropStyle.DEEP -> {
                deep = hsvColor(h, s, 0.16f); a = hsvColor(h, s, 0.75f)
                b = hsvColor(turn(h, -12f), s * 0.55f, 0.95f); c = hsvColor(h, s * 0.22f, 1f)
            }
            BackdropStyle.MOON -> {
                deep = hsvColor(h, s * 0.9f, 0.11f); a = hsvColor(h, s, 0.8f)
                b = hsvColor(turn(h, 18f), s * 0.6f, 0.9f); c = hsvColor(h, s * 0.2f, 1f)
            }
            else -> { deep = hsvColor(h, s, 0.2f); a = deep; b = deep; c = deep }
        }
        if (hs[1] <= 0.12f) {
            a = Color(a.red * 0.6f, a.green * 0.6f, a.blue * 0.6f)
            b = Color(b.red * 0.6f, b.green * 0.6f, b.blue * 0.6f)
            c = Color(c.red * 0.7f, c.green * 0.7f, c.blue * 0.7f)
        }
        return Pal(f4(deep), f4(a), f4(b), f4(c))
    }

    // ---- Cloudy backdrop_silk.go: silkColors / silkTone ----
    private val silkTones = floatArrayOf(0.12f, 0.26f, 0.35f, 0.45f, 0.74f)

    private fun silkTone(c: Color, lumTarget: Float): Color {
        val hs = hsvOf(c); val h = hs[0]; var s = hs[1]
        s = if (s > 0.12f) (s * 1.15f).coerceIn(0.3f, 0.8f) else 0f
        val col = hsvColor(h, s, 1f)
        val k = lumTarget / maxOf(0.2126f * col.red + 0.7152f * col.green + 0.0722f * col.blue, 1e-3f)
        return Color((col.red * k).coerceAtMost(1f), (col.green * k).coerceAtMost(1f), (col.blue * k).coerceAtMost(1f))
    }

    private fun mixTo(c: Color, t: Color, k: Float) =
        Color(c.red + (t.red - c.red) * k, c.green + (t.green - c.green) * k, c.blue + (t.blue - c.blue) * k)

    private fun silkColors(tint: Color): Pal {
        val hs = hsvOf(tint); val gh = hs[0]; val gs = hs[1]
        // coverColors(tint, pal=无, 4)：从 tint 转出 3 个颜色
        val turns = floatArrayOf(28f, -32f, 16f)
        val more = ArrayList<Color>(4); more.add(tint)
        for (i in 0 until 3) {
            val src = more[0]
            val sh = hsvOf(src)
            more.add(hsvColor(turn(sh[0], turns[i]), sh[1], sh[2]))
        }
        var lightest = 0
        for (i in 0 until 4) if (lum(more[i]) > lum(more[lightest])) lightest = i
        val deep = silkTone(hsvColor(gh, minOf(gs, 0.75f), 1f), silkTones[0])
        val cs = arrayOfNulls<Color>(4)
        for (i in 0 until 3) cs[i] = silkTone(more[i], silkTones[i + 1])
        cs[3] = silkTone(mixTo(more[lightest], Color.White, 0.35f), silkTones[4])
        return Pal(f4(deep), f4(cs[0]!!), f4(cs[1]!!), f4(cs[2]!!), silkC = listOf(f4(cs[0]!!), f4(cs[1]!!), f4(cs[2]!!), f4(cs[3]!!)))
    }

    // ---- Cloudy backdrop_pool.go: poolColors ----
    private fun poolColors(h0: Float, s: Float): Array<Color> {
        var h = h0
        val sat = if (s <= 0.12f) 0f else 0.8f - 0.36f * maxOf(0f, kotlin.math.cos(h * Math.PI.toFloat() / 180f))
        h = turn(h, 38f * kotlin.math.exp(-(h - 55f) * (h - 55f) / (28f * 28f)))
        fun tone(turnBy: Float, k: Float, lumTarget: Float): Color {
            val col = hsvColor(turn(h, turnBy), sat * k, 1f)
            val scale = lumTarget / (0.2126f * col.red + 0.7152f * col.green + 0.0722f * col.blue)
            return Color((col.red * scale).coerceAtMost(1f), (col.green * scale).coerceAtMost(1f), (col.blue * scale).coerceAtMost(1f))
        }
        return arrayOf(tone(0f, 1f, 0.41f), tone(-3f, 0.92f, 0.49f), tone(-6f, 0.8f, 0.58f), hsvColor(h, 0.06f, 1f))
    }
}

package com.cloudy.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** 迷你播放条在根布局里的位置，展开播放页时做共享元素位移用。 */
object MiniGeom {
    var bar by mutableStateOf<Rect?>(null)
    var cover by mutableStateOf<Rect?>(null)
    var title by mutableStateOf<Rect?>(null)
    var lyric by mutableStateOf<Rect?>(null)
    var play by mutableStateOf<Rect?>(null)
}

enum class RootTab { HOME, FM, MINE }

/** 横屏歌单条里的常驻私人FM（可勾选是否显示）。 */
const val CAR_FM_LIST_ID = -6L

/** 播放页背景（Cloudy 的 backdrop 场景 backdropScenes，顺序与原名照搬）。 */
enum class BackdropStyle(val label: String) {
    STATIC("静态"),
    FOG("烟雾"),
    SILK("丝绸"),
    BOKEH("光斑"),
    AURORA("极光"),
    STARS("星空"),
    DEEP("深海"),
    RIPPLE("波纹"),
    MOON("月夜"),
}

/** 播放模式：顺序播放 → 列表循环 → 单曲循环 → 随机播放。 */
enum class PlayMode(val label: String) {
    ORDER("顺序"),
    REPEAT_ALL("循环"),
    REPEAT_ONE("单曲"),
    SHUFFLE("随机"),
}

/** 音质档位（Cloudy settings.Quality：standard / higher / exhigh / lossless / hires / jymaster）。 */
enum class QualityLevel(val label: String, val level: String) {
    STANDARD("标准", "standard"),
    HIGHER("较高", "higher"),
    EXHIGH("极高", "exhigh"),
    LOSSLESS("无损", "lossless"),
    HIRES("Hi-Res", "hires"),
    JYMASTER("超清母带", "jymaster"),
}

/** 点歌单/我喜欢时开的全屏曲目列表。-1 = 我喜欢的音乐。 */
data class PlaylistRef(val id: Long, val name: String)

/** 整个 App 的轻量状态（单进程单窗口，不引 ViewModel）。 */
object UI {
    var tab by mutableStateOf(RootTab.HOME)
    /** 设置二级页（从「我的」右上角齿轮进入）。 */
    var settingsOpen by mutableStateOf(false)
    /** 竖屏播放页。 */
    var nowPlayingOpen by mutableStateOf(false)
    /** 竖屏播放页展开动画已结束、完全盖住底层页面（此时可跳过底层页面绘制省 GPU）。 */
    var npSettled by mutableStateOf(false)
    var donateOpen by mutableStateOf(false)
    var dark by mutableStateOf(true)
    /** 申请屏幕最高刷新率（国产 ROM 默认可能锁 60Hz）。 */
    var highRefresh by mutableStateOf(true)
    /** 全面屏沉浸：横屏车载模式与播放页隐藏状态栏/手势小白条。 */
    var immersive by mutableStateOf(true)
    var motion by mutableStateOf(MotionLevel.FULL)
    var backdrop by mutableStateOf(BackdropStyle.SILK)
    var quality by mutableStateOf(QualityLevel.EXHIGH)
    var desktopLyric by mutableStateOf(false)
    var playlistOpen by mutableStateOf<PlaylistRef?>(null)
    var loginDialogOpen by mutableStateOf(false)
    /** 竖屏播放页是否显示网易云热评（设置里可关）。 */
    var showHotComments by mutableStateOf(true)
    /** 全部评论二级页。 */
    var commentsOpen by mutableStateOf(false)
    /** 横屏歌单栏只显示勾选的歌单；空集合 = 显示全部。 */
    var carPlaylistIds by mutableStateOf<Set<Long>>(emptySet())
    /** 横屏常驻「私人FM」歌单是否显示（独立于歌单勾选，默认显示）。 */
    var carFmShow by mutableStateOf(true)
    /** 横屏歌单栏挑选页。 */
    var carPlaylistPickerOpen by mutableStateOf(false)
    /** 当前是否处于车载模式（首页右上角按钮手动进入，或横屏自动开关触发）。 */
    var carMode by mutableStateOf(false)
    /** 设置：横屏自动打开车载模式（默认关闭，关闭时需从首页按钮手动进入）。 */
    var landscapeAutoCar by mutableStateOf(false)
    /** 设置：高级液态玻璃（主力版专属；默认开启，关闭后使用经典渐变玻璃）。 */
    var liquidGlass by mutableStateOf(true)
    /** 设置：界面大小。1f = 标准；全局倍率再乘各页面自己的倍率。 */
    var uiScale by mutableStateOf(1f)
    var uiScaleHome by mutableStateOf(1f)
    var uiScaleFm by mutableStateOf(1f)
    var uiScaleMine by mutableStateOf(1f)
    var uiScalePlayer by mutableStateOf(1f)
    var uiScaleSettings by mutableStateOf(1f)
    /** 墨水屏版：封面图像算法 0 关闭 / 1 灰度增强 / 2 灰度抖动（Floyd–Steinberg，16 级灰度，默认）。 */
    var einkCoverAlgo by mutableStateOf(2)
    /** 本次车载模式是否由「横屏自动打开」触发：转回竖屏 / 关掉开关时自动退出，手动退出不重入。 */
    var carAutoEntered by mutableStateOf(false)
    /** 横竖屏切换过渡中：暂时停掉动态背景刷新，把 GPU 留给过渡动画。 */
    var orientationAnimating by mutableStateOf(false)

    /** 首页搜索抽屉。 */
    var searchOpen by mutableStateOf(false)

    /** 主题换色圆形扩散的起点（根坐标），null 表示不在扩散中。 */
    var revealOrigin by mutableStateOf<Offset?>(null)
    var revealToDark by mutableStateOf<Boolean?>(null)
}

/** 车载/横屏完整播放页里大封面的位置，点新歌的果冻方块飞向它。 */
object CarGeom {
    var cover by mutableStateOf<Rect?>(null)
}

/** 主力版专属：点新歌后先弹出一个液态玻璃小方块（果冻质感）飞入迷你播放器，落位后才真正切歌。 */
data class JellyCue(
    val queue: List<Track>, val index: Int, val track: Track, val seq: Long,
    /** 私人FM / 心动模式的接口 mode；普通歌曲为 null。 */
    val fmMode: String? = null,
)

/** 热评缓存：横竖屏来回切时不再重新拉取/闪空，头像也能从封面内存缓存直接命中。 */
object CommentCache {
    var songId: Long = -1L
    var comments: List<HotComment> = emptyList()
    var loaded: Boolean = false
}

/** 首页搜索的状态（历史 / 热搜 / 猜你喜欢 / 结果）。 */
object SearchState {
    var query by mutableStateOf("")
    var submitted by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var results by mutableStateOf<List<Track>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var history by mutableStateOf<List<String>>(emptyList())
    var hots by mutableStateOf<List<String>>(emptyList())
    var picks by mutableStateOf<List<PickPlaylist>>(emptyList())
    var loadedExtras by mutableStateOf(false)
}

data class PickPlaylist(val id: Long, val name: String, val cover: String, val playCount: Long)

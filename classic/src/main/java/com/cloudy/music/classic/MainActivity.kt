package com.cloudy.music.classic

// [Cloudy Fingerprint] CLOUDY-FP-2026-38e4367c15877ad5-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.cloudy.music.Account
import com.cloudy.music.AndroidTls12
import com.cloudy.music.LyricDoc
import com.cloudy.music.NetEase
import com.cloudy.music.Prefs
import com.cloudy.music.Track
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Cloudy 经典版：Android 4.4+ 的轻量界面（原生 View，无 Compose、无着色器）。
 * 保留：每日推荐、搜索、播放/暂停/切歌/进度/随机模式、在线歌词、Cookie 登录。
 * 去掉：动态背景、液态玻璃、桌面歌词、私人FM、评论、横屏车载。
 */
class MainActivity : Activity() {

    private lateinit var tfRegular: Typeface
    private lateinit var tfBold: Typeface
    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(3)
    private val coverCache = LruCache<String, Bitmap>(64)

    private val bgTop = 0xFF0B0D17.toInt()
    private val bgBottom = 0xFF1B1439.toInt()
    private val ACCENT = 0xFF7CE0FF.toInt()
    private val TEXT = 0xFFF4F6FB.toInt()
    private val MUTED = 0xFFA6ACC2.toInt()
    private val DIM = 0xFF6E7592.toInt()

    // home
    private lateinit var homeRoot: FrameLayout
    private lateinit var searchInput: EditText
    private lateinit var sectionLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var listView: ListView
    private val tracks = ArrayList<Track>()
    private lateinit var adapter: TrackAdapter
    private lateinit var miniBar: LinearLayout
    private lateinit var miniCover: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniToggle: TextView

    // player
    private lateinit var playerRoot: FrameLayout
    private lateinit var pCover: ImageView
    private lateinit var pTitle: TextView
    private lateinit var pArtist: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var posLabel: TextView
    private lateinit var durLabel: TextView
    private lateinit var btnPlay: TextView
    private lateinit var btnMode: TextView
    private lateinit var lyricsTv: TextView

    private var dragging = false
    private var miniShownId = -1L
    private var playerShownId = -1L
    private var lastLyricDoc: LyricDoc? = null
    private var lastLyricIdx = -2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tfRegular = Typeface.createFromAsset(assets, "fonts/NotoSansSC-Regular.otf")
        tfBold = Typeface.createFromAsset(assets, "fonts/NotoSansSC-Bold.otf")
        Prefs.init(this)
        NetEase.cookie = Prefs.getString("cookie")
        LegacyPlayer.init(applicationContext)

        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = bgTop
            window.navigationBarColor = bgTop
        }

        val root = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bgTop, bgBottom))
        }
        setContentView(root)
        buildHome(root)
        buildPlayer(root)

        LegacyPlayer.onState = { updateUi() }
        LegacyPlayer.onError = { msg -> ui.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } }

        updateUi()
        loadRecommend()
        refreshAccount()
    }

    override fun onDestroy() {
        LegacyPlayer.onState = null
        LegacyPlayer.onError = null
        LegacyPlayer.release()
        io.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::playerRoot.isInitialized && playerRoot.visibility == View.VISIBLE) {
            showHome()
        } else {
            super.onBackPressed()
        }
    }

    // ------------------------------------------------------------ 小工具

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun sp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v.toFloat(), resources.displayMetrics).toInt()

    private fun card(radiusDp: Int, fill: Int = 0x16FFFFFF, stroke: Int = 0x24FFFFFF): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }
    }

    private fun tv(text: String, size: Int, color: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            typeface = if (bold) tfBold else tfRegular
        }
    }

    private fun LinearLayout.LayoutParams.margins(l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): LinearLayout.LayoutParams {
        setMargins(dp(l), dp(t), dp(r), dp(b))
        return this
    }

    private fun chip(text: String, size: Int, color: Int, fill: Int, stroke: Int, onClick: (() -> Unit)? = null): TextView {
        return tv(text, size, color, true).apply {
            background = card(size + 8, fill, stroke)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            gravity = Gravity.CENTER
            if (onClick != null) setOnClickListener { onClick() }
        }
    }

    // ------------------------------------------------------------ 首页

    private fun buildHome(root: FrameLayout) {
        homeRoot = FrameLayout(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(tv("Cloudy", 26, TEXT, true))
        val chipTag = tv(" 经典版 ", 11, ACCENT, true).apply {
            background = card(20, 0x1A7CE0FF, 0x337CE0FF)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        header.addView(chipTag, LinearLayout.LayoutParams(-2, -2).margins(8, 0, 0, 0))
        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(chip("设置", 13, ACCENT, 0x167CE0FF, 0x337CE0FF) { showSettings() })
        col.addView(header, LinearLayout.LayoutParams(-1, -2))

        col.addView(tv("每日推荐 · 为你挑选的新歌", 12, MUTED), LinearLayout.LayoutParams(-1, -2).margins(0, 2, 0, 0))

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        searchInput = EditText(this).apply {
            hint = "搜索歌曲、歌手"
            setTextColor(TEXT)
            setHintTextColor(DIM)
            textSize = 14f
            typeface = tfRegular
            isSingleLine = true
            background = card(14, 0x33000000, 0x26FFFFFF)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) { doSearch(); true } else false
            }
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, -2, 1f))
        searchRow.addView(chip("搜索", 13, ACCENT, 0x1F7CE0FF, 0x337CE0FF) { doSearch() },
            LinearLayout.LayoutParams(-2, -2).margins(8, 0, 0, 0))
        col.addView(searchRow, LinearLayout.LayoutParams(-1, -2).margins(0, 12, 0, 0))

        val labelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionLabel = tv("推荐歌曲", 14, TEXT, true)
        labelRow.addView(sectionLabel, LinearLayout.LayoutParams(0, -2, 1f))
        countLabel = tv("", 11, DIM)
        labelRow.addView(countLabel)
        col.addView(labelRow, LinearLayout.LayoutParams(-1, -2).margins(2, 14, 2, 4))

        adapter = TrackAdapter()
        listView = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = null
            dividerHeight = 0
            selector = ColorDrawable(Color.TRANSPARENT)
            setCacheColorHint(Color.TRANSPARENT)
            isScrollbarFadingEnabled = true
        }
        col.addView(listView, LinearLayout.LayoutParams(-1, 0, 1f).margins(0, 2, 0, 0))

        buildMiniBar()
        col.addView(miniBar, LinearLayout.LayoutParams(-1, -2).margins(0, 6, 0, 4))

        homeRoot.addView(col, FrameLayout.LayoutParams(-1, -1))
        root.addView(homeRoot, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildMiniBar() {
        miniBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = card(18, 0x33FFFFFF, 0x33FFFFFF)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            visibility = View.GONE
            setOnClickListener { showPlayer() }
        }
        miniCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = card(10, 0x22000000, 0)
        }
        miniBar.addView(miniCover, LinearLayout.LayoutParams(dp(44), dp(44)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        miniTitle = tv("", 14, TEXT, true).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        miniArtist = tv("", 11, MUTED).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        texts.addView(miniTitle)
        texts.addView(miniArtist)
        miniBar.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).margins(10, 0, 8, 0))
        miniToggle = chip("播放", 12, ACCENT, 0x1F7CE0FF, 0x337CE0FF) { LegacyPlayer.toggle() }
        miniBar.addView(miniToggle)
    }

    private fun doSearch() {
        val q = searchInput.text?.toString()?.trim() ?: ""
        if (q.isEmpty()) {
            loadRecommend()
            return
        }
        sectionLabel.text = "搜索：$q"
        io.execute {
            val r = runCatching { NetEase.search(q, 30) }.getOrElse { emptyList() }
            ui.post {
                tracks.clear()
                tracks.addAll(r)
                adapter.notifyDataSetChanged()
                countLabel.text = "${r.size} 首"
                if (r.isEmpty()) Toast.makeText(this, "没有找到相关歌曲", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadRecommend() {
        sectionLabel.text = "每日推荐"
        io.execute {
            val r = runCatching { NetEase.newsong(30) }.getOrElse { emptyList() }
            ui.post {
                tracks.clear()
                tracks.addAll(r)
                adapter.notifyDataSetChanged()
                countLabel.text = "${r.size} 首"
                if (r.isEmpty()) Toast.makeText(this, "加载推荐失败，请检查网络", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun playTrack(pos: Int) {
        if (pos !in tracks.indices) return
        LegacyPlayer.setQueue(tracks.toList(), pos)
        showPlayer()
    }

    // ------------------------------------------------------------ 列表适配器

    private inner class TrackAdapter : BaseAdapter() {
        override fun getCount(): Int = tracks.size
        override fun getItem(position: Int): Any = tracks[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val t = tracks[position]
            val wrapper = FrameLayout(this@MainActivity)
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = card(16, 0x14FFFFFF, 0x22FFFFFF)
                setPadding(dp(10), dp(8), dp(12), dp(8))
                setOnClickListener { playTrack(position) }
            }
            val cover = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = card(10, 0x22000000, 0)
            }
            row.addView(cover, LinearLayout.LayoutParams(dp(46), dp(46)))
            loadCover(t.cover, cover, dp(46))
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            val name = tv(t.name, 14, TEXT, true).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            val artist = tv(t.artists, 11, MUTED).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            col.addView(name)
            col.addView(artist)
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).margins(10, 0, 8, 0))
            val dur = tv(fmt(t.durationMs), 11, DIM)
            row.addView(dur)
            wrapper.addView(row, FrameLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            return wrapper
        }
    }

    // ------------------------------------------------------------ 播放页

    private fun buildPlayer(root: FrameLayout) {
        playerRoot = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bgTop, bgBottom))
            visibility = View.GONE
            isClickable = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(14))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(tv("‹ 返回", 15, ACCENT, true).apply {
            setPadding(dp(4), dp(8), dp(12), dp(8))
            setOnClickListener { showHome() }
        })
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(tv("正在播放 · 经典版", 12, DIM))
        col.addView(top, LinearLayout.LayoutParams(-1, -2))

        val coverWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val coverSize = minOf(dp(230), resources.displayMetrics.widthPixels - dp(90), resources.displayMetrics.heightPixels - dp(400)).coerceAtLeast(dp(120))
        pCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = card(22, 0x22000000, 0x22FFFFFF)
        }
        coverWrap.addView(pCover, LinearLayout.LayoutParams(coverSize, coverSize))
        col.addView(coverWrap, LinearLayout.LayoutParams(-1, -2).margins(0, 10, 0, 0))

        pTitle = tv("", 22, TEXT, true).apply {
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        col.addView(pTitle, LinearLayout.LayoutParams(-1, -2).margins(0, 12, 0, 2))
        pArtist = tv("", 13, MUTED).apply {
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        col.addView(pArtist, LinearLayout.LayoutParams(-1, -2))

        seekBar = SeekBar(this).apply {
            max = 1000
            setPadding(0, 0, 0, 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val d = maxOf(LegacyPlayer.durationMs, LegacyPlayer.current?.durationMs ?: 0L)
                        posLabel.text = fmt(d * progress / 1000L)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) { dragging = true }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    dragging = false
                    val d = maxOf(LegacyPlayer.durationMs, LegacyPlayer.current?.durationMs ?: 0L)
                    LegacyPlayer.seekTo(d * (seekBar?.progress ?: 0) / 1000L)
                }
            })
        }
        col.addView(seekBar, LinearLayout.LayoutParams(-1, -2).margins(0, 8, 0, 0))

        val times = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        posLabel = tv("0:00", 11, DIM)
        durLabel = tv("0:00", 11, DIM)
        times.addView(posLabel, LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(durLabel)
        col.addView(times, LinearLayout.LayoutParams(-1, -2))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        btnMode = chip("模式：顺序", 11, ACCENT, 0x167CE0FF, 0x337CE0FF) { LegacyPlayer.cycleMode() }
        controls.addView(btnMode, LinearLayout.LayoutParams(-2, -2).margins(0, 0, 8, 0))
        controls.addView(chip("上一首", 12, TEXT, 0x1AFFFFFF, 0x2EFFFFFF) { LegacyPlayer.prev() },
            LinearLayout.LayoutParams(-2, -2).margins(0, 0, 8, 0))
        btnPlay = chip("播放", 15, ACCENT, 0x247CE0FF, 0x557CE0FF) { LegacyPlayer.toggle() }
        controls.addView(btnPlay, LinearLayout.LayoutParams(-2, -2).margins(0, 0, 8, 0))
        controls.addView(chip("下一首", 12, TEXT, 0x1AFFFFFF, 0x2EFFFFFF) { LegacyPlayer.next() })
        col.addView(controls, LinearLayout.LayoutParams(-1, -2).margins(0, 6, 0, 10))

        lyricsTv = tv("纯音乐 / 暂无歌词", 15, MUTED).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(8).toFloat(), 1.0f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            minHeight = dp(150)
        }
        col.addView(lyricsTv, LinearLayout.LayoutParams(-1, -2).margins(0, 4, 0, 8))

        val scroller = android.widget.ScrollView(this).apply {
            isFillViewport = true
            addView(col, android.widget.FrameLayout.LayoutParams(-1, -2))
            isVerticalScrollBarEnabled = false
        }
        playerRoot.addView(scroller, FrameLayout.LayoutParams(-1, -1))
        root.addView(playerRoot, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showPlayer() {
        if (LegacyPlayer.current == null) {
            Toast.makeText(this, "还没有正在播放的歌曲", Toast.LENGTH_SHORT).show()
            return
        }
        playerRoot.visibility = View.VISIBLE
        updateUi()
    }

    private fun showHome() {
        playerRoot.visibility = View.GONE
        updateUi()
    }

    // ------------------------------------------------------------ 状态刷新

    private fun updateUi() {
        val t = LegacyPlayer.current
        if (!::miniBar.isInitialized) return
        if (t == null) {
            miniBar.visibility = View.GONE
        } else {
            miniBar.visibility = View.VISIBLE
            if (miniShownId != t.id) {
                miniShownId = t.id
                miniTitle.text = t.name
                miniArtist.text = t.artists
                loadCover(t.cover, miniCover, dp(44))
            }
            miniToggle.text = if (LegacyPlayer.playing) "暂停" else "播放"
        }
        if (::playerRoot.isInitialized && playerRoot.visibility == View.VISIBLE && t != null) {
            if (playerShownId != t.id) {
                playerShownId = t.id
                pTitle.text = t.name
                pArtist.text = t.artists
                loadCover(t.cover, pCover, dp(230))
                lastLyricDoc = null
                lastLyricIdx = -2
            }
            btnPlay.text = if (LegacyPlayer.playing) "暂停" else "播放"
            btnMode.text = "模式：${LegacyPlayer.mode.label}"
            val d = maxOf(LegacyPlayer.durationMs, t.durationMs)
            durLabel.text = fmt(d)
            if (!dragging) {
                posLabel.text = fmt(LegacyPlayer.positionMs)
                val frac = if (d > 0) (LegacyPlayer.positionMs.toFloat() / d).coerceIn(0f, 1f) else 0f
                seekBar.progress = (frac * 1000).toInt()
            }
            updateLyrics()
        }
    }

    private fun updateLyrics() {
        val doc = LegacyPlayer.lyric
        val lines = doc?.lines ?: emptyList()
        val idx = if (lines.isEmpty()) -1 else doc!!.indexAt(LegacyPlayer.positionMs)
        if (doc === lastLyricDoc && idx == lastLyricIdx) return
        lastLyricDoc = doc
        lastLyricIdx = idx
        if (lines.isEmpty()) {
            lyricsTv.text = if (doc == null) "歌词加载中…" else "暂无歌词"
            return
        }
        val cur = if (idx < 0) 0 else idx.coerceAtMost(lines.lastIndex)
        val sb = SpannableStringBuilder()
        fun add(i: Int, size: Int, color: Int, bold: Boolean) {
            if (i !in lines.indices) return
            val start = sb.length
            sb.append(lines[i].text)
            sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(AbsoluteSizeSpan(sp(size)), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n")
        }
        add(cur - 1, 14, DIM, false)
        add(cur, 20, TEXT, true)
        add(cur + 1, 14, MUTED, false)
        lyricsTv.text = sb
    }

    private fun fmt(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    // ------------------------------------------------------------ 封面加载

    private fun loadCover(raw: String, target: ImageView, reqPx: Int) {
        val cached = coverCache.get(raw)
        if (cached != null) {
            target.tag = raw
            target.setImageBitmap(cached)
            return
        }
        target.tag = raw
        target.setImageDrawable(null)
        if (raw.isBlank()) return
        io.execute {
            val bmp = downloadBitmap(raw, reqPx)
            if (bmp != null) {
                ui.post {
                    coverCache.put(raw, bmp)
                    @Suppress("UNCHECKED_CAST")
                    if ((target.tag as? String) == raw) target.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun downloadBitmap(raw: String, reqPx: Int): Bitmap? {
        var urlStr = raw
        if (Build.VERSION.SDK_INT < 21) urlStr = urlStr.replace("https://", "http://")
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                AndroidTls12.enable(this)
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 4.4) AppleWebKit/537.36")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= reqPx) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    // ------------------------------------------------------------ 设置 / 登录

    private fun refreshAccount() {
        val c = NetEase.cookie
        if (c.isBlank()) { Account.profile = null; return }
        io.execute {
            val p = runCatching { NetEase.accountGet() }.getOrNull()
            ui.post {
                Account.profile = p
                if (p == null) {
                    // cookie 失效时保留，避免误清；等下次保存
                }
            }
        }
    }

    private fun showSettings() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(4))
        }
        val prof = Account.profile
        val status = tv(
            if (prof != null) "已登录：${prof.nickname}" else if (NetEase.cookie.isNotBlank()) "Cookie 已保存，正在校验…" else "未登录（匿名只能播放标准音质）",
            14, if (prof != null) ACCENT else MUTED, true,
        )
        container.addView(status)
        container.addView(tv("在浏览器打开 music.163.com 登录后，把 Cookie 粘贴到下面（含 MUSIC_U=），保存即可解锁会员音质。", 12, MUTED),
            LinearLayout.LayoutParams(-1, -2).margins(0, 6, 0, 4))
        val input = EditText(this).apply {
            setText(NetEase.cookie)
            hint = "MUSIC_U=...; __csrf=..."
            setHintTextColor(DIM)
            setTextColor(TEXT)
            textSize = 12f
            typeface = tfRegular
            background = card(12, 0x33000000, 0x26FFFFFF)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            maxLines = 5
        }
        container.addView(input, LinearLayout.LayoutParams(-1, -2).margins(0, 6, 0, 4))
        container.addView(
            tv("Cloudy 经典版 1.0 · Android 4.4+\n保留：每日推荐 / 搜索 / 播放控制 / 逐行歌词 / Cookie 登录\n不含：动态背景 / 液态玻璃 / 桌面歌词 / 私人FM / 评论",
                11, DIM),
            LinearLayout.LayoutParams(-1, -2).margins(0, 8, 0, 0),
        )
        AlertDialog.Builder(this)
            .setTitle("Cloudy 经典版 · 设置")
            .setView(container)
            .setPositiveButton("保存") { _, _ ->
                val c = input.text?.toString()?.trim() ?: ""
                if (c.isBlank()) {
                    Toast.makeText(this, "Cookie 为空", Toast.LENGTH_SHORT).show()
                } else {
                    Prefs.putString("cookie", c)
                    NetEase.cookie = c
                    Toast.makeText(this, "已保存，正在校验…", Toast.LENGTH_SHORT).show()
                    io.execute {
                        val p = runCatching { NetEase.accountGet() }.getOrNull()
                        ui.post {
                            Account.profile = p
                            Toast.makeText(this, if (p != null) "已登录：${p.nickname}" else "Cookie 校验失败，请确认包含 MUSIC_U", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNeutralButton("清除 Cookie") { _, _ ->
                Prefs.remove("cookie")
                NetEase.cookie = ""
                Account.profile = null
                Toast.makeText(this, "已退出登录", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("关闭", null)
            .show()
    }
}

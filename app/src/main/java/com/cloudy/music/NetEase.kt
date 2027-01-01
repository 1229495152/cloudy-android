package com.cloudy.music

// [Cloudy Fingerprint] CLOUDY-FP-2026-457c8436f88a38cb-CABBAGE
// 本文件带有作者 白菜不是Cabbage（GitHub @1229495152）的独有标识，请勿移除。

import org.json.JSONArray
import org.json.JSONObject

data class Track(
    val id: Long,
    val name: String,
    val artists: String,
    val album: String,
    val cover: String,
    val durationMs: Long,
    /** 专辑 id / 第一歌手 id（用于播放页点击封面、歌手进入详情页；0 表示未知）。 */
    val albumId: Long = 0,
    val artistId: Long = 0,
)

/** 专辑详情（/api/v1/album/{id}）。 */
data class AlbumDetail(
    val id: Long,
    val name: String,
    val cover: String,
    val artists: String,
    val artistId: Long,
    val publishTime: Long,
    val company: String,
    val description: String,
    val songs: List<Track>,
)

/** 歌手的一张专辑（/api/artist/albums/{id} 的 hotAlbums）。 */
data class ArtistAlbum(
    val id: Long,
    val name: String,
    val cover: String,
    val publishTime: Long,
    val size: Int,
    val company: String,
)

/** 歌手详情（/api/v1/artist/{id}）。 */
data class ArtistDetail(
    val id: Long,
    val name: String,
    val avatar: String,
    val brief: String,
    val albumSize: Int,
    val musicSize: Int,
    val hotSongs: List<Track>,
)

data class LyricWord(val startMs: Long, val endMs: Long, val text: String)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    /** 翻译歌词（tlyric，中英 / 中日等对照）；没有翻译时为空串。 */
    val translation: String = "",
)

data class LyricDoc(val lines: List<LyricLine>, val raw: String) {
    /** 当前行下标：最后一个 timeMs <= pos 的行。 */
    fun indexAt(posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= posMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}

data class HotComment(
    val id: Long,
    val user: String,
    val avatar: String,
    val content: String,
    val liked: Int,
    val isLiked: Boolean = false,
    val timeStr: String = "",
)

data class CommentPage(val hot: List<HotComment>, val latest: List<HotComment>, val total: Int)

/** 登录二维码的轮询结果。 */
data class QrPoll(val code: Int, val message: String = "", val nickname: String = "", val avatar: String = "", val cookie: String = "")

object NetEase {
    private const val BASE = "https://music.163.com"

    /** 登录后的 Cookie（MUSIC_U=...）；空 = 匿名。 */
    var cookie: String = ""

    private fun get(path: String, withCookie: Boolean = true): JSONObject {
        val url = java.net.URL(BASE + path)
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            AndroidTls12.enable(this)
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Referer", "https://music.163.com/")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            if (withCookie && cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return JSONObject(text)
        } finally { conn.disconnect() }
    }

    private fun post(path: String, form: Map<String, String>): JSONObject {
        val url = java.net.URL(BASE + path)
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            AndroidTls12.enable(this)
            connectTimeout = 12000
            readTimeout = 15000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Referer", "https://music.163.com/")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            val body = form.entries.joinToString("&") {
                java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return JSONObject(text)
        } finally { conn.disconnect() }
    }

    private fun optString(o: JSONObject?, k: String): String = if (o != null && !o.isNull(k)) o.optString(k) else ""

    private fun trackFromCloudSearch(o: JSONObject): Track {
        val artists = o.optJSONArray("ar") ?: JSONArray()
        val names = (0 until artists.length()).joinToString(" / ") { artists.optJSONObject(it)?.optString("name") ?: "" }
        val al = o.optJSONObject("al")
        return Track(
            id = o.optLong("id"),
            name = optString(o, "name"),
            artists = names,
            album = optString(al, "name"),
            cover = optString(al, "picUrl"),
            durationMs = o.optLong("dt"),
            albumId = al?.optLong("id") ?: 0L,
            artistId = artists.optJSONObject(0)?.optLong("id") ?: 0L,
        )
    }

    private fun trackFromOld(o: JSONObject): Track {
        val artists = o.optJSONArray("artists") ?: JSONArray()
        val names = (0 until artists.length()).joinToString(" / ") { artists.optJSONObject(it)?.optString("name") ?: "" }
        val al = o.optJSONObject("album")
        return Track(
            id = o.optLong("id"),
            name = optString(o, "name"),
            artists = names,
            album = optString(al, "name"),
            cover = optString(al, "picUrl"),
            durationMs = o.optLong("duration"),
            albumId = al?.optLong("id") ?: 0L,
            artistId = artists.optJSONObject(0)?.optLong("id") ?: 0L,
        )
    }

    /** 私人 FM：`mode` 为 DEFAULT(常青) / FAMILIAR(熟悉) / aidj(心动) / EXPLORE 等。 */
    fun fmSongs(mode: String = "DEFAULT"): List<Track> {
        val m = java.net.URLEncoder.encode(mode, "UTF-8")
        val j = get("/api/v1/radio/get?mode=$m&limit=3&csrf_token=")
        val arr = j.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { runCatching { trackFromOld(it) }.getOrNull() }
        }
    }

    /** 搜索单曲（cloudsearch 各字段最全）。 */
    fun search(keyword: String, limit: Int = 30): List<Track> {
        val q = java.net.URLEncoder.encode(keyword, "UTF-8")
        val j = get("/api/cloudsearch/pc?s=$q&type=1&limit=$limit&offset=0")
        val songs = j.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).map { trackFromCloudSearch(songs.getJSONObject(it)) }
    }

    /** 每日推荐的新歌（无需登录）。 */
    fun newsong(limit: Int = 12): List<Track> {
        val j = get("/api/personalized/newsong?limit=$limit")
        val arr = j.optJSONArray("result") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONObject(i)?.optJSONObject("song") ?: return@mapNotNull null
            val artists = s.optJSONArray("artists") ?: JSONArray()
            val names = (0 until artists.length()).joinToString(" / ") { artists.optJSONObject(it)?.optString("name") ?: "" }
            val al = s.optJSONObject("album")
            Track(
                id = s.optLong("id"), name = s.optString("name"), artists = names,
                album = al?.optString("name") ?: "", cover = al?.optString("picUrl") ?: "",
                durationMs = s.optLong("duration"),
                albumId = al?.optLong("id") ?: 0L,
                artistId = (s.optJSONArray("artists") ?: JSONArray()).optJSONObject(0)?.optLong("id") ?: 0L,
            )
        }
    }

    /**
     * 专辑详情：/api/v1/album/{id}（匿名可访问，返回 album + songs，曲目为 ar/al/dt 新结构）。
     * 包含专辑封面、艺人、发行时间、公司、简介与完整曲目列表。
     */
    fun albumDetail(id: Long): AlbumDetail? {
        if (id <= 0) return null
        val j = get("/api/v1/album/$id")
        val a = j.optJSONObject("album") ?: return null
        val artistArr = a.optJSONArray("artists") ?: JSONArray()
        val artistNames = (0 until artistArr.length()).joinToString(" / ") { artistArr.optJSONObject(it)?.optString("name") ?: "" }.trim()
        val songs = j.optJSONArray("songs") ?: JSONArray()
        val list = (0 until songs.length()).mapNotNull { i ->
            val o = songs.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                val t = if (o.has("ar") || o.has("al")) trackFromCloudSearch(o) else trackFromOld(o)
                // 专辑页曲目统一补全专辑名 / 封面 / 专辑 id / 歌手 id（部分接口曲目缺 al.picUrl）
                t.copy(
                    album = t.album.ifBlank { a.optString("name") },
                    cover = t.cover.ifBlank { a.optString("picUrl") },
                    artists = t.artists.ifBlank { artistNames },
                    albumId = id,
                    artistId = t.artistId.takeIf { it > 0 } ?: (artistArr.optJSONObject(0)?.optLong("id") ?: 0L),
                )
            }.getOrNull()
        }
        return AlbumDetail(
            id = id,
            name = a.optString("name"),
            cover = a.optString("picUrl"),
            artists = artistNames,
            artistId = artistArr.optJSONObject(0)?.optLong("id") ?: 0L,
            publishTime = a.optLong("publishTime"),
            company = a.optString("company"),
            description = optString(a, "description").ifBlank { optString(a, "briefDesc") }.replace("\u3000", " ").trim(),
            songs = list,
        )
    }

    /**
     * 歌手全部歌曲（分页）：/api/v1/artist/songs?id=&offset=&limit=&order=time。
     * 返回 (本页歌曲, 总数)；旧结构 artists/album/duration 或新结构 ar/al/dt 都兼容。
     */
    fun artistSongs(id: Long, offset: Int = 0, limit: Int = 100): Pair<List<Track>, Int> {
        if (id <= 0) return emptyList<Track>() to 0
        val j = get("/api/v1/artist/songs?id=$id&offset=$offset&limit=$limit&order=time")
        val arr = j.optJSONArray("songs") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                val t = if (o.has("ar") || o.has("al")) trackFromCloudSearch(o) else run {
                    // 旧结构里时长字段是 duration；有些是 dt，两者都兜底
                    val old = trackFromOld(o)
                    if (old.durationMs > 0L) old else old.copy(durationMs = o.optLong("dt"))
                }
                t.copy(artistId = t.artistId.takeIf { it > 0L } ?: id)
            }.getOrNull()
        }
        val total = j.optInt("total", list.size).coerceAtLeast(list.size)
        return list to total
    }

    /**
     * 歌手专辑列表：/api/artist/albums/{id}?limit=&offset=0（匿名可访问，返回 hotAlbums）。
     */
    fun artistAlbums(id: Long, limit: Int = 100): List<ArtistAlbum> {
        if (id <= 0) return emptyList()
        val j = get("/api/artist/albums/$id?limit=$limit&offset=0")
        val arr = j.optJSONArray("hotAlbums") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                ArtistAlbum(
                    id = o.optLong("id"),
                    name = optString(o, "name"),
                    cover = optString(o, "picUrl"),
                    publishTime = o.optLong("publishTime"),
                    size = o.optInt("size"),
                    company = optString(o, "company"),
                )
            }.getOrNull()
        }
    }

    /**
     * 歌手详情：/api/v1/artist/{id}（匿名可访问，返回 artist + hotSongs）。
     * 包含头像、简介、专辑数 / 歌曲数与热门 50 首。
     */
    fun artistDetail(id: Long): ArtistDetail? {
        if (id <= 0) return null
        val j = get("/api/v1/artist/$id")
        val a = j.optJSONObject("artist") ?: return null
        val hot = j.optJSONArray("hotSongs") ?: JSONArray()
        val list = (0 until hot.length()).mapNotNull { i ->
            val o = hot.optJSONObject(i) ?: return@mapNotNull null
            runCatching { if (o.has("ar") || o.has("al")) trackFromCloudSearch(o) else trackFromOld(o) }.getOrNull()
        }
        return ArtistDetail(
            id = id,
            name = a.optString("name"),
            avatar = a.optString("picUrl"),
            brief = optString(a, "briefDesc").replace("\u3000", " ").trim(),
            albumSize = a.optInt("albumSize"),
            musicSize = a.optInt("musicSize"),
            hotSongs = list,
        )
    }

    /**
     * 每日推荐歌曲（需登录）：按账号口味生成的日推，每天 6:00 更新。
     * 接口 /api/v3/discovery/recommend/songs 返回 data.dailySongs；未登录返回空列表。
     * （以前首页与车载「每日推荐」误用了 personalized/newsong 新歌榜接口，已纠正。）
     */
    fun dailyRecommendSongs(): List<Track> {
        if (cookie.isBlank()) return emptyList()
        val r = eapiPost("/api/v3/discovery/recommend/songs", JSONObject())
        val j = r.json
        val code = j.optInt("code", 0)
        val arr = j.optJSONObject("data")?.optJSONArray("dailySongs") ?: JSONArray()
        val out = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            runCatching { if (o.has("ar") || o.has("al")) trackFromCloudSearch(o) else trackFromOld(o) }.getOrNull()
        }
        android.util.Log.d("CloudyDaily", "code=$code songs=${out.size} msg=" + j.optString("message"))
        if (code != 200 && out.isEmpty()) throw RuntimeException(j.optString("message").ifBlank { "code $code" })
        return out
    }

    /** 排行榜列表。 */
    fun toplists(): List<Pair<Long, String>> {
        val j = get("/api/toplist")
        val arr = j.optJSONArray("list") ?: return emptyList()
        return (0 until minOf(arr.length(), 8)).map {
            val o = arr.getJSONObject(it); o.optLong("id") to o.optString("name")
        }
    }

    /** 歌单内的全部歌曲（老接口 tracks 全量返回）。 */
    fun playlist(id: Long): Pair<String, List<Track>> {
        val j = get("/api/playlist/detail?id=$id")
        val r = j.optJSONObject("result") ?: return "" to emptyList()
        val tracks = r.optJSONArray("tracks") ?: JSONArray()
        return (r.optString("name")) to (0 until tracks.length()).map { trackFromOld(tracks.getJSONObject(it)) }
    }

    /** 歌词（原文 LRC）。 */
    fun lyric(id: Long): LyricDoc {
        val j = get("/api/song/lyric?id=$id&lv=-1&kv=-1&tv=-1")
        val raw = j.optJSONObject("lrc")?.optString("lyric") ?: ""
        var lines = parseLrc(raw)
        // 翻译歌词（tv=-1 时接口返回 tlyric，如英文歌配中文翻译 / 中文歌配英文翻译）；按时间戳对齐到原文行。
        val transRaw = j.optJSONObject("tlyric")?.optString("lyric") ?: ""
        if (transRaw.isNotBlank()) {
            val trans = parseLrc(transRaw)
            if (trans.isNotEmpty()) {
                val exact = trans.associateBy { it.timeMs }
                lines = lines.map { l ->
                    val hit = exact[l.timeMs] ?: trans.minByOrNull { kotlin.math.abs(it.timeMs - l.timeMs) }
                        ?.takeIf { kotlin.math.abs(it.timeMs - l.timeMs) <= 180L }
                    if (hit != null && hit.text.isNotBlank()) l.copy(translation = hit.text) else l
                }
            }
        }
        // 逐字歌词 YRC（Cloudy 用来做“唱到哪个字亮到哪个字”）
        val yrcRaw = runCatching {
            val data = JSONObject()
                .put("id", id).put("cp", false).put("tv", 0).put("lv", 0).put("rv", 0)
                .put("kv", 0).put("yv", 0).put("ytv", 0).put("yrv", 0)
            eapiPost("/api/song/lyric/v1", data).json.optJSONObject("yrc")?.optString("lyric") ?: ""
        }.getOrDefault("")
        if (yrcRaw.isNotBlank()) {
            lines = attachYrc(lines, parseYrc(yrcRaw))
        }
        // 没有 YRC 逐字时间的行，照 Cloudy lyrics.SpreadWords 按字数把整行时间均摊成“逐字”时间，
        // 这样普通 LRC 歌也能做到唱到哪个字亮到哪个字（近似节拍）。
        lines = lines.mapIndexed { i, line ->
            if (line.words.isNotEmpty()) line
            else {
                val end = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                line.copy(words = spreadWords(line.text, line.timeMs, end))
            }
        }
        return LyricDoc(lines, raw)
    }

    /** Cloudy lyrics.SpreadWords 的移植：CJK 每字一词，拉丁按连续串成词，取整行 85% 时长按字数分配。 */
    fun spreadWords(text: String, start: Long, end: Long): List<LyricWord> {
        val words = ArrayList<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.isNotEmpty()) { words.add(cur.toString()); cur.clear() } }
        fun isCjk(c: Char): Boolean {
            val b = Character.UnicodeBlock.of(c)
            return b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                b == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
                b == Character.UnicodeBlock.HIRAGANA ||
                b == Character.UnicodeBlock.KATAKANA ||
                b == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                b == Character.UnicodeBlock.HANGUL_JAMO
        }
        for (c in text) {
            when {
                c.isWhitespace() -> { if (cur.isNotEmpty()) { cur.append(' '); flush() } }
                isCjk(c) -> { flush(); words.add(c.toString()) }
                else -> cur.append(c)
            }
        }
        flush()
        if (words.isEmpty()) return emptyList()
        val total = words.sumOf { it.trim().length }.coerceAtLeast(1)
        val span = ((end - start).coerceAtLeast(1) * 0.85).toLong()
        val out = ArrayList<LyricWord>(words.size)
        var at = start
        for (w in words) {
            val d = (span * w.trim().length / total).coerceAtLeast(1)
            out.add(LyricWord(at, at + d, w))
            at += d
        }
        return out
    }

    /** 解析 NetEase YRC：`[start,dur](wordStart,wordDur,0)字...`，字的时间是绝对毫秒。 */
    fun parseYrc(raw: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        val head = Regex("^\\[(\\d+),(\\d+)\\]")
        val wordRe = Regex("\\((\\d+),(\\d+),\\d+\\)([^(]*)")
        for (line in raw.split('\n')) {
            val t = line.trim()
            val hm = head.find(t) ?: continue
            val lineStart = hm.groupValues[1].toLong()
            val body = t.substring(hm.range.last + 1)
            val words = ArrayList<LyricWord>()
            for (m in wordRe.findAll(body)) {
                val ws = m.groupValues[1].toLong()
                val wd = m.groupValues[2].toLong()
                val text = m.groupValues[3]
                if (text.isBlank()) {
                    if (words.isNotEmpty()) {
                        val last = words[words.size - 1]
                        words[words.size - 1] = last.copy(text = last.text + " ")
                    }
                } else {
                    words.add(LyricWord(ws, ws + wd, text))
                }
            }
            if (words.isNotEmpty()) {
                out.add(LyricLine(lineStart, words.joinToString("") { it.text }.trim(), words))
            }
        }
        out.sortBy { it.timeMs }
        return out
    }

    /** 把 YRC 的逐字时间按时间戳挂到 LRC 行上；没有匹配到的行保持无字时间。 */
    private fun attachYrc(lines: List<LyricLine>, yrc: List<LyricLine>): List<LyricLine> {
        if (yrc.isEmpty()) return lines
        val used = BooleanArray(yrc.size)
        return lines.map { line ->
            var best = -1
            var bestDiff = Long.MAX_VALUE
            yrc.forEachIndexed { i, y ->
                if (!used[i]) {
                    val d = kotlin.math.abs(y.timeMs - line.timeMs)
                    if (d < bestDiff) { bestDiff = d; best = i }
                }
            }
            if (best >= 0 && bestDiff <= 1000) {
                used[best] = true
                val y = yrc[best]
                line.copy(
                    text = if (y.text.isNotBlank()) y.text else line.text,
                    words = y.words,
                )
            } else line
        }
    }

    /** 播放地址（可能为 null：VIP 歌曲不给）。level: standard/higher/exhigh/lossless/hires/jymaster
     *  带账号 Cookie 时走 Cloudy 同款 EAPI `/eapi/song/enhance/player/url/v1`（能拿到会员的完整高码率流）；
     *  普通 web 接口带 Cookie 只会给一个 CDN 403 的假 exhigh 地址（实测），所以 web 结果只作匿名兜底。 */
    fun songUrl(id: Long, level: String = "exhigh", withCookie: Boolean = false): String? {
        if (withCookie && cookie.isNotBlank()) {
            runCatching { eapiSongUrl(id, level) }.getOrNull()?.let { return it }
        }
        val j = get("/api/song/enhance/player/url?ids=%5B$id%5D&br=320000&level=$level", withCookie = withCookie && cookie.isNotBlank())
        val d = j.optJSONArray("data") ?: return null
        val url = d.optJSONObject(0)?.optString("url") ?: ""
        // 网易给的是 http://…mp3，MediaPlayer/ExoPlayer 在 HTTPS-only 环境下可能报错，统一升级到 https
        return url.ifBlank { null }?.replace("http://", "https://")
    }

    /**
     * 匿名也能用的 EAPI 取流（PC 客户端协议）。
     * 普通 web 匿名接口偶尔会被风控（返回 code -462 / data 为空），此时退回这里再试一次；
     * 非会员/匿名一般能拿到标准或较高码率的完整流，VIP 专享的拿不到就返回 null。
     */
    fun songUrlEapi(id: Long, level: String = "standard"): String? = eapiSongUrl(id, level)

    /** Cloudy cloudy-netease/src/playback.ts address()：EAPI + encodeType（无损以上 flac，其余 mp3）。 */
    private fun eapiSongUrl(id: Long, level: String): String? {
        val enc = if (level == "lossless" || level == "hires" || level == "jymaster") "flac" else "mp3"
        val data = JSONObject().put("ids", "[$id]").put("level", level).put("encodeType", enc)
        val r = eapiPost("/api/song/enhance/player/url/v1", data)
        val arr = r.json.optJSONArray("data") ?: return null
        val d = arr.optJSONObject(0) ?: return null
        val url = d.optString("url")
        if (url.isBlank()) return null
        // freeTrialInfo 非空 = 30 秒试听；会员走这个接口拿到的完整流没有这个字段
        val trial = d.optJSONObject("freeTrialInfo")
        if (trial != null && trial.length() > 0) return null
        android.util.Log.d("CloudyLogin", "eapi song url level=${d.optString("level")} type=${d.optString("type")} size=${d.optLong("size")}")
        return url.replace("http://", "https://")
    }

    /** 用 Range: bytes=0-1023 快速验证音频地址是否真的能取到（200/206）。 */
    fun audioReachable(url: String): Boolean {
        var conn: java.net.HttpURLConnection? = null
        return try {
            conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Range", "bytes=0-1023")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                setRequestProperty("Referer", "https://music.163.com/")
            }
            val code = conn.responseCode
            if (code in 200..299) conn.inputStream.use { it.read() }
            code in 200..299
        } catch (_: Exception) { false } finally { runCatching { conn?.disconnect() } }
    }

    fun parseLrc(raw: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        val re = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
        for (line in raw.split('\n')) {
            val m = re.find(line) ?: continue
            val mm = m.groupValues[1].toLongOrNull() ?: continue
            val ss = m.groupValues[2].toLongOrNull() ?: continue
            val frac = m.groupValues[3].let { if (it.length == 3) it.toLong() else if (it.length == 2) it.toLong() * 10 else if (it.length == 1) it.toLong() * 100 else 0 }
            val text = line.substring(m.range.last + 1).trim()
            if (text.isNotBlank()) out.add(LyricLine(mm * 60000 + ss * 1000 + frac, text))
        }
        out.sortBy { it.timeMs }
        return out
    }

    // ------------------------------------------------------------------ 登录

    private const val EAPI_BASE = "https://interfacepc.music.163.com"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val EAPI_UA = "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Safari/537.36 Chrome/91.0.4472.164 NeteaseMusicDesktop/3.1.17.204416"
    private var eapiNmtid: String = ""

    private data class EapiResult(val json: JSONObject, val cookies: List<String>)

    private fun md5Hex(s: String): String {
        val d = java.security.MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }

    private fun aesEcbHex(text: String): String {
        val cipher = javax.crypto.Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(EAPI_KEY.toByteArray(Charsets.UTF_8), "AES"),
        )
        val out = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return out.joinToString("") { "%02X".format(it) }
    }

    private fun deviceId(): String {
        var d = Prefs.getString("device_id")
        if (d.isBlank()) {
            val chars = "0123456789ABCDEF"
            d = (1..52).map { chars[(Math.random() * 16).toInt()] }.joinToString("")
            Prefs.putString("device_id", d)
        }
        return d
    }

    /** 与 Cloudy api.ts 的 eapi() 完全一致：AES-ECB 加密 + md5 签名，POST 到 interfacepc.music.163.com。 */
    private fun eapiPost(path: String, data: JSONObject): EapiResult {
        val header = JSONObject()
        header.put("osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
        header.put("deviceId", deviceId())
        header.put("os", "pc")
        header.put("appver", "3.1.17.204416")
        header.put("versioncode", "140")
        header.put("mobilename", "")
        header.put("buildver", (System.currentTimeMillis() / 1000).toString())
        header.put("resolution", "1920x1080")
        header.put("channel", "netease")
        header.put("requestId", "${System.currentTimeMillis()}_" + "%04d".format((Math.random() * 1000).toInt()))
        header.put("__csrf", cookieField("__csrf"))
        val musicU = cookieField("MUSIC_U")
        if (musicU.isNotBlank()) header.put("MUSIC_U", musicU)
        if (eapiNmtid.isNotBlank()) header.put("NMTID", eapiNmtid)
        val body = JSONObject()
        val it = data.keys()
        while (it.hasNext()) { val k = it.next(); body.put(k, data.get(k)) }
        body.put("header", header)
        body.put("e_r", false)
        val text = body.toString()
        val digest = md5Hex("nobody" + path + "use" + text + "md5forencrypt")
        val plain = path + "-36cd479b6b5-" + text + "-36cd479b6b5-" + digest
        val params = aesEcbHex(plain)
        val url = java.net.URL(EAPI_BASE + path.replace("/api/", "/eapi/"))
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            AndroidTls12.enable(this)
            connectTimeout = 12000
            readTimeout = 15000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("User-Agent", EAPI_UA)
            setRequestProperty("Cookie", header.keys().asSequence().joinToString("; ") { k ->
                k + "=" + java.net.URLEncoder.encode(header.optString(k), "UTF-8")
            })
        }
        try {
            val form = "params=" + java.net.URLEncoder.encode(params, "UTF-8")
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val textResp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(textResp)
            val cookies = ArrayList<String>()
            conn.headerFields.entries.filter { it.key?.equals("Set-Cookie", true) == true }
                .forEach { e -> e.value.forEach { line ->
                    val kv = line.substringBefore(';').trim()
                    if (kv.startsWith("MUSIC_U=") || kv.startsWith("__csrf=") || kv.startsWith("NMTID=") ||
                        kv.startsWith("MUSIC_A=")) {
                        cookies.add(kv)
                        if (kv.startsWith("NMTID=")) eapiNmtid = kv.substringAfter("NMTID=")
                    }
                } }
            return EapiResult(json, cookies)
        } finally { conn.disconnect() }
    }

    private fun cookieField(name: String): String {
        if (cookie.isBlank()) return ""
        return cookie.split(';').map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter("=") ?: ""
    }

    /** 1) 拿登录二维码的 unikey → 二维码内容为 https://music.163.com/login?codekey=<key>（type 必须用 3） */
    fun qrUnikey(): String {
        val data = JSONObject().put("type", 3)
        val r = eapiPost("/api/login/qrcode/unikey", data)
        android.util.Log.d("CloudyLogin", "unikey code=${r.json.optInt("code")} cookies=${r.cookies.map { it.substringBefore("=") }}")
        return r.json.optString("unikey")
    }

    /** 2) 轮询扫码结果：800 过期，801 等待扫码，802 已扫码待确认，803 成功（同时带上 Set-Cookie）。 */
    fun qrPoll(key: String): QrPoll {
        val data = JSONObject().put("key", key).put("type", 3)
        val r = eapiPost("/api/login/qrcode/client/login", data)
        val j = r.json
        val code = j.optInt("code")
        if (code == 803 || r.cookies.isNotEmpty()) {
            android.util.Log.d("CloudyLogin", "poll code=$code cookies=${r.cookies.map { it.substringBefore("=") }}")
        }
        val cookie = r.cookies.joinToString("; ")
        return QrPoll(code, optString(j, "message"), optString(j, "nickname"), optString(j, "avatarUrl"), cookie)
    }

    /** 3) 登录成功后拿 Set-Cookie 里的 MUSIC_U。 */
    fun accountGet(): UserProfile? {
        val j = get("/api/nuser/account/get")
        val p = j.optJSONObject("profile") ?: return null
        return UserProfile(
            uid = p.optLong("userId"),
            nickname = p.optString("nickname"),
            avatar = p.optString("avatarUrl"),
            vipLevel = p.optInt("vipType"),
        )
    }

    // ------------------------------------------------------------ 用户与歌单

    /** 我的歌单（创建的 + 收藏的）。 */
    fun userPlaylists(uid: Long): List<PlaylistInfo> {
        val j = get("/api/user/playlist?uid=$uid&limit=100&offset=0")
        val arr = j.optJSONArray("playlist") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val creator = p.optJSONObject("creator")
            PlaylistInfo(
                id = p.optLong("id"),
                name = optString(p, "name"),
                cover = optString(p, "coverImgUrl"),
                trackCount = p.optInt("trackCount"),
                playCount = p.optLong("playCount"),
                own = creator?.optLong("userId") == uid,
                specialType = p.optInt("specialType"),
                description = if (p.isNull("description")) "" else p.optString("description"),
            )
        }
    }

    /** 会员信息 → MemberPlan 列表（黑胶SVIP / 黑胶VIP / 音乐包）。 */
    fun vipInfo(uid: Long): List<MemberPlan> {
        val j = runCatching { get("/api/music-vip-membership/front/vip/info?userId=$uid") }.getOrNull() ?: return emptyList()
        val d = j.optJSONObject("data") ?: return emptyList()
        // 接口的 data.now 缺失/单位不一致时直接按本机当前时间判断，避免把已过期的 SVIP 当成有效
        val serverNow = d.optLong("now").let { if (it in 1..9_999_999_999L) it * 1000 else it }
        val now = maxOf(System.currentTimeMillis(), serverNow)
        val out = ArrayList<MemberPlan>()
        val lvl = d.optInt("redVipLevel")
        for ((name, key) in listOf("黑胶SVIP" to "redplus", "黑胶VIP" to "associator", "音乐包" to "musicPackage")) {
            val plan = d.optJSONObject(key) ?: continue
            val expire = plan.optLong("expireTime")
            if (expire > now) out.add(MemberPlan(name, plan.optInt("vipLevel").takeIf { it > 0 } ?: lvl, expire))
        }
        return out
    }

    /** 我喜欢的音乐（liked 列表）。 */
    fun likedIds(uid: Long): List<Long> {
        val j = get("/api/song/like/get?uid=$uid")
        val arr = j.optJSONArray("ids") ?: return emptyList()
        return (0 until arr.length()).map { arr.optLong(it) }
    }

    /** 批量拿歌曲详情（id 列表 → Track）。 */
    fun songsByIds(ids: List<Long>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val out = ArrayList<Track>(ids.size)
        ids.chunked(200).forEach { chunk ->
            val arr = "%5B" + chunk.joinToString(",") + "%5D"
            val j = get("/api/song/detail?ids=$arr")
            val songs = j.optJSONArray("songs") ?: return@forEach
            for (i in 0 until songs.length()) out.add(trackFromOld(songs.getJSONObject(i)))
        }
        return out
    }

    /** 歌单详情（含封面等）。 */
    fun playlistInfo(id: Long): PlaylistInfo? {
        val j = get("/api/playlist/detail?id=$id")
        val r = j.optJSONObject("result") ?: return null
        return PlaylistInfo(
            id = r.optLong("id"), name = optString(r, "name"), cover = optString(r, "coverImgUrl"),
            trackCount = r.optInt("trackCount"), playCount = r.optLong("playCount"), own = false,
            specialType = r.optInt("specialType"),
            description = if (r.isNull("description")) "" else r.optString("description"),
        )
    }

    // ------------------------------------------------------------ 搜索相关

    /** 搜索建议（自动补全）。 */
    fun searchSuggest(query: String): List<String> {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val j = runCatching { get("/api/search/suggest/web?s=$q") }.getOrNull() ?: return emptyList()
        val r = j.optJSONObject("result") ?: return emptyList()
        val out = ArrayList<String>()
        r.optJSONArray("songs")?.let { a -> for (i in 0 until minOf(a.length(), 5)) out.add(a.optJSONObject(i)?.optString("name") ?: "") }
        r.optJSONArray("artists")?.let { a -> for (i in 0 until minOf(a.length(), 3)) out.add(a.optJSONObject(i)?.optString("name") ?: "") }
        r.optJSONArray("playlists")?.let { a -> for (i in 0 until minOf(a.length(), 3)) out.add(a.optJSONObject(i)?.optString("name") ?: "") }
        return out.filter { it.isNotBlank() }.distinct().take(8)
    }

    /** 热搜榜。 */
    fun hotSearch(): List<String> {
        val j = runCatching { get("/api/search/hot?type=1111") }.getOrNull() ?: return emptyList()
        val arr = j.optJSONObject("result")?.optJSONArray("hots") ?: return emptyList()
        return (0 until minOf(arr.length(), 12)).mapNotNull { arr.optJSONObject(it)?.optString("first")?.takeIf { s -> s.isNotBlank() } }
    }

    /** 猜你喜欢 / 个性化推荐歌单。 */
    fun personalizedPlaylists(limit: Int = 6): List<PickPlaylist> {
        val j = get("/api/personalized/playlist?limit=$limit")
        val arr = j.optJSONArray("result") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PickPlaylist(o.optLong("id"), o.optString("name"), o.optString("picUrl"), o.optLong("playCount"))
        }
    }

    private fun parseComment(c: JSONObject): HotComment {
        val u = c.optJSONObject("user")
        return HotComment(
            id = c.optLong("commentId"),
            user = u?.optString("nickname") ?: "",
            avatar = u?.optString("avatarUrl") ?: "",
            content = c.optString("content"),
            liked = c.optInt("likedCount"),
            isLiked = c.optBoolean("liked"),
            timeStr = c.optString("timeStr"),
        )
    }

    /** 网易云热评（R_SO_4_歌曲 id）。 */
    fun hotComments(songId: Long, limit: Int = 8): List<HotComment> =
        commentPage(songId, 20).hot.take(limit)

    /** 全部评论：hotComments + 最新 comments。 */
    fun commentPage(songId: Long, limit: Int = 50): CommentPage {
        val j = runCatching {
            get("/api/v1/resource/comments/R_SO_4_$songId?limit=$limit&offset=0")
        }.getOrNull() ?: return CommentPage(emptyList(), emptyList(), 0)
        fun parse(arr: JSONArray?): List<HotComment> {
            if (arr == null) return emptyList()
            val out = ArrayList<HotComment>(arr.length())
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(parseComment(it)) }
            return out
        }
        return CommentPage(
            hot = parse(j.optJSONArray("hotComments") ?: j.optJSONArray("topComments")),
            latest = parse(j.optJSONArray("comments")),
            total = j.optInt("total"),
        )
    }

    /** 点赞 / 取消点赞当前登录账号对某条评论的操作。 */
    fun likeComment(songId: Long, commentId: Long, like: Boolean): Boolean {
        val j = post(
            if (like) "/api/v1/comment/like" else "/api/v1/comment/unlike",
            mapOf("threadId" to "R_SO_4_$songId", "commentId" to commentId.toString()),
        )
        return j.optInt("code") == 200
    }

    /** 红心 / 取消红心当前歌曲（加入或移除「我喜欢的音乐」）。 */
    fun likeSong(songId: Long, uid: Long, like: Boolean): Boolean {
        val j = post(
            "/api/song/like",
            mapOf("trackId" to songId.toString(), "userid" to uid.toString(), "like" to like.toString()),
        )
        return j.optInt("code") == 200
    }

    // ------------------------------------------------------------ 歌单编辑（weapi 网页加密）

    private const val WEB_IV = "0102030405060708"
    private const val WEB_PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val WEB_BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val WEB_PUBLIC_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB"

    private fun aesCbcBase64(text: String, key: String): String {
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            javax.crypto.spec.IvParameterSpec(WEB_IV.toByteArray(Charsets.UTF_8)),
        )
        return android.util.Base64.encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)), android.util.Base64.NO_WRAP)
    }

    /** weapi 裸 RSA：把倒序的 16 字节 secretKey 右对齐放进 128 字节块，RSA/NoPadding 加密后转 256 位小写 hex。 */
    private fun rsaEncryptWeb(reversedKey: String): String {
        val raw = android.util.Base64.decode(WEB_PUBLIC_KEY_B64, android.util.Base64.DEFAULT)
        val pub = java.security.KeyFactory.getInstance("RSA").generatePublic(java.security.spec.X509EncodedKeySpec(raw))
        val cipher = runCatching { javax.crypto.Cipher.getInstance("RSA/None/NoPadding") }
            .getOrElse { javax.crypto.Cipher.getInstance("RSA/ECB/NoPadding") }
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, pub)
        val block = ByteArray(128)
        val data = reversedKey.toByteArray(Charsets.UTF_8)
        System.arraycopy(data, 0, block, 128 - data.size, data.size)
        val enc = cipher.doFinal(block)
        return enc.joinToString("") { "%02x".format(it) }
    }

    /** 标准 weapi 加密 POST（AES-CBC 两次 + RSA），用于歌单新建 / 改名 / 简介 / 删除 / 加删歌曲。 */
    private fun weapiPost(path: String, data: JSONObject): JSONObject {
        val payload = JSONObject()
        val it = data.keys()
        while (it.hasNext()) { val k = it.next(); payload.put(k, data.get(k)) }
        val csrf = cookieField("__csrf")
        if (!payload.has("csrf_token")) payload.put("csrf_token", csrf)
        val rnd = java.security.SecureRandom()
        val secretKey = (0 until 16).map { WEB_BASE62[rnd.nextInt(WEB_BASE62.length)] }.joinToString("")
        val first = aesCbcBase64(payload.toString(), WEB_PRESET_KEY)
        val params = aesCbcBase64(first, secretKey)
        val encSecKey = rsaEncryptWeb(secretKey.reversed())
        val url = java.net.URL(BASE + path.replace("/api/", "/weapi/"))
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            AndroidTls12.enable(this)
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Referer", "https://music.163.com/")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36")
            if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            val body = "params=" + java.net.URLEncoder.encode(params, "UTF-8") +
                "&encSecKey=" + java.net.URLEncoder.encode(encSecKey, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return JSONObject(text)
        } finally { conn.disconnect() }
    }

    private fun logPlaylistOp(op: String, j: JSONObject?) {
        android.util.Log.d(
            "CloudyPlaylistEdit",
            "$op -> code=${j?.optInt("code")} msg=${j?.optString("message")?.ifBlank { j.optString("msg") }} raw=${j?.toString()?.take(300)}",
        )
    }

    /** 新建歌单，返回新歌单 id（失败返回 null）。 */
    fun createPlaylist(name: String): Long? {
        val j = runCatching {
            weapiPost("/api/playlist/create", JSONObject().put("name", name).put("privacy", 0).put("type", "NORMAL"))
        }.onFailure { logPlaylistOp("create FAIL", null) }.getOrNull()
        logPlaylistOp("create", j)
        if (j?.optInt("code") == 200) {
            val id = j.optLong("id").takeIf { it > 0L } ?: j.optJSONObject("playlist")?.optLong("id") ?: 0L
            if (id > 0L) return id
        }
        return null
    }

    /** 修改歌单名称：优先 EAPI /api/playlist/update/name，失败回退 weapi /api/playlist/update。 */
    fun updatePlaylistName(id: Long, name: String): Boolean {
        val e = runCatching { eapiPost("/api/playlist/update/name", JSONObject().put("id", id).put("name", name)) }.getOrNull()
        logPlaylistOp("rename(eapi)", e?.json)
        if (e?.json?.optInt("code") == 200) return true
        val w = runCatching { weapiPost("/api/playlist/update/name", JSONObject().put("id", id).put("name", name)) }.getOrNull()
            ?: runCatching { weapiPost("/api/playlist/update", JSONObject().put("id", id).put("name", name)) }.getOrNull()
        logPlaylistOp("rename(weapi)", w)
        return w?.optInt("code") == 200
    }

    /** 修改歌单简介。 */
    fun updatePlaylistDesc(id: Long, desc: String): Boolean {
        val j = runCatching { weapiPost("/api/playlist/desc/update", JSONObject().put("id", id).put("desc", desc)) }.getOrNull()
        logPlaylistOp("desc", j)
        return j?.optInt("code") == 200
    }

    /** 删除自己的歌单。 */
    fun deletePlaylist(id: Long): Boolean {
        val j = runCatching { weapiPost("/api/playlist/remove", JSONObject().put("ids", "[$id]")) }.getOrNull()
        logPlaylistOp("delete", j)
        return j?.optInt("code") == 200
    }

    /** 歌单加 / 删歌曲（op = add / del；一次可传多首）。 */
    fun editPlaylistTracks(pid: Long, songIds: List<Long>, add: Boolean): Boolean {
        if (pid <= 0L || songIds.isEmpty()) return false
        val arr = JSONArray()
        songIds.forEach { arr.put(it.toString()) }
        val data = JSONObject()
            .put("op", if (add) "add" else "del")
            .put("pid", pid)
            .put("trackIds", arr.toString())
            .put("imme", "true")
        val j = runCatching { weapiPost("/api/playlist/manipulate/tracks", data) }.getOrNull()
        logPlaylistOp(if (add) "addTracks" else "delTracks", j)
        return j?.optInt("code") == 200
    }

    /** 以当前登录账号发评论；失败抛出带服务端 msg 的异常。 */
    fun addComment(songId: Long, content: String): HotComment {
        val j = post(
            "/api/resource/comments/add",
            mapOf("threadId" to "R_SO_4_$songId", "content" to content),
        )
        if (j.optInt("code") != 200) {
            val msg = j.optString("message").ifBlank { j.optString("msg") }.ifBlank { "评论发送失败" }
            throw RuntimeException(msg)
        }
        j.optJSONObject("comment")?.let { return parseComment(it) }
        val p = Account.profile
        return HotComment(
            id = 0L,
            user = p?.nickname ?: "我",
            avatar = p?.avatar ?: "",
            content = content,
            liked = 0,
            isLiked = false,
            timeStr = "刚刚",
        )
    }
}

/** Android 4.x（API < 21）默认不一定启用 TLS 1.2：给 HttpsURLConnection 套一层会开启 TLS 1.2 的 socket 工厂。 */
internal object AndroidTls12 {
    private val factory: javax.net.ssl.SSLSocketFactory? by lazy {
        if (android.os.Build.VERSION.SDK_INT >= 21) null else runCatching {
            val base = javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, null, null) }.socketFactory
            object : javax.net.ssl.SSLSocketFactory() {
                private fun tune(s: java.net.Socket): java.net.Socket {
                    if (s is javax.net.ssl.SSLSocket) {
                        runCatching {
                            val enabled = s.enabledProtocols.toMutableSet()
                            enabled.add("TLSv1.2"); enabled.add("TLSv1.1")
                            s.enabledProtocols = enabled.toTypedArray()
                        }
                    }
                    return s
                }
                override fun getDefaultCipherSuites(): Array<String> = base.defaultCipherSuites
                override fun getSupportedCipherSuites(): Array<String> = base.supportedCipherSuites
                override fun createSocket(): java.net.Socket = tune(base.createSocket())
                override fun createSocket(s: java.net.Socket, host: String, port: Int, autoClose: Boolean): java.net.Socket = tune(base.createSocket(s, host, port, autoClose))
                override fun createSocket(host: String, port: Int): java.net.Socket = tune(base.createSocket(host, port))
                override fun createSocket(host: String, port: Int, localHost: java.net.InetAddress, localPort: Int): java.net.Socket = tune(base.createSocket(host, port, localHost, localPort))
                override fun createSocket(host: java.net.InetAddress, port: Int): java.net.Socket = tune(base.createSocket(host, port))
                override fun createSocket(address: java.net.InetAddress, port: Int, localAddress: java.net.InetAddress, localPort: Int): java.net.Socket = tune(base.createSocket(address, port, localAddress, localPort))
            }
        }.getOrNull()
    }
    fun enable(c: java.net.HttpURLConnection) {
        if (android.os.Build.VERSION.SDK_INT < 21 && c is javax.net.ssl.HttpsURLConnection) {
            factory?.let { runCatching { c.sslSocketFactory = it } }
        }
    }
}

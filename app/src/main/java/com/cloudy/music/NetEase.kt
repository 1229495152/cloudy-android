package com.cloudy.music

import org.json.JSONArray
import org.json.JSONObject

data class Track(
    val id: Long,
    val name: String,
    val artists: String,
    val album: String,
    val cover: String,
    val durationMs: Long,
)

data class LyricLine(val timeMs: Long, val text: String)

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

object NetEase {
    private const val BASE = "https://music.163.com"

    private fun get(path: String): JSONObject {
        val url = java.net.URL(BASE + path)
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Referer", "https://music.163.com/")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        }
        try {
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
        )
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
            )
        }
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
        return LyricDoc(parseLrc(raw), raw)
    }

    /** 播放地址（可能为 null：VIP 歌曲不给）。 */
    fun songUrl(id: Long): String? {
        val j = get("/api/song/enhance/player/url?ids=%5B$id%5D&br=320000")
        val d = j.optJSONArray("data") ?: return null
        val url = d.optJSONObject(0)?.optString("url") ?: ""
        return url.ifBlank { null }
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
}

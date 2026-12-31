package com.cloudy.music.ui

import android.util.LruCache
import com.cloudy.music.ArtistAlbum
import com.cloudy.music.ArtistDetail
import com.cloudy.music.Track

/**
 * 歌手数据缓存（内存 LRU）：歌手详情（含头像 URL、简介、热门 50 首）、全部歌曲分页、专辑列表。
 * 配合 CoverCache 的 ARTIST / ALBUM 置顶内存 + 分类磁盘，再次进入歌手页 / 切分页时直接同步命中：
 * 头像第一帧就有图（不空白闪烁）、热门/全部歌曲/专辑不再等网络。
 */
object ArtistCache {
    private val details = object : LruCache<Long, ArtistDetail>(16) {}
    private val songs = object : LruCache<Long, Pair<List<Track>, Int>>(12) {}
    private val albums = object : LruCache<Long, List<ArtistAlbum>>(12) {}

    fun detail(id: Long): ArtistDetail? = details.get(id)
    fun putDetail(id: Long, d: ArtistDetail) { details.put(id, d) }

    fun songs(id: Long): Pair<List<Track>, Int>? = songs.get(id)
    fun putSongs(id: Long, list: List<Track>, total: Int) { songs.put(id, list to total) }

    fun albums(id: Long): List<ArtistAlbum>? = albums.get(id)
    fun putAlbums(id: Long, list: List<ArtistAlbum>) { albums.put(id, list) }
}

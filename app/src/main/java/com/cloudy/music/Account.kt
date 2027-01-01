package com.cloudy.music

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 极简偏好存储（搜索历史 / 登录 cookie / 登录用户）。 */
object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("cloudy", Context.MODE_PRIVATE)
    }

    fun getString(key: String, def: String = ""): String = sp?.getString(key, def) ?: def
    fun putString(key: String, value: String) { sp?.edit()?.putString(key, value)?.apply() }
    fun remove(key: String) { sp?.edit()?.remove(key)?.apply() }
    fun getBool(key: String, def: Boolean = false): Boolean = sp?.getBoolean(key, def) ?: def
    fun putBool(key: String, value: Boolean) { sp?.edit()?.putBoolean(key, value)?.apply() }
    fun getInt(key: String, def: Int = 0): Int = sp?.getInt(key, def) ?: def
    fun putInt(key: String, value: Int) { sp?.edit()?.putInt(key, value)?.apply() }
    fun getFloat(key: String, def: Float = 0f): Float = sp?.getFloat(key, def) ?: def
    fun putFloat(key: String, value: Float) { sp?.edit()?.putFloat(key, value)?.apply() }

    fun getStringList(key: String): List<String> =
        getString(key).split("\u0001").filter { it.isNotBlank() }

    fun putStringList(key: String, list: List<String>) = putString(key, list.joinToString("\u0001"))
}

/** 一个登录用户。 */
data class UserProfile(val uid: Long, val nickname: String, val avatar: String, val vipLevel: Int = 0)

/** 会员方案（Cloudy 的 music.MemberPlan）。 */
data class MemberPlan(val name: String, val level: Int, val expires: Long)

/** 歌单概要。 */
data class PlaylistInfo(
    val id: Long,
    val name: String,
    val cover: String,
    val trackCount: Int,
    val playCount: Long,
    val own: Boolean,
    val specialType: Int = 0,
    /** 歌单简介（编辑歌单时回填）。 */
    val description: String = "",
)

/** 账号状态（登录 / 音乐库 / 会员）。 */
object Account {
    var profile by mutableStateOf<UserProfile?>(null)
    var playlists by mutableStateOf<List<PlaylistInfo>>(emptyList())
    var vip by mutableStateOf<List<MemberPlan>>(emptyList())
    var likedIds by mutableStateOf<Set<Long>>(emptySet())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    val loggedIn: Boolean get() = profile != null

    /** 登录后加载用户信息、歌单、会员。 */
    suspend fun refresh() {
        val uid = profile?.uid ?: return
        loading = true
        error = null
        try {
            val ps = NetEase.userPlaylists(uid)
            playlists = ps
            vip = runCatching { NetEase.vipInfo(uid) }.getOrDefault(emptyList())
            likedIds = runCatching { NetEase.likedIds(uid).toSet() }.getOrDefault(likedIds)
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    /** 红心 / 取消红心当前歌曲，并同步到网易云「我喜欢的音乐」。 */
    suspend fun toggleLike(songId: Long): Boolean {
        val uid = profile?.uid ?: return false
        val wasLiked = songId in likedIds
        val target = !wasLiked
        likedIds = if (target) likedIds + songId else likedIds - songId
        val ok = withContext(Dispatchers.IO) {
            runCatching { NetEase.likeSong(songId, uid, target) }.getOrDefault(false)
        }
        if (!ok) {
            likedIds = if (wasLiked) likedIds + songId else likedIds - songId
        }
        return ok
    }

    // ------------------------------------------------------------ 歌单编辑（新建 / 改名 / 简介 / 删除 / 加删歌曲）

    /** 可编辑的歌单：自己创建且不是「我喜欢的音乐」等特殊歌单。 */
    fun editablePlaylists(): List<PlaylistInfo> = playlists.filter { it.own && it.specialType == 0 && it.id > 0L }

    suspend fun createPlaylist(name: String): Long? {
        val nm = name.trim()
        val id = withContext(Dispatchers.IO) { runCatching { NetEase.createPlaylist(nm) }.getOrNull() }
        if (id != null) {
            runCatching { refresh() }
            // 服务端歌单列表偶尔有延迟：乐观插入新歌单，保证操作面板 / 我的页立即可见
            if (playlists.none { it.id == id }) {
                playlists = listOf(PlaylistInfo(id, nm, "", 0, 0, own = true)) + playlists
            }
        }
        return id
    }

    suspend fun updatePlaylistInfo(id: Long, oldName: String, newName: String, oldDesc: String, newDesc: String): Boolean {
        var ok = true
        if (newName != oldName) ok = withContext(Dispatchers.IO) { runCatching { NetEase.updatePlaylistName(id, newName) }.getOrDefault(false) } && ok
        if (newDesc != oldDesc) ok = withContext(Dispatchers.IO) { runCatching { NetEase.updatePlaylistDesc(id, newDesc) }.getOrDefault(false) } && ok
        if (ok) {
            playlists = playlists.map { if (it.id == id) it.copy(name = newName, description = newDesc) else it }
            runCatching { refresh() }
        }
        return ok
    }

    suspend fun deletePlaylist(id: Long): Boolean {
        val ok = withContext(Dispatchers.IO) { runCatching { NetEase.deletePlaylist(id) }.getOrDefault(false) }
        if (ok) {
            playlists = playlists.filterNot { it.id == id }
            runCatching { refresh() }
        }
        return ok
    }

    suspend fun addSongToPlaylist(pid: Long, songId: Long): Boolean {
        val ok = withContext(Dispatchers.IO) { runCatching { NetEase.editPlaylistTracks(pid, listOf(songId), true) }.getOrDefault(false) }
        if (ok) runCatching { refresh() }
        return ok
    }

    suspend fun removeSongFromPlaylist(pid: Long, songId: Long): Boolean {
        val ok = withContext(Dispatchers.IO) { runCatching { NetEase.editPlaylistTracks(pid, listOf(songId), false) }.getOrDefault(false) }
        if (ok) runCatching { refresh() }
        return ok
    }

    /** 启动时：有 cookie 就拉一次账号。 */
    suspend fun boot() {
        val cookie = Prefs.getString("cookie")
        if (cookie.isBlank()) return
        NetEase.cookie = cookie
        try {
            val p = NetEase.accountGet()
            if (p != null) {
                profile = p
                refresh()
            }
        } catch (_: Exception) { }
    }

    fun onLoggedIn(cookie: String, p: UserProfile) {
        NetEase.cookie = cookie
        Prefs.putString("cookie", cookie)
        profile = p
        androidx.compose.runtime.snapshots.Snapshot.notifyObjectsInitialized()
    }

    fun logout() {
        NetEase.cookie = ""
        Prefs.remove("cookie")
        profile = null
        playlists = emptyList()
        vip = emptyList()
        likedIds = emptySet()
    }
}

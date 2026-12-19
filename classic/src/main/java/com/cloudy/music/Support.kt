package com.cloudy.music

import android.content.Context
import android.content.SharedPreferences

/** 经典版用的极简偏好存储（不带 Compose）。 */
object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("cloudy_classic", Context.MODE_PRIVATE)
    }

    fun getString(key: String, def: String = ""): String = sp?.getString(key, def) ?: def
    fun putString(key: String, value: String) { sp?.edit()?.putString(key, value)?.apply() }
    fun remove(key: String) { sp?.edit()?.remove(key)?.apply() }
    fun getBool(key: String, def: Boolean = false): Boolean = sp?.getBoolean(key, def) ?: def
    fun putBool(key: String, value: Boolean) { sp?.edit()?.putBoolean(key, value)?.apply() }
}

/** 一个登录用户。 */
data class UserProfile(val uid: Long, val nickname: String, val avatar: String, val vipLevel: Int = 0)

/** 会员方案。 */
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
)

/** 首页推荐歌单。 */
data class PickPlaylist(val id: Long, val name: String, val cover: String, val playCount: Long)

/** 账号状态（经典版只用 profile）。 */
object Account {
    var profile: UserProfile? = null
}

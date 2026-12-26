package com.bobvane.hongguotv.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Hist(
    val seriesId: String,
    val title: String,
    val cover: String,
    val epNumber: Int,
    val epId: String,
    val ts: Long
)

data class Fav(val seriesId: String, val title: String, val cover: String)

/** 本机存储：主题、历史、收藏（不联网、无账号）。 */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("hongguo_tv", Context.MODE_PRIVATE)
        if (sp.getString("theme", "gray") == "light") sp.edit().putString("theme", "gray").apply()
    }

    // ---- 账号会话（抖音扫码登录后保存） ----
    var sessionCookie: String
        get() = sp.getString("session_cookie", "") ?: ""
        set(v) { sp.edit().putString("session_cookie", v).apply() }

    var userId: String
        get() = sp.getString("user_id", "") ?: ""
        set(v) { sp.edit().putString("user_id", v).apply() }

    var userName: String
        get() = sp.getString("user_name", "") ?: ""
        set(v) { sp.edit().putString("user_name", v).apply() }

    var userAvatar: String
        get() = sp.getString("user_avatar", "") ?: ""
        set(v) { sp.edit().putString("user_avatar", v).apply() }

    var douyinName: String
        get() = sp.getString("douyin_name", "") ?: ""
        set(v) { sp.edit().putString("douyin_name", v).apply() }

    val loggedIn: Boolean get() = sessionCookie.isNotBlank()

    fun logout() { sp.edit().remove("session_cookie").remove("user_id").remove("user_name").remove("user_avatar").remove("douyin_name").apply() }

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) { sp.edit().putLong("last_update_check", v).apply() }

    var theme: String
        get() = sp.getString("theme", "gray") ?: "gray"
        set(v) { sp.edit().putString("theme", v).apply() }

    fun history(): List<Hist> {
        val raw = sp.getString("history", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Hist(
                    seriesId = o.optString("seriesId"),
                    title = o.optString("title"),
                    cover = o.optString("cover"),
                    epNumber = o.optInt("epNumber"),
                    epId = o.optString("epId"),
                    ts = o.optLong("ts")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun addHistory(h: Hist) {
        val list = history().filterNot { it.seriesId == h.seriesId }.toMutableList()
        list.add(0, h)
        val arr = JSONArray()
        list.take(60).forEach {
            arr.put(JSONObject().apply {
                put("seriesId", it.seriesId); put("title", it.title); put("cover", it.cover)
                put("epNumber", it.epNumber); put("epId", it.epId); put("ts", it.ts)
            })
        }
        sp.edit().putString("history", arr.toString()).apply()
    }

    fun clearHistory() { sp.edit().remove("history").apply() }

    /** 断点续播：按分集 id 记播放位置（毫秒）。 */
    /** 起播缓冲秒数：15 / 30 / 60（开始播放前至少缓冲这么多数据）。 */
    var bufferSec: Int
        get() = sp.getInt("buffer_sec", 15)
        set(v) { sp.edit().putInt("buffer_sec", v).apply() }

    /** 播放控制栏自动隐藏秒数：5 / 10 / 0=不隐藏。 */
    var osdHideSec: Int
        get() = sp.getInt("osd_hide_sec", 5)
        set(v) { sp.edit().putInt("osd_hide_sec", v).apply() }

    fun pos(epId: String): Long = sp.getLong("pos_$epId", 0L)
    fun savePos(epId: String, ms: Long) {
        if (epId.isNotEmpty() && ms > 1500) sp.edit().putLong("pos_$epId", ms).apply()
    }

    fun favorites(): List<Fav> {
        val raw = sp.getString("favorites", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Fav(o.optString("seriesId"), o.optString("title"), o.optString("cover"))
            }
        }.getOrDefault(emptyList())
    }

    fun isFav(seriesId: String): Boolean = favorites().any { it.seriesId == seriesId }

    fun toggleFav(f: Fav): Boolean {
        val list = favorites().toMutableList()
        val exists = list.any { it.seriesId == f.seriesId }
        if (exists) list.removeAll { it.seriesId == f.seriesId } else list.add(0, f)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply { put("seriesId", it.seriesId); put("title", it.title); put("cover", it.cover) })
        }
        sp.edit().putString("favorites", arr.toString()).apply()
        return !exists
    }

    /** 本机追更列表（播放页追更按钮；不依赖账号/云端）。 */
    fun follows(): List<Fav> {
        val raw = sp.getString("follows", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Fav(o.optString("seriesId"), o.optString("title"), o.optString("cover"))
            }
        }.getOrDefault(emptyList())
    }

    fun isFollow(seriesId: String): Boolean = follows().any { it.seriesId == seriesId }

    fun toggleFollow(f: Fav): Boolean {
        val list = follows().toMutableList()
        val exists = list.any { it.seriesId == f.seriesId }
        if (exists) list.removeAll { it.seriesId == f.seriesId } else list.add(0, f)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply { put("seriesId", it.seriesId); put("title", it.title); put("cover", it.cover) })
        }
        sp.edit().putString("follows", arr.toString()).apply()
        return !exists
    }
}

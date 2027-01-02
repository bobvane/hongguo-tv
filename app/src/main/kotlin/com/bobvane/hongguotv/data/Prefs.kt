package com.bobvane.hongguotv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** 本机追更记录：稳定 rootId + 观看进度 + 上次联网比对的最新季/集快照 + 更新红点。 */
data class Follow(
    val rootId: String,
    val checkSeriesId: String,
    val title: String,
    val cover: String,
    val seasonIndex: Int = 0,
    val seasonSeriesId: String = "",
    val epNumber: Int = 0,
    val epId: String = "",
    val posMs: Long = 0L,
    val knownSeasonCount: Int = 0,
    val knownSeasonIndex: Int = 0,
    val knownEpisodeCount: Int = 0,
    val hasUpdate: Boolean = false,
    val updateLabel: String = "",
    /** v0.9.3 旧格式（仅 seriesId/title/cover）迁移而来，rootId 需在联网后升级为 Album.id。 */
    val legacy: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rootId", rootId); put("checkSeriesId", checkSeriesId)
        put("title", title); put("cover", cover)
        put("seasonIndex", seasonIndex); put("seasonSeriesId", seasonSeriesId)
        put("epNumber", epNumber); put("epId", epId); put("posMs", posMs)
        put("knownSeasonCount", knownSeasonCount); put("knownSeasonIndex", knownSeasonIndex)
        put("knownEpisodeCount", knownEpisodeCount); put("hasUpdate", hasUpdate)
        put("updateLabel", updateLabel); put("legacy", legacy)
    }

    companion object {
        fun fromJson(o: JSONObject): Follow {
            val root = o.optString("rootId")
            val series = o.optString("seriesId")
            return Follow(
                rootId = root.ifBlank { series },
                checkSeriesId = o.optString("checkSeriesId").ifBlank { series },
                title = o.optString("title"),
                cover = o.optString("cover"),
                seasonIndex = o.optInt("seasonIndex"),
                seasonSeriesId = o.optString("seasonSeriesId").ifBlank { series },
                epNumber = o.optInt("epNumber"),
                epId = o.optString("epId"),
                posMs = o.optLong("posMs"),
                knownSeasonCount = o.optInt("knownSeasonCount"),
                knownSeasonIndex = o.optInt("knownSeasonIndex"),
                knownEpisodeCount = o.optInt("knownEpisodeCount"),
                hasUpdate = o.optBoolean("hasUpdate"),
                updateLabel = o.optString("updateLabel"),
                legacy = o.optBoolean("legacy", root.isBlank())
            )
        }
    }
}

/** 单剧续播断点：每部剧只保留一个最近有效位置；看完即清除，自动连播不读取。 */
data class Resume(
    val rootId: String,
    val seasonSeriesId: String,
    val seasonIndex: Int,
    val epId: String,
    val epNumber: Int,
    val posMs: Long,
    val durationMs: Long = 0L,
    val title: String = "",
    val ts: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rootId", rootId); put("seasonSeriesId", seasonSeriesId)
        put("seasonIndex", seasonIndex); put("epId", epId); put("epNumber", epNumber)
        put("posMs", posMs); put("durationMs", durationMs); put("title", title); put("ts", ts)
    }

    companion object {
        fun fromJson(o: JSONObject) = Resume(
            rootId = o.optString("rootId"),
            seasonSeriesId = o.optString("seasonSeriesId"),
            seasonIndex = o.optInt("seasonIndex"),
            epId = o.optString("epId"),
            epNumber = o.optInt("epNumber"),
            posMs = o.optLong("posMs"),
            durationMs = o.optLong("durationMs"),
            title = o.optString("title"),
            ts = o.optLong("ts")
        )
    }
}

/** 本机存储：主题、历史、收藏、追更（不联网、无账号）。 */
object Prefs {
    /** 追更记录写入版本：供 TopBar / 我的等 Composable 订阅，红点实时联动。 */
    var followUpdateVersion by mutableStateOf(0)
        private set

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

    /** 上次追更新季/新集联网比对时间（仅成功比对后写入）。 */
    var lastFollowUpdateCheck: Long
        get() = sp.getLong("last_follow_update_check", 0L)
        set(v) { sp.edit().putLong("last_follow_update_check", v).apply() }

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
        saveHistory(list)
    }

    private fun saveHistory(list: List<Hist>) {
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
    fun removeHistory(ids: Set<String>) = saveHistory(history().filterNot { it.seriesId in ids })

    /** 断点续播：按分集 id 记播放位置（毫秒）。 */
    /** 起播缓冲秒数：15 / 30 / 60（开始播放前至少缓冲这么多数据）。 */
    var bufferSec: Int
        get() = sp.getInt("buffer_sec", 15)
        set(v) { sp.edit().putInt("buffer_sec", v).apply() }

    /** 播放控制栏自动隐藏秒数：3 / 5 / 8，默认 3；旧值（如 10 / 0）自动迁移到 3。 */
    var osdHideSec: Int
        get() = sp.getInt("osd_hide_sec", 3).let { if (it == 3 || it == 5 || it == 8) it else 3 }
        set(v) { sp.edit().putInt("osd_hide_sec", v).apply() }

    /** 单剧唯一有效断点（按 rootId / 季 seriesId / 标题匹配）；每部剧只留最后看的一条。 */
    fun resumes(): List<Resume> {
        val raw = sp.getString("resumes", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                runCatching { Resume.fromJson(arr.optJSONObject(i) ?: return@mapNotNull null) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    fun resumeFor(rootId: String, seriesId: String = "", title: String = ""): Resume? =
        resumes().firstOrNull { r ->
            val nearEnd = r.durationMs > 0 && (r.durationMs - r.posMs <= 15_000 || r.posMs >= r.durationMs * 0.95)
            !nearEnd && (
                (rootId.isNotBlank() && r.rootId == rootId) ||
                    (seriesId.isNotBlank() && r.seasonSeriesId == seriesId) ||
                    (title.isNotBlank() && r.title == title)
                )
        }

    fun saveResume(r: Resume) {
        if (r.epId.isBlank() || r.posMs <= 1500) return
        val list = resumes().toMutableList()
        list.removeAll { old ->
            (r.rootId.isNotBlank() && old.rootId == r.rootId) ||
                (r.seasonSeriesId.isNotBlank() && old.seasonSeriesId == r.seasonSeriesId) ||
                (r.title.isNotBlank() && old.title == r.title)
        }
        list.add(0, r)
        val arr = JSONArray()
        list.take(80).forEach { arr.put(it.toJson()) }
        sp.edit().putString("resumes", arr.toString()).apply()
    }

    fun clearResume(rootId: String = "", title: String = "") {
        val list = resumes().filterNot { r ->
            (rootId.isNotBlank() && r.rootId == rootId) ||
                (title.isNotBlank() && r.title == title)
        }
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString("resumes", arr.toString()).apply()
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
        saveFavorites(list)
        return !exists
    }

    private fun saveFavorites(list: List<Fav>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply { put("seriesId", it.seriesId); put("title", it.title); put("cover", it.cover) })
        }
        sp.edit().putString("favorites", arr.toString()).apply()
    }

    fun removeFavorites(ids: Set<String>) = saveFavorites(favorites().filterNot { it.seriesId in ids })
    fun clearFavorites() { sp.edit().remove("favorites").apply() }

    // ---- 本机追更 ----
    fun follows(): List<Follow> {
        val raw = sp.getString("follows", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                runCatching { Follow.fromJson(arr.optJSONObject(i) ?: return@mapNotNull null) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    fun saveFollows(list: List<Follow>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString("follows", arr.toString()).apply()
        followUpdateVersion++
    }

    /** 兼容 Album.id 与单季 seriesId；旧格式按标题兜底，避免跨季/迁移后找不到已追更。 */
    fun findFollow(albumId: String, seriesId: String, title: String = ""): Follow? =
        follows().firstOrNull { f ->
            (albumId.isNotBlank() && f.rootId == albumId) ||
                (seriesId.isNotBlank() && (f.rootId == seriesId || f.checkSeriesId == seriesId || f.seasonSeriesId == seriesId)) ||
                (f.legacy && title.isNotBlank() && f.title == title)
        }

    fun isFollow(albumId: String, seriesId: String, title: String = ""): Boolean =
        findFollow(albumId, seriesId, title) != null

    fun toggleFollow(f: Follow): Boolean {
        val list = follows().toMutableList()
        val idx = list.indexOfFirst { old ->
            (f.rootId.isNotBlank() && old.rootId == f.rootId) ||
                (f.seasonSeriesId.isNotBlank() && old.seasonSeriesId == f.seasonSeriesId) ||
                (old.legacy && f.title.isNotBlank() && old.title == f.title)
        }
        val exists = idx >= 0
        if (exists) list.removeAt(idx) else list.add(0, f)
        saveFollows(list)
        return !exists
    }

    fun removeFollows(ids: Set<String>) = saveFollows(follows().filterNot { it.rootId in ids })

    /** 播放进度更新：把已追更剧的季/集/断点写回；旧记录顺带升级 rootId 为 Album.id。 */
    fun updateFollowProgress(
        rootId: String, albumId: String, checkSeriesId: String, title: String,
        seasonIndex: Int, seasonSeriesId: String, epNumber: Int, epId: String, posMs: Long
    ) {
        val list = follows().toMutableList()
        val idx = list.indexOfFirst { f ->
            f.rootId == rootId || (albumId.isNotBlank() && f.rootId == albumId) ||
                (seasonSeriesId.isNotBlank() && (f.seasonSeriesId == seasonSeriesId || f.checkSeriesId == seasonSeriesId)) ||
                (f.legacy && title.isNotBlank() && f.title == title)
        }
        if (idx < 0) return
        val old = list[idx]
        val newRoot = if (old.legacy && albumId.isNotBlank()) albumId else old.rootId
        list[idx] = old.copy(
            rootId = newRoot,
            checkSeriesId = checkSeriesId.ifBlank { old.checkSeriesId },
            legacy = false,
            seasonIndex = seasonIndex, seasonSeriesId = seasonSeriesId,
            epNumber = epNumber, epId = epId, posMs = posMs
        )
        saveFollows(list)
    }

    fun clearFollowUpdate(rootId: String) = saveFollows(follows().map {
        if (it.rootId == rootId) it.copy(hasUpdate = false, updateLabel = "") else it
    })

    fun clearAllFollowUpdates() = saveFollows(follows().map { it.copy(hasUpdate = false, updateLabel = "") })
}

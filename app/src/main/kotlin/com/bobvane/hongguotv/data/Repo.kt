package com.bobvane.hongguotv.data

import android.content.Context
import android.util.Log
import dev.openhongguo.Album
import dev.openhongguo.ClientOptions
import dev.openhongguo.DiscoverOptions
import dev.openhongguo.Episode
import dev.openhongguo.FilterRow
import dev.openhongguo.HotSearch
import dev.openhongguo.LoginPoll
import dev.openhongguo.LoginQr
import dev.openhongguo.LoginResult
import dev.openhongguo.NewReleasePage
import dev.openhongguo.NewReleaseQuery
import dev.openhongguo.OpenhongguoClient
import dev.openhongguo.Page
import dev.openhongguo.PlaybackResult
import dev.openhongguo.Recommend
import dev.openhongguo.SearchOptions
import dev.openhongguo.Series
import dev.openhongguo.SeriesSummary
import dev.openhongguo.ShortFilterPage
import dev.openhongguo.ShortFilterQuery
import dev.openhongguo.ShortRankQuery
import dev.openhongguo.ShortRanking
import dev.openhongguo.SubscribeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 协议门面：只暴露 UI 需要的调用；实现走 openhongguo（v0.4.1 + fork 补丁，见 docs/SIGNING.md）。
 * 所有读接口都走本地缓存（Cache）：打开 App 秒开、断网用旧数据兜底；TTL 过了下次再刷新。
 */
object Repo {
    @Volatile private var client: OpenhongguoClient? = null
    @Volatile private var builtCookie: String? = null
    private var appCtx: Context? = null

    /** 后台刷新用的协程域（不阻塞 UI，也不占用页面生命周期）。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshing = ConcurrentHashMap<String, Boolean>()
    private var tickerStarted = false

    /** 数据版本：后台刷新成功 / 每 10 秒轮询时 +1，页面据此重新读取缓存目录（秒级刷新）。 */
    var dataVersion by mutableStateOf(0)
        private set

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        Cache.init(ctx)
        Cache.pruneOld()
        PlayCache.housekeeping(ctx)
        ensureClient()
        if (!tickerStarted) {
            tickerStarted = true
            scope.launch {
                while (isActive) {
                    delay(10_000)
                    // 每 10 秒让页面重新读一次缓存目录：有就显示，过期的顺手后台刷新
                    dataVersion = dataVersion + 1
                }
            }
        }
    }

    /** 登录/退出后调用：按当前 Prefs.sessionCookie 重建客户端。 */
    fun sessionChanged() = synchronized(this) { client = null; ensureClient() }

    private fun ensureClient(): OpenhongguoClient {
        val ctx = appCtx ?: error("Repo 未初始化")
        val cookie = Prefs.sessionCookie
        val cur = client
        if (cur != null && builtCookie == cookie) return cur
        synchronized(this) {
            val c2 = client
            if (c2 != null && builtCookie == cookie) return c2
            val c = OpenhongguoClient.create(
                ctx,
                ClientOptions(
                    retryAttempts = 2,
                    deviceResets = 2,
                    sessionCookie = cookie.takeIf { it.isNotBlank() },
                    logger = { Log.d("ohg", it) }
                )
            )
            client = c
            builtCookie = cookie
            return c
        }
    }

    private fun c(): OpenhongguoClient = ensureClient()

    // ---------------- 缓存 ----------------

    /**
     * 缓存优先 + 后台刷新（stale-while-revalidate）：
     *  - 缓存新（TTL 内）：直接返回，不发网络请求；
     *  - 缓存旧：立即返回旧内容（页面秒开、断网也能看），同时后台拉新并写回缓存，
     *    成功后 dataVersion+1 让页面自动刷新；
     *  - 完全没有缓存：才同步等网络，失败抛错（页面显示重试）。
     */
    private suspend fun <T> cached(
        key: String,
        ttlMs: Long,
        toJson: (T) -> String,
        fromJson: (String) -> T,
        fetch: suspend () -> T
    ): T {
        Cache.get(key, ttlMs)?.let { txt ->
            val v = runCatching { fromJson(txt) }.getOrNull()
            if (v != null) return v
        }
        val staleTxt = Cache.getStale(key)
        if (staleTxt != null) {
            val old = runCatching { fromJson(staleTxt) }.getOrNull()
            if (old != null) {
                refreshAsync(key, toJson, fromJson, fetch)
                return old
            }
        }
        val v = fetch()
        runCatching { Cache.put(key, toJson(v)) }
        return v
    }

    /** 后台刷新某个缓存键（同一键同时只会有一次请求）。 */
    private fun <T> refreshAsync(key: String, toJson: (T) -> String, fromJson: (String) -> T, fetch: suspend () -> T) {
        if (refreshing.putIfAbsent(key, true) != null) return
        scope.launch {
            try {
                val v = fetch()
                Cache.put(key, toJson(v))
                dataVersion = dataVersion + 1
            } catch (_: Throwable) {
                // 网络失败保持旧缓存，不打扰页面
            } finally {
                refreshing.remove(key)
            }
        }
    }

    /** 单条缓存最多保留前 30 张卡片（参考爱奇异找剧页把 EPG 裁到 15 条），防止缓存膨胀。 */
    private fun trimItems(json: String, max: Int = 30): String = runCatching {
        val o = JSONObject(json)
        val arr = o.optJSONArray("items")
        if (arr != null && arr.length() > max) {
            val n = JSONArray()
            for (i in 0 until max) n.put(arr.get(i))
            o.put("items", n)
        }
        o.toString()
    }.getOrDefault(json)

    private fun pageToJson(p: Page<SeriesSummary>): String {
        val o = JSONObject()
        val arr = JSONArray()
        p.items.take(30).forEach { arr.put(it.toJson()) }
        o.put("items", arr)
        o.put("cursor", p.cursor)
        o.put("has_more", p.hasMore)
        return o.toString()
    }

    private fun pageFromJson(s: String): Page<SeriesSummary> {
        val o = JSONObject(s)
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = ArrayList<SeriesSummary>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { items.add(SeriesSummary.fromJson(it)) }
        }
        return Page(items = items, cursor = o.optString("cursor"), hasMore = o.optBoolean("has_more"))
    }

    // ---------------- 读接口（带缓存） ----------------

    suspend fun discover(channel: String? = null, cursor: String? = null): Page<SeriesSummary> {
        if (!cursor.isNullOrBlank()) return io { c().discover(DiscoverOptions(cursor = cursor, channel = channel)) }
        return cached(
            "discover_${channel ?: "all"}", 10 * 60_000L,
            { pageToJson(it) }, { pageFromJson(it) }
        ) { io { c().discover(DiscoverOptions(channel = channel)) } }
    }

    suspend fun search(q: String, cursor: String? = null): Page<SeriesSummary> {
        if (!cursor.isNullOrBlank()) return io { c().search(q, SearchOptions(cursor = cursor)) }
        return cached(
            "search_$q", 5 * 60_000L,
            { pageToJson(it) }, { pageFromJson(it) }
        ) { io { c().search(q, SearchOptions(cursor = null)) } }
    }

    suspend fun hotSearch(): HotSearch =
        cached("hotsearch", 30 * 60_000L, { it.toJson().toString() }, { HotSearch.fromJson(JSONObject(it)) }) {
            io { c().hotSearch() }
        }

    suspend fun shortRank(content: String? = null, board: String? = null, cursor: String? = null): ShortRanking {
        if (!cursor.isNullOrBlank()) return io { c().shortRank(ShortRankQuery(content = content, board = board, cursor = cursor)) }
        return cached(
            "rank_${content.orEmpty()}_${board.orEmpty()}", 10 * 60_000L,
            { trimItems(it.toJson().toString()) }, { ShortRanking.fromJson(JSONObject(it)) }
        ) { io { c().shortRank(ShortRankQuery(content = content, board = board, cursor = null)) } }
    }

    suspend fun shortFilterPanel(genre: String = ""): List<FilterRow> =
        cached(
            "filterpanel_${genre.ifBlank { "all" }}", 48 * 3600_000L,
            { rows -> JSONArray(rows.map { it.toJson() }).toString() },
            { s -> val a = JSONArray(s); (0 until a.length()).map { FilterRow.fromJson(a.getJSONObject(it)) } }
        ) { io { c().shortFilterPanel(genre) } }

    suspend fun shortFilter(selections: Map<String, List<String>>?, cursor: String? = null): ShortFilterPage {
        if (!cursor.isNullOrBlank()) return io { c().shortFilter(ShortFilterQuery(selections = selections, cursor = cursor)) }
        val selKey = selections?.toSortedMap()?.entries?.joinToString("&") { (k, v) -> "$k:${v.sorted().joinToString(",")}" }
            ?: "default"
        return cached(
            "filter_$selKey", 48 * 3600_000L, // 找剧筛选结果：参考爱奇艺 48 小时
            { trimItems(it.toJson().toString()) }, { ShortFilterPage.fromJson(JSONObject(it)) }
        ) { io { c().shortFilter(ShortFilterQuery(selections = selections, cursor = null)) } }
    }

    suspend fun newReleases(date: String? = null): NewReleasePage =
        cached(
            "new_${date.orEmpty()}", 60 * 60_000L,
            { trimItems(it.toJson().toString()) }, { NewReleasePage.fromJson(JSONObject(it)) }
        ) { io { c().newReleases(NewReleaseQuery(date = date)) } }

    suspend fun getSeries(id: String): Series =
        cached("series_$id", 6 * 3600_000L, { it.toJson().toString() }, { Series.fromJson(JSONObject(it)) }) {
            io { c().getSeries(id) }
        }

    suspend fun listEpisodes(seriesId: String): List<Episode> =
        cached(
            "eps_$seriesId", 6 * 3600_000L,
            { eps -> JSONArray(eps.map { it.toJson() }).toString() },
            { s -> val a = JSONArray(s); (0 until a.length()).map { Episode.fromJson(a.getJSONObject(it)) } }
        ) { io { c().listEpisodes(seriesId).items } }

    suspend fun resolvePlayback(episodeId: String): PlaybackResult = io { c().resolvePlayback(episodeId) }

    /** 多季合集：返回该剧的季列表（单季剧时 seasons 只有一项）。 */
    suspend fun seasons(seriesId: String): Album =
        cached("seasons_$seriesId", 24 * 3600_000L, { it.toJson().toString() }, { Album.fromJson(JSONObject(it)) }) {
            io { c().seasons(seriesId) }
        }

    suspend fun seriesRecommend(seriesId: String): Recommend =
        cached("rec_$seriesId", 6 * 3600_000L, { it.toJson().toString() }, { Recommend.fromJson(JSONObject(it)) }) {
            io { c().seriesRecommend(seriesId) }
        }

    suspend fun resetDevice() = io { c().resetDevice() }

    // ---------------- 登录（抖音扫码） ----------------

    suspend fun loginQrStart(): LoginQr = io { c().dyQrStart() }

    suspend fun loginPoll(token: String, state: String): LoginPoll = io { c().dyQrPoll(token, state) }

    suspend fun loginBind(code: String, state: String): LoginResult = io { c().dyBind(code, state) }

    /** 保存会话并切换客户端（之后账号接口带 cookie）。 */
    fun saveSession(r: LoginResult) {
        Prefs.sessionCookie = r.cookieStr
        Prefs.userId = r.userId
        Prefs.userName = r.userName
        Prefs.userAvatar = r.avatar
        Prefs.douyinName = r.douyinName
        sessionChanged()
    }

    fun logout() {
        Prefs.logout()
        sessionChanged()
    }

    // ---------------- 账号接口（登录后） ----------------

    suspend fun userInfo(): JSONObject = io { c().userInfo() }

    suspend fun favoriteSeries(): List<SeriesSummary> = io { c().favoriteSeries() }

    suspend fun subscribeList(): List<SubscribeItem> = io { c().subscribeList() }

    suspend fun msgCount(): Int = io { c().msgCount() }

    /** 冷启动预热：后台把首页/找剧面板/首屏筛选/排行榜/新剧/热搜的首屏数据拉进缓存（进页即有内容）。 */
    fun warmup() {
        scope.launch {
            runCatching { shortFilterPanel("") }
            runCatching { discover() }
            runCatching { shortFilter(null) }
            runCatching { shortRank(null, null) }
            runCatching { newReleases(null) }
            runCatching { hotSearch() }
        }
    }

    private val ioPool = Executors.newCachedThreadPool()

    /** 网络调用统一入口：Go 绑定是阻塞调用，放到线程池里最多等 20s；超时就重置客户端（丢掉卡死的连接），下次重试会新建 SDK 客户端。 */
    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        val fut = ioPool.submit(Callable { kotlinx.coroutines.runBlocking { block() } })
        try {
            fut.get(20, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            fut.cancel(true)
            synchronized(this@Repo) { client = null; builtCookie = null }
            throw java.io.IOException("网络请求超时，请重试")
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } catch (e: InterruptedException) {
            fut.cancel(true)
            throw e
        }
    }
}

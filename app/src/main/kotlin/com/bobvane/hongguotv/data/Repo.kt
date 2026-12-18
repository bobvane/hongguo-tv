package com.bobvane.hongguotv.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import dev.openhongguo.ClientOptions
import dev.openhongguo.OpenhongguoClient
import dev.openhongguo.PlaybackResult
import dev.openhongguo.Playback
import dev.openhongguo.Page
import dev.openhongguo.SeriesSummary
import dev.openhongguo.Episode
import dev.openhongguo.Series
import dev.openhongguo.Ranking
import dev.openhongguo.ShortRanking
import dev.openhongguo.ShortRankQuery
import dev.openhongguo.RankList
import dev.openhongguo.NewReleasePage
import dev.openhongguo.NewReleaseQuery
import dev.openhongguo.HotSearch
import dev.openhongguo.Album
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 协议门面：只暴露 UI 需要的调用；实现走 openhongguo（v0.4.1 + PR30 补丁，见 docs/SIGNING.md）。 */
object Repo {
    @Volatile private var client: OpenhongguoClient? = null

    fun init(ctx: Context) {
        if (client != null) return
        synchronized(this) {
            if (client == null) {
                client = OpenhongguoClient.create(
                    ctx.applicationContext,
                    ClientOptions(
                        retryAttempts = 2,
                        deviceResets = 2,
                        logger = { Log.d("ohg", it) }
                    )
                )
            }
        }
    }

    private fun c(): OpenhongguoClient = client ?: error("Repo 未初始化")

    suspend fun discover(channel: String? = null, cursor: String? = null): Page<SeriesSummary> =
        io { c().discover(dev.openhongguo.DiscoverOptions(cursor = cursor, channel = channel)) }

    suspend fun search(q: String, cursor: String? = null): Page<SeriesSummary> =
        io { c().search(q, dev.openhongguo.SearchOptions(cursor = cursor)) }

    suspend fun hotSearch(): HotSearch = io { c().hotSearch() }

    suspend fun shortRank(content: String? = null, board: String? = null, cursor: String? = null): ShortRanking =
        io { c().shortRank(ShortRankQuery(content = content, board = board, cursor = cursor)) }

    suspend fun newReleases(date: String? = null): NewReleasePage =
        io { c().newReleases(NewReleaseQuery(date = date)) }

    /** 短剧筛选面板（分组：体裁/主题/设定/背景/排序/类型/状态/受众/时间）。 */
    suspend fun shortFilterPanel(genre: String = ""): List<dev.openhongguo.FilterRow> =
        io { c().shortFilterPanel(genre) }

    /** 按筛选条件列出短剧（selections: 分组 key → 选中的选项 value 列表）。 */
    suspend fun shortFilter(selections: Map<String, List<String>>?, cursor: String? = null) =
        io { c().shortFilter(dev.openhongguo.ShortFilterQuery(selections = selections, cursor = cursor)) }

    suspend fun getSeries(id: String): Series = io { c().getSeries(id) }

    suspend fun listEpisodes(seriesId: String): List<Episode> = io { c().listEpisodes(seriesId).items }

    suspend fun resolvePlayback(episodeId: String): PlaybackResult = io { c().resolvePlayback(episodeId) }

    /** 多季合集：返回该剧的季列表（单季剧时 seasons 只有一项）。 */
    suspend fun seasons(seriesId: String): Album = io { c().seasons(seriesId) }

    /** 相关推荐（详情页底部）。 */
    suspend fun seriesRecommend(seriesId: String): dev.openhongguo.Recommend =
        io { c().seriesRecommend(seriesId) }

    suspend fun resetDevice() = io { c().resetDevice() }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}

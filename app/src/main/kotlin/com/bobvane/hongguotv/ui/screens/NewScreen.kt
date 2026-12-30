package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CardGrid
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.TvChip
import dev.openhongguo.NewRelease
import dev.openhongguo.NewReleasePage
import dev.openhongguo.SeriesSummary
import kotlinx.coroutines.launch

private fun todayYmd(): String {
    val d = java.util.Calendar.getInstance()
    return "%04d%02d%02d".format(d.get(java.util.Calendar.YEAR), d.get(java.util.Calendar.MONTH) + 1, d.get(java.util.Calendar.DAY_OF_MONTH))
}

@Composable
fun NewScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) } // 0 新剧推荐 / 1 上新日历

    // ---- 新剧推荐（最新上架） ----
    var rItems by remember { mutableStateOf<List<SeriesSummary>>(emptyList()) }
    var rCursor by remember { mutableStateOf<String?>(null) }
    var rHasMore by remember { mutableStateOf(false) }
    var rLoading by remember { mutableStateOf(false) }
    var rMore by remember { mutableStateOf(false) }
    var rErr by remember { mutableStateOf<String?>(null) }
    var rLoaded by remember { mutableStateOf(false) }

    var rExpanded by remember { mutableStateOf(false) }

    fun loadRecommend(cursor: String?) {
        if (cursor == null && rExpanded) return // 已翻页加载更多时不自动回到第一页
        val anchor = if (cursor != null) rItems.lastOrNull()?.id else null
        scope.launch {
            if (cursor == null) { if (rItems.isEmpty()) rLoading = true; if (rItems.isEmpty()) rErr = null } else { rMore = true; rExpanded = true }
            runCatching { Repo.shortFilter(mapOf("sort" to listOf("online_time")), cursor) }
                .onSuccess { p ->
                    rItems = if (cursor == null) p.items else rItems + p.items
                    rCursor = p.cursor; rHasMore = p.hasMore; rLoaded = true; rErr = null
                    if (anchor != null) FocusBus.request("nrec:$anchor")
                }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (rItems.isEmpty()) rErr = it.message ?: it.toString() }
            rLoading = false; rMore = false
        }
    }

    // ---- 上新日历 ----
    var page by remember { mutableStateOf<NewReleasePage?>(null) }
    var date by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(Repo.dataVersion) { loadRecommend(null) }
    LaunchedEffect(retry, date, Repo.dataVersion) {
        if (page == null) err = null
        runCatching { Repo.newReleases(date) }
            .onSuccess { page = it; err = null }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (page == null) err = it.message ?: it.toString() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("新剧", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            TvChip("新剧推荐", selected = tab == 0, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { tab = 0 }
            Spacer(Modifier.width(8.dp))
            TvChip("上新日历", selected = tab == 1, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { tab = 1 }
            Spacer(Modifier.width(14.dp))
            Text(
                if (tab == 0) "按上架时间 · 最新在前" else "可预约 · 上线后这里会标「已上线」",
                fontSize = 13.sp, color = c.text3
            )
        }

        if (tab == 0) {
            when {
                rErr != null -> StateBox(rErr!!, error = true) { loadRecommend(null) }
                rLoading && rItems.isEmpty() -> StateBox("正在加载新剧推荐…")
                rLoaded && rItems.isEmpty() -> StateBox("暂无新剧")
                else -> {
                    Column(Modifier.padding(horizontal = 43.dp).padding(top = 14.dp)) {
                        CardGrid(rItems) { s ->
                            MediaCard(
                                coverUrl = s.coverUrl, title = s.title,
                                badge = s.category.takeIf { it.isNotBlank() },
                                corner = if (s.episodeCount > 0) "全 ${s.episodeCount} 集" else null,
                                onClick = { st.go(Route.Detail(s.id, s.title)) },
                                focusKey = "nrec:${s.id}"
                            )
                        }
                        if (rHasMore) {
                            TvButton(if (rMore) "加载中…" else "加载更多", onClick = { if (!rMore) loadRecommend(rCursor) }, height = 42.dp, fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else {
            val dates = page?.dates ?: emptyList()
            val today = todayYmd()
            if (dates.isNotEmpty()) {
                Row(
                    Modifier.padding(horizontal = 43.dp).padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dates.forEach { d ->
                        val on = (date ?: page?.date) == d
                        val label = (if (d == today) "今天 " else "") + if (d.length >= 8) "${d.substring(4, 6)}-${d.substring(6, 8)}" else d
                        TvChip(label, selected = on, height = 36.dp, fontSize = 14.sp, horizontalPadding = 14.dp) { date = d }
                    }
                }
            }
            when {
                err != null -> StateBox(err!!, error = true) { retry++ }
                page == null -> StateBox("正在加载上新日历…")
                page!!.items.isEmpty() -> StateBox("这一天暂无上新")
                else -> {
                    Column(Modifier.padding(top = 14.dp)) {
                        val d = date ?: page?.date ?: ""
                        val label = (if (d == today) "今天" else if (d.length >= 8) "${d.substring(4, 6)}-${d.substring(6, 8)}" else d) +
                            " · ${page!!.items.size} 部"
                        androidx.compose.foundation.layout.Row(
                            Modifier.padding(horizontal = 43.dp), verticalAlignment = Alignment.Bottom
                        ) {
                            Text(label, fontSize = 25.sp, fontWeight = FontWeight.Black, color = c.text)
                        }
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier.fillMaxWidth().height(316.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 43.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(page!!.items.size) { i ->
                                val n = page!!.items[i]
                                NewCard(n, "ncal:${n.seriesId}") { st.go(Route.Detail(n.seriesId, n.title)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun NewCard(n: NewRelease, focusKey: String? = null, onClick: () -> Unit) {
    MediaCard(
        coverUrl = n.coverUrl,
        title = n.title,
        onClick = onClick,
        focusKey = focusKey,
        badge = if (n.episodeCount > 0) "全 ${n.episodeCount} 集" else null,
        corner = if (n.online) "已上线" else "预约",
        foot = n.heat.takeIf { it.isNotBlank() },
        subtitle = n.categories.firstOrNull(),
        tags = n.categories.drop(1).take(2)
    )
}

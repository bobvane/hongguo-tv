package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CardGrid
import com.bobvane.hongguotv.ui.CircleBtn
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.atvGlass
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.TvChip
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvClickable
import kotlinx.coroutines.CancellationException
import dev.openhongguo.Episode
import dev.openhongguo.Season
import dev.openhongguo.Album
import dev.openhongguo.Series
import dev.openhongguo.SeriesSummary

@Composable
fun DetailScreen(st: AppState, r: Route.Detail) {
    val c = LocalTvColors.current
    var series by remember(r.seriesId) { mutableStateOf<Series?>(null) }
    var episodes by remember(r.seriesId) { mutableStateOf<List<Episode>?>(null) }
    var err by remember(r.seriesId) { mutableStateOf<String?>(null) }
    var retry by remember(r.seriesId) { mutableIntStateOf(0) }
    var fav by remember(r.seriesId) { mutableStateOf(Prefs.isFav(r.seriesId)) }
    var seasons by remember(r.seriesId) { mutableStateOf<List<Season>>(emptyList()) }
    var album by remember(r.seriesId) { mutableStateOf<Album?>(null) }
    var continueTarget by remember(r.seriesId, st.route) { mutableStateOf<ContinueTarget?>(null) }
    var seasonUserPicked by remember(r.seriesId) { mutableStateOf(false) }
    var epsLoading by remember(r.seriesId) { mutableStateOf(false) }
    var seasonIdx by remember(r.seriesId) { mutableIntStateOf(0) }
    var epsSeriesId by remember(r.seriesId) { mutableStateOf(r.seriesId) }
    var related by remember(r.seriesId) { mutableStateOf<List<SeriesSummary>>(emptyList()) }

    LaunchedEffect(r.seriesId, retry) {
        if (series == null) err = null
        runCatching { Repo.getSeries(r.seriesId) }
            .onSuccess { series = it; err = null }
            .onFailure { if (it is CancellationException) throw it; if (series == null) err = it.message ?: it.toString() }
        // 多季合集：拿季列表（单季剧 seasons 只有一项）
        runCatching { Repo.seriesRecommend(r.seriesId) }.onSuccess { related = it.items }
        runCatching { Repo.seasons(r.seriesId) }.onSuccess { album = it; seasons = it.seasons }
    }
    // 从整部剧的合集范围找最后一次观看的季/集/断点，而不是只看当前季 seriesId
    LaunchedEffect(series, album, st.route) {
        val s = series ?: return@LaunchedEffect
        val ct = resolveContinueTarget(album, r.seriesId, s.title)
        continueTarget = ct
        if (!seasonUserPicked && ct != null) {
            seasonIdx = ct.seasonIdx
            epsSeriesId = ct.seriesId
        } else if (!seasonUserPicked && album != null && epsSeriesId == r.seriesId) {
            val i = album!!.seasons.indexOfFirst { it.seriesId == r.seriesId }
            if (i >= 0) { seasonIdx = i; epsSeriesId = album!!.seasons[i].seriesId }
        }
    }

    var epsLoadedFor by remember { mutableStateOf("") }

    LaunchedEffect(epsSeriesId, retry) {
        val switching = epsLoadedFor != epsSeriesId
        if (switching) { episodes = null; epsLoading = true }
        runCatching { Repo.listEpisodes(epsSeriesId) }
            .onSuccess { episodes = it; epsLoadedFor = epsSeriesId }
            .onFailure { if (it is CancellationException) throw it; if (episodes == null && err == null) err = it.message ?: it.toString() }
        epsLoading = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 43.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleBtn("‹", focusKey = "top:back") { st.back() }
            Spacer(Modifier.width(12.dp))
            Text("详情", fontSize = 17.sp, color = c.text2, fontWeight = FontWeight.Bold)
        }

        when {
            err != null && series == null -> StateBox(err!!, error = true) { retry++ }
            series == null -> StateBox("正在加载…")
            else -> {
                val s = series!!
                Row(
                    Modifier.padding(horizontal = 43.dp).atvGlass(RoundedCornerShape(20.dp), 12.dp).padding(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // 竖版海报
                    Box(Modifier.width(196.dp).height(276.dp).background(c.bg2, RoundedCornerShape(18.dp))) {
                        AsyncImage(model = s.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title.ifBlank { r.title }, fontSize = 30.sp, fontWeight = FontWeight.Black,
                            color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 35.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (s.category.isNotBlank()) Chip(s.category, inverse = true)
                            s.subtitles.take(4).forEach { Chip(it) }
                            if (s.rightText.isNotBlank()) Chip(s.rightText)
                            if (s.episodeCount > 0) Text("全 ${s.episodeCount} 集", fontSize = 14.sp, color = c.text2, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                s.author.takeIf { it.isNotBlank() },
                                s.heat.takeIf { it > 0 }?.let { "热度 ${it / 10000} 万" },
                                s.playCount.takeIf { it > 0 }?.let { "播放 ${it / 10000} 万" },
                                s.followCount.takeIf { it > 0 }?.let { "收藏 ${it / 10000} 万" },
                                s.diggCount.takeIf { it > 0 }?.let { "点赞 ${it / 10000} 万" }
                            ).joinToString(" · ").ifBlank { " " },
                            fontSize = 13.sp, color = c.text2
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(s.description.ifBlank { "暂无简介" }, fontSize = 14.sp, color = c.text2,
                            maxLines = 4, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val ct = continueTarget?.takeIf { !seasonUserPicked || it.seriesId == epsSeriesId }
                            val seasonNo = seasons.getOrNull(ct?.seasonIdx ?: seasonIdx)?.index ?: ((ct?.seasonIdx ?: seasonIdx) + 1)
                            val playLabel = if (ct != null) {
                                "▶ 继续播放 " + (if (seasons.size > 1) "第 $seasonNo 季 " else "") + "第 ${ct.epNumber} 集"
                            } else "▶ 播放第 1 集"
                            TvButton(
                                playLabel,
                                onClick = {
                                    if (ct != null) {
                                        startPlay(st, ct.seriesId, s, Episode(id = ct.epId, number = ct.epNumber), ct.posMs)
                                    } else {
                                        val target = episodes?.firstOrNull() ?: return@TvButton
                                        startPlay(st, epsSeriesId, s, target)
                                    }
                                },
                                primary = true, focusKey = "detail:play", height = 48.dp, fontSize = 17.sp
                            )
                            TvButton(if (fav) "★ 已收藏" else "☆ 收藏", focusKey = "detail:fav", onClick = {
                                val now = Prefs.toggleFav(com.bobvane.hongguotv.data.Fav(s.id, s.title, s.coverUrl))
                                fav = now
                                st.showToast(if (now) "已收藏（本机）" else "已取消收藏")
                            }, height = 48.dp, fontSize = 16.sp)
                            TvButton("🔔 预约", focusKey = "detail:reserve", onClick = { st.showToast("预约（首版预留）") }, height = 48.dp, fontSize = 16.sp)
                            TvButton("↓ 下载", focusKey = "detail:download", onClick = { st.showToast("下载（首版预留）") }, height = 48.dp, fontSize = 16.sp)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Column(Modifier.padding(horizontal = 43.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("选集", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "共 ${episodes?.size ?: 0} 集" + if (seasons.size > 1) " · 共 ${seasons.size} 季" else "",
                            fontSize = 13.sp, color = c.text3
                        )
                        if (seasons.size > 1) {
                            Spacer(Modifier.width(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                seasons.forEachIndexed { idx, sn ->
                                    TvChip(
                                        seasonLabel(sn),
                                        selected = idx == seasonIdx, height = 34.dp, fontSize = 13.sp, horizontalPadding = 13.dp
                                    ) {
                                        if (idx != seasonIdx) {
                                            seasonUserPicked = true
                                            seasonIdx = idx
                                            epsSeriesId = sn.seriesId
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                val eps = episodes
                if (epsLoading || eps == null) {
                    StateBox("正在加载分集…")
                } else if (eps.isEmpty()) {
                    // 这一季还没有剧集（未更新/停更）：直接给提示，不转圈
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("敬请期待！", fontSize = 22.sp, fontWeight = FontWeight.Black, color = c.text2)
                        Spacer(Modifier.height(6.dp))
                        Text("这一季还没有更新剧集", fontSize = 13.sp, color = c.text3)
                    }
                } else {
                    Column(Modifier.padding(horizontal = 43.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        eps.chunked(12).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { e ->
                                    TvChip(
                                        "${e.number}", selected = continueTarget?.takeIf { it.seriesId == epsSeriesId }?.epId == e.id,
                                        width = 64.dp, height = 40.dp, fontSize = 15.sp,
                                        shape = RoundedCornerShape(10.dp), horizontalPadding = 0.dp
                                    ) { startPlay(st, epsSeriesId, s, e) }
                                }
                            }
                        }
                    }
                }
                if (related.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "相关推荐", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = c.text,
                        modifier = Modifier.padding(horizontal = 43.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.padding(horizontal = 43.dp)) {
                        CardGrid(related.take(14)) { x ->
                            MediaCard(
                                coverUrl = x.coverUrl, title = x.title,
                                badge = x.category.takeIf { it.isNotBlank() },
                                corner = if (x.episodeCount > 0) "全 ${x.episodeCount} 集" else null,
                                onClick = { st.go(Route.Detail(x.id, x.title)) },
                                focusKey = "rel:${x.id}"
                            )
                        }
                    }
                }
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}

@Composable
private fun Chip(text: String, inverse: Boolean = false) {
    val c = LocalTvColors.current
    Box(
        Modifier.height(28.dp)
            .background(if (inverse) c.inverse else c.chip, RoundedCornerShape(50))
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (inverse) c.inverseFg else c.chipFg)
    }
}

/** 季标签：第 N 季 · X 集 / 已完结 / （未更新） */
internal fun seasonLabel(sn: Season): String {
    val ended = sn.status.value == 1
    return "第 ${sn.index} 季" + when {
        sn.episodeCount > 0 && ended -> " · ${sn.episodeCount} 集 · 已完结"
        sn.episodeCount > 0 -> " · ${sn.episodeCount} 集"
        ended -> " · 已完结"
        else -> "（未更新）"
    }
}

private fun startPlay(st: AppState, seriesId: String, s: Series, e: Episode, resumeMs: Long = 0L) {
    Prefs.addHistory(Hist(seriesId, s.title, s.coverUrl, e.number, e.id, System.currentTimeMillis()))
    st.go(Route.Play(seriesId, s.title, s.coverUrl, e.id, e.number, resumeMs))
}

private data class ContinueTarget(
    val seasonIdx: Int, val seriesId: String, val epId: String, val epNumber: Int, val posMs: Long
)

/** 按 whole-album 范围解析「继续播放」：优先单剧断点，其次本机追更进度，最后观看历史。 */
private fun resolveContinueTarget(album: Album?, entrySeriesId: String, title: String): ContinueTarget? {
    val sns = album?.seasons.orEmpty()
    val snIds = (sns.map { it.seriesId } + entrySeriesId).toSet()
    val rootId = album?.id?.ifBlank { entrySeriesId } ?: entrySeriesId
    val idxOf: (String) -> Int = { sid ->
        val i = sns.indexOfFirst { it.seriesId == sid }
        if (i >= 0) i else maxOf(sns.indexOfFirst { it.index == 1 }, 0)
    }
    Prefs.resumeFor(rootId, entrySeriesId, title)?.takeIf { it.epId.isNotBlank() }?.let { r ->
        return ContinueTarget(idxOf(r.seasonSeriesId), r.seasonSeriesId.ifBlank { entrySeriesId }, r.epId, r.epNumber, r.posMs)
    }
    Prefs.follows().firstOrNull { f ->
        f.rootId == rootId || f.title == title || f.seasonSeriesId in snIds || f.checkSeriesId in snIds
    }?.takeIf { it.epId.isNotBlank() }?.let { f ->
        return ContinueTarget(
            if (f.seasonIndex > 0) maxOf(f.seasonIndex - 1, 0) else idxOf(f.seasonSeriesId),
            f.seasonSeriesId.ifBlank { f.checkSeriesId }, f.epId, f.epNumber, 0L
        )
    }
    Prefs.history().firstOrNull { it.seriesId in snIds || (title.isNotBlank() && it.title == title) }
        ?.takeIf { it.epId.isNotBlank() }?.let { h ->
            return ContinueTarget(idxOf(h.seriesId), h.seriesId, h.epId, h.epNumber, 0L)
        }
    return null
}

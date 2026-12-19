package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.TvChip
import com.bobvane.hongguotv.ui.tvClickable
import dev.openhongguo.FilterOption
import dev.openhongguo.FilterRow
import dev.openhongguo.HotSearch
import dev.openhongguo.SeriesSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 筛选行展示顺序（与桌面客户端一致）：体裁单独做顶部 tab，其余按此顺序。 */
private val ROW_ORDER = listOf(
    "category_dim_art_style", "category_dim_theme", "category_dim_role", "category_dim_epoch",
    "sort", "gender", "creation_status", "update_status", "online_time", "content_type"
)

private fun rowLabel(name: String): String = name.removePrefix("全部")

/** 把一行选项按可用宽度贪心折成多行（CJK 约 1 字 = 13dp）。 */
private fun wrapOptions(opts: List<FilterOption>, maxWidthDp: Float = 1760f): List<List<FilterOption>> {
    val rows = mutableListOf<List<FilterOption>>()
    var cur = mutableListOf<FilterOption>()
    var w = 0f
    for (o in opts) {
        val cw = o.name.length * 13f + 26f + 8f
        if (w + cw > maxWidthDp && cur.isNotEmpty()) {
            rows.add(cur); cur = mutableListOf(); w = 0f
        }
        cur.add(o); w += cw
    }
    if (cur.isNotEmpty()) rows.add(cur)
    return rows
}

@Composable
fun FindScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) } // 0 搜索 / 1 筛选

    // ---- 搜索 ----
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var sItems by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var hot by remember { mutableStateOf<HotSearch?>(null) }
    var sErr by remember { mutableStateOf<String?>(null) }
    var sLoading by remember { mutableStateOf(false) }

    // ---- 筛选 ----
    var rows by remember { mutableStateOf<List<FilterRow>>(emptyList()) }
    var genre by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fItems by remember { mutableStateOf<List<SeriesSummary>>(emptyList()) }
    var fCursor by remember { mutableStateOf<String?>(null) }
    var fHasMore by remember { mutableStateOf(false) }
    var fLoading by remember { mutableStateOf(false) }
    var fMore by remember { mutableStateOf(false) }
    var fErr by remember { mutableStateOf<String?>(null) }

    var fExpanded by remember { mutableStateOf(false) }
    var lastSel by remember { mutableStateOf<Map<String, String>?>(null) }

    LaunchedEffect(mode, Repo.dataVersion) {
        if (mode == 0) runCatching { Repo.hotSearch() }.onSuccess { hot = it }
        if (mode == 1) runCatching { Repo.shortFilterPanel(genre) }.onSuccess { rows = it }
    }

    // 体裁 tab 变了 → 折叠已展开的行，重新拉该体裁的筛选面板
    LaunchedEffect(genre) { expanded = emptySet() }

    // 条件变化 → 自动重查（防抖）；缓存优先，网络刷新后自动更新
    LaunchedEffect(mode, sel, Repo.dataVersion) {
        if (mode != 1) return@LaunchedEffect
        val changed = sel != lastSel
        if (changed) { fExpanded = false; delay(180); fLoading = true; fErr = null }
        if (fExpanded && !changed) return@LaunchedEffect
        val q = if (sel.isEmpty()) null else sel.mapValues { listOf(it.value) }
        runCatching { Repo.shortFilter(q, null) }
            .onSuccess { p -> fItems = p.items; fCursor = p.cursor; fHasMore = p.hasMore; fErr = null; lastSel = sel }
            .onFailure { if (changed || fItems.isEmpty()) { fErr = it.message ?: it.toString(); fItems = emptyList(); fHasMore = false } }
        fLoading = false
    }

    fun loadMore() {
        val cur = fCursor ?: return
        val q = if (sel.isEmpty()) null else sel.mapValues { listOf(it.value) }
        scope.launch {
            fMore = true; fExpanded = true
            runCatching { Repo.shortFilter(q, cur) }
                .onSuccess { p -> fItems = fItems + p.items; fCursor = p.cursor; fHasMore = p.hasMore }
                .onFailure { st.showToast("加载失败：${it.message}") }
            fMore = false
        }
    }

    fun runSearch(q: String) {
        val qq = q.trim()
        if (qq.isEmpty()) return
        query = qq; submitted = qq; mode = 0
        scope.launch {
            sLoading = true; sErr = null
            runCatching { Repo.search(qq).items }
                .onSuccess { sItems = it }
                .onFailure { sErr = it.message ?: it.toString(); sItems = null }
            sLoading = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)

        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("找剧", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            TvChip("搜索", selected = mode == 0, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { mode = 0 }
            Spacer(Modifier.width(8.dp))
            TvChip("筛选", selected = mode == 1, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { mode = 1 }
            Spacer(Modifier.width(18.dp))
            if (mode == 0) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = c.text, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(c.text),
                    modifier = Modifier.weight(1f).height(44.dp),
                    decorationBox = { inner ->
                        Row(
                            Modifier.fillMaxSize().tvClickable(RoundedCornerShape(50)) { }
                                .background(c.chip).padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("⌕", fontSize = 18.sp, color = c.text3)
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text("输入剧名 / 关键词（用遥控器数字键或手机输入）", fontSize = 15.sp, color = c.text3)
                                }
                                inner()
                            }
                        }
                    }
                )
                Spacer(Modifier.width(10.dp))
                TvButton("搜索", onClick = { runSearch(query) }, primary = true, height = 44.dp)
                Spacer(Modifier.width(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ResBadge()
                    Spacer(Modifier.width(6.dp))
                    Text("搜索输入法", fontSize = 12.sp, color = c.text3)
                }
            } else {
                Text(
                    if (sel.isEmpty()) "未选条件时显示默认推荐" else "已选 ${sel.size} 项",
                    fontSize = 13.sp, color = c.text3
                )
                Spacer(Modifier.width(10.dp))
                TvChip("清空条件", height = 36.dp, fontSize = 13.sp, horizontalPadding = 14.dp) {
                    sel = emptyMap(); expanded = emptySet()
                }
            }
        }

        if (mode == 0) {
            val chips = hot?.let { hs ->
                (hs.guesses.map { it.title } + hs.boards.flatMap { b -> b.items.map { it.title } }).distinct().take(16)
            } ?: emptyList()
            if (chips.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 43.dp).padding(top = 14.dp)) {
                    Text("热搜", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    chips.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            row.forEach { kw ->
                                TvChip(
                                    text = if (kw.length > 8) kw.take(8) + "…" else kw,
                                    height = 36.dp, fontSize = 14.sp, horizontalPadding = 14.dp
                                ) { runSearch(kw) }
                            }
                        }
                    }
                }
            }
            when {
                sLoading -> StateBox("正在搜索「$submitted」…")
                sErr != null -> StateBox(sErr!!, error = true)
                sItems != null && sItems!!.isEmpty() -> StateBox("没有找到「$submitted」相关的剧")
                sItems != null -> {
                    val list = sItems!!
                    Column(Modifier.padding(horizontal = 43.dp).padding(top = 18.dp)) {
                        Text("「$submitted」的结果 · ${list.size} 部", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                        Spacer(Modifier.height(10.dp))
                        list.chunked(7).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                                row.forEach { s ->
                                    MediaCard(
                                        coverUrl = s.coverUrl, title = s.title,
                                        badge = s.category.takeIf { it.isNotBlank() },
                                        corner = if (s.episodeCount > 0) "全 ${s.episodeCount} 集" else null,
                                        onClick = { st.go(Route.Detail(s.id, s.title)) }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        } else {
            // ---------------- 筛选 ----------------
            val genreRow = rows.firstOrNull { it.key == "genre" }
            val otherRows = rows.filter { it.key != "genre" }.sortedWith(
                compareBy({ ROW_ORDER.indexOf(it.key).let { i -> if (i < 0) 99 else i } }, { it.key })
            )

            if (genreRow != null) {
                Row(
                    Modifier.padding(horizontal = 43.dp).padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("体裁", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.text2, modifier = Modifier.width(78.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvChip("全部", selected = genre.isEmpty(), height = 36.dp, fontSize = 14.sp, horizontalPadding = 18.dp) {
                            if (genre.isNotEmpty()) { genre = ""; sel = sel - "genre" }
                        }
                        genreRow.options.forEach { opt ->
                            TvChip(opt.name, selected = genre == opt.value, height = 36.dp, fontSize = 14.sp, horizontalPadding = 18.dp) {
                                if (genre != opt.value) {
                                    genre = opt.value
                                    sel = (sel - "category_dim_theme" - "category_dim_role" - "category_dim_epoch" - "category_dim_art_style") + ("genre" to opt.value)
                                }
                            }
                        }
                    }
                }
            }

            Column(Modifier.padding(horizontal = 43.dp).padding(top = 10.dp)) {
                if (rows.isEmpty()) {
                    Text("正在加载筛选项…", fontSize = 14.sp, color = c.text3)
                }
                otherRows.forEach { row ->
                    val cur = sel[row.key]
                    val showAll = row.key in expanded
                    val shown = if (showAll) row.options else row.options.take(12)
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Text(
                            rowLabel(row.name), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.text2,
                            modifier = Modifier.width(78.dp).padding(top = 7.dp)
                        )
                        Column {
                            val allOpts: List<FilterOption> = listOf(FilterOption(name = "全部", value = "")) + shown
                            wrapOptions(allOpts).forEachIndexed { lineIdx, line ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                                    line.forEach { opt ->
                                        val isAll = opt.value == "" && opt.name == "全部"
                                        val on = if (isAll) cur == null else cur == opt.value
                                        TvChip(opt.name, selected = on, height = 34.dp, fontSize = 13.sp, horizontalPadding = 13.dp) {
                                            sel = if (isAll || on) sel - row.key else sel + (row.key to opt.value)
                                        }
                                    }
                                    if (lineIdx == wrapOptions(allOpts).lastIndex) {
                                        if (row.options.size > 12) {
                                            TvChip(
                                                if (showAll) "收起" else "更多 ${row.options.size}",
                                                height = 34.dp, fontSize = 13.sp, horizontalPadding = 13.dp,
                                                focusKey = "find:row:${row.key}:expand"
                                            ) {
                                                expanded = if (showAll) expanded - row.key else expanded + row.key
                                                FocusBus.request("find:row:${row.key}:expand")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when {
                fErr != null -> StateBox(fErr!!, error = true)
                fLoading && fItems.isEmpty() -> StateBox("正在筛选…")
                fItems.isEmpty() && !fLoading -> StateBox("没有符合条件的短剧，换个条件试试")
                else -> {
                    Column(Modifier.padding(horizontal = 43.dp).padding(top = 8.dp)) {
                        Text("筛选结果 · 已加载 ${fItems.size} 部", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                        Spacer(Modifier.height(10.dp))
                        fItems.chunked(7).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                                row.forEach { s ->
                                    MediaCard(
                                        coverUrl = s.coverUrl, title = s.title,
                                        badge = s.category.takeIf { it.isNotBlank() },
                                        corner = if (s.episodeCount > 0) "全 ${s.episodeCount} 集" else null,
                                        onClick = { st.go(Route.Detail(s.id, s.title)) }
                                    )
                                }
                            }
                        }
                        if (fHasMore) {
                            TvButton(
                                if (fMore) "加载中…" else "加载更多",
                                onClick = { if (!fMore) loadMore() },
                                height = 42.dp, fontSize = 15.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

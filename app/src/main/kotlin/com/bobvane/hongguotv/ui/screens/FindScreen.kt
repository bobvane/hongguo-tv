package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.FocusInk
import com.bobvane.hongguotv.ui.FocusYellow
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvFocusOn
import dev.openhongguo.FilterOption
import dev.openhongguo.FilterRow
import dev.openhongguo.SeriesSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 筛选行展示顺序（对齐桌面端）：体裁 → 画风 → 主题 → 设定 → 背景 → 排序 → 受众 → 状态 → 时间。 */
private val ROW_ORDER = listOf(
    "genre", "category_dim_art_style", "category_dim_theme", "category_dim_role", "category_dim_epoch",
    "sort", "gender", "creation_status", "update_status", "online_time"
)

private fun rowLabel(name: String): String = name.removePrefix("全部")

/** 参考图默认「全部」体裁下也应有 状态 行（API 该组合未返回，补一行同值选项）。 */
private fun withSynthStatus(rows: List<FilterRow>): List<FilterRow> {
    if (rows.isEmpty()) return rows
    val hasStatus = rows.any { it.key == "creation_status" || it.key == "update_status" }
    if (hasStatus) return rows
    val synth = FilterRow(
        key = "creation_status", name = "全部状态",
        options = listOf(
            FilterOption(name = "已完结", value = "creation_status_0"),
            FilterOption(name = "连载中", value = "creation_status_1"),
        )
    )
    return rows + synth
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChip(text: String, selected: Boolean, focusKey: String, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val f = tvFocusOn(RoundedCornerShape(50), focusKey, onClick)
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.then(f.modifier).clip(shape)
            .background(
                when {
                    f.focused -> FocusYellow
                    selected -> c.surface
                    else -> Color.Transparent
                }
            )
            .then(if (selected && !f.focused) Modifier.border(1.dp, c.accent, shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = when {
                f.focused -> FocusInk
                selected -> c.accent
                else -> c.text2
            },
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FindScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()

    // ---- 搜索（右上角） ----
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var sItems by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var sErr by remember { mutableStateOf<String?>(null) }
    var sLoading by remember { mutableStateOf(false) }
    var sExpanded by remember { mutableStateOf(false) }

    // ---- 筛选面板 ----
    var rows by remember { mutableStateOf<List<FilterRow>?>(null) }
    var collapsed by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val genre = sel["genre"] ?: ""

    // ---- 筛选结果 ----
    var fItems by remember { mutableStateOf<List<SeriesSummary>>(emptyList()) }
    var fCursor by remember { mutableStateOf<String?>(null) }
    var fHasMore by remember { mutableStateOf(false) }
    var fLoading by remember { mutableStateOf(false) }
    var fMore by remember { mutableStateOf(false) }
    var fErr by remember { mutableStateOf<String?>(null) }
    var fExpanded by remember { mutableStateOf(false) }
    var lastQueryKey by remember { mutableStateOf<String?>(null) }

    // 面板随体裁切换 + 缓存刷新
    LaunchedEffect(genre, Repo.dataVersion) {
        runCatching { Repo.shortFilterPanel(genre) }.onSuccess { rows = it }
    }

    // 条件变化 / 缓存刷新 → 重读（缓存优先）
    LaunchedEffect(sel, Repo.dataVersion) {
        val key = sel.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
        val changed = lastQueryKey != null && lastQueryKey != key
        if (lastQueryKey == null || changed) {
            fExpanded = false; fLoading = true; fErr = null
            if (changed) { fItems = emptyList(); fCursor = null; fHasMore = false }
            delay(160)
        }
        if (fExpanded && !changed) return@LaunchedEffect
        val q = if (sel.isEmpty()) null else sel.mapValues { listOf(it.value) }
        runCatching { Repo.shortFilter(q, null) }
            .onSuccess { p -> fItems = p.items; fCursor = p.cursor; fHasMore = p.hasMore; fErr = null; lastQueryKey = key }
            .onFailure { if (fItems.isEmpty() || changed) { fErr = it.message ?: it.toString(); if (fItems.isEmpty()) { fHasMore = false } } }
        fLoading = false
    }

    // 搜索（缓存优先 + 刷新）
    LaunchedEffect(submitted, Repo.dataVersion) {
        val q = submitted.trim()
        if (q.isEmpty()) { sItems = null; sErr = null; return@LaunchedEffect }
        if (sItems == null) sLoading = true
        runCatching { Repo.search(q).items }
            .onSuccess { sItems = it; sErr = null }
            .onFailure { if (sItems == null) sErr = it.message ?: it.toString() }
        sLoading = false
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

    fun pickGenre(g: String) {
        // 体裁变了：面板和分类 id 都会变，清掉体裁外的分类条件，只保留排序/受众/状态/时间
        val keep = sel.filterKeys { it in setOf("sort", "gender", "creation_status", "update_status", "online_time") }
        sel = if (g.isEmpty()) keep else keep + ("genre" to g)
        FocusBus.request("find:genre:${g.ifEmpty { "all" }}")
    }

    fun pick(key: String, value: String, focusKey: String) {
        sel = if (value.isEmpty()) sel - key else sel + (key to value)
        FocusBus.request(focusKey)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)

        // 标题 + 右上角搜索框
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("找剧", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.weight(1f))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = c.text),
                cursorBrush = SolidColor(c.text),
                modifier = Modifier.width(330.dp).height(40.dp),
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                            .background(c.surface)
                            .border(1.dp, c.line, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text("输入剧名 / 关键词", fontSize = 14.sp, color = c.text3)
                        }
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(8.dp))
            // 搜索按钮（红底白字）
            val sf = tvFocusOn(RoundedCornerShape(8.dp), "find:searchbtn") {
                submitted = query.trim()
                FocusBus.request("find:searchbtn")
            }
            Box(
                Modifier.then(sf.modifier).height(40.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (sf.focused) FocusYellow else c.accent)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("搜索", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (sf.focused) FocusInk else Color.White)
            }
        }

        // 收起 / 展开 + 筛选面板
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            val cf = tvFocusOn(RoundedCornerShape(50), "find:collapse") {
                collapsed = !collapsed
                FocusBus.request("find:collapse")
            }
            Box(Modifier.then(cf.modifier).clip(RoundedCornerShape(50)).background(if (cf.focused) FocusYellow else Color.Transparent).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text(
                    if (collapsed) "展开筛选 ▾" else "收起 ▴",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = if (cf.focused) FocusInk else c.accent
                )
            }
        }

        if (!collapsed) {
            val panel = withSynthStatus(rows ?: emptyList())
                .sortedBy { r -> ROW_ORDER.indexOf(r.key).let { if (it < 0) 99 else it } }
            Column(Modifier.padding(horizontal = 43.dp).padding(top = 4.dp)) {
                if (rows == null) {
                    Text("正在加载筛选项…", fontSize = 13.sp, color = c.text3, modifier = Modifier.padding(vertical = 8.dp))
                }
                panel.forEach { row ->
                    val cur = sel[row.key]
                    val isSort = row.key == "sort"
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Top) {
                        Text(
                            rowLabel(row.name), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.text2,
                            modifier = Modifier.width(60.dp).padding(top = 6.dp)
                        )
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            // 「全部」选项（排序行是「推荐」，即默认不传 sort）
                            val allLabel = if (isSort) "推荐" else "全部"
                            val allSelected = if (isSort) cur == null else cur == null
                            val fkAll = if (row.key == "genre") "find:genre:all" else "find:${row.key}:all"
                            FilterChip(allLabel, allSelected, fkAll) {
                                if (row.key == "genre") pickGenre("") else pick(row.key, "", fkAll)
                            }
                            row.options.forEach { opt ->
                                val fk = if (row.key == "genre") "find:genre:${opt.value}" else "find:${row.key}:${opt.value}"
                                FilterChip(opt.name, cur == opt.value, fk) {
                                    if (row.key == "genre") pickGenre(opt.value) else pick(row.key, opt.value, fk)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 搜索结果（有搜索词时优先展示）
        if (submitted.isNotBlank()) {
            when {
                sErr != null -> StateBox(sErr!!, error = true)
                sLoading && sItems == null -> StateBox("正在搜索「$submitted」…")
                sItems != null && sItems!!.isEmpty() -> StateBox("没有找到「$submitted」相关的剧")
                sItems != null -> {
                    val list = sItems!!
                    Column(Modifier.padding(horizontal = 43.dp).padding(top = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("「$submitted」搜索结果 · ${list.size} 部", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                            Spacer(Modifier.width(12.dp))
                            TvButton("退出搜索", onClick = { submitted = ""; query = ""; FocusBus.request("find:searchbtn") }, height = 34.dp, fontSize = 13.sp)
                        }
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
                    Spacer(Modifier.height(18.dp))
                }
            }
        } else {
            // 筛选结果
            when {
                fErr != null -> StateBox(fErr!!, error = true)
                fLoading && fItems.isEmpty() -> StateBox("正在筛选…")
                fItems.isEmpty() && !fLoading -> StateBox("没有符合条件的短剧，换个条件试试")
                else -> {
                    Column(Modifier.padding(horizontal = 43.dp).padding(top = 10.dp)) {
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

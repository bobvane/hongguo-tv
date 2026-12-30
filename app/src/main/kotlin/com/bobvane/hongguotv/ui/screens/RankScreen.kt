package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.FocusInk
import com.bobvane.hongguotv.ui.tvFocusOn
import com.bobvane.hongguotv.ui.FocusYellow
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.TvChip
import com.bobvane.hongguotv.ui.tvFocus
import dev.openhongguo.RankBoard
import dev.openhongguo.RankContent
import dev.openhongguo.RankItem
import kotlinx.coroutines.launch

private const val ACTOR_CONTENT = "ranklist_celebrity"
private const val ACTOR_BOARD = "ranklist_series_actor"

@Composable
fun RankScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    var contents by remember { mutableStateOf<List<RankContent>>(emptyList()) }
    var contentId by remember { mutableStateOf<String?>(null) }
    var boardId by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<RankItem>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        if (contents.isNotEmpty()) return@LaunchedEffect
        err = null; loading = true
        runCatching { Repo.shortRank(null, null) }
            .onSuccess { r ->
                val list = r.contents.toMutableList()
                if (list.none { it.id == ACTOR_CONTENT }) {
                    list.add(RankContent(id = ACTOR_CONTENT, name = "演员", boards = listOf(RankBoard(id = ACTOR_BOARD, name = "演员榜"))))
                }
                contents = list
                val selC = list.firstOrNull { it.id == r.content } ?: list.firstOrNull { it.selected } ?: list.firstOrNull()
                val selB = selC?.boards?.firstOrNull { it.id == r.board } ?: selC?.boards?.firstOrNull()
                if (selC != null) {
                    contentId = selC.id
                    boardId = selB?.id
                }
                items = r.items; cursor = r.cursor; hasMore = r.hasMore
            }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; err = it.message ?: it.toString() }
        loading = false
    }

    var shownKey by remember { mutableStateOf("") }
    var rankExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(contentId, boardId, retry, Repo.dataVersion) {
        val cid = contentId ?: return@LaunchedEffect
        val bid = boardId ?: return@LaunchedEffect
        val key = "$cid|$bid"
        val switching = shownKey != key
        if (switching) {
            items = emptyList(); hasMore = false; cursor = null
            rankExpanded = false; loading = true; err = null
        }
        if (!switching && rankExpanded) return@LaunchedEffect // 已翻页时不自动回到第一页
        runCatching { Repo.shortRank(cid, bid) }
            .onSuccess { r ->
                items = r.items; cursor = r.cursor; hasMore = r.hasMore; err = null
                shownKey = key
            }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (items.isEmpty()) { err = it.message ?: it.toString(); hasMore = false } }
        loading = false
    }

    fun loadMore() {
        val cur = cursor ?: return
        val cid = contentId ?: return
        val bid = boardId ?: return
        val anchor = items.lastOrNull()?.let { it.let { x -> rankKey(items.size - 1, x) } }
        scope.launch {
            more = true; rankExpanded = true
            runCatching { Repo.shortRank(cid, bid, cur) }
                .onSuccess { r ->
                    items = items + r.items; cursor = r.cursor; hasMore = r.hasMore
                    // 加载后焦点回到上一批的最后一个，不跑丢
                    if (anchor != null) FocusBus.request(anchor)
                }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; st.showToast("加载失败：${it.message}") }
            more = false
        }
    }

    val boards: List<RankBoard> = contents.firstOrNull { it.id == contentId }?.boards ?: emptyList()
    val isActor = contentId == ACTOR_CONTENT

    Column(Modifier.fillMaxSize()) {
        TopBar(st)
        // 顶部：标题 + 内容分类 tabs（全部/系列剧/漫剧/真人剧/AI剧/演员）
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("排行榜", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                contents.forEach { ct ->
                    TvChip(
                        ct.name, selected = ct.id == contentId, height = 38.dp, fontSize = 15.sp,
                        horizontalPadding = 16.dp, shape = RoundedCornerShape(10.dp),
                        focusKey = "rank:content:${ct.id}"
                    ) {
                        if (contentId != ct.id) {
                            contentId = ct.id
                            val bs = ct.boards
                            boardId = bs.firstOrNull()?.id
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth().weight(1f)) {
            // 左栏：榜单列表
            Column(
                Modifier.width(150.dp).fillMaxHeight().padding(start = 43.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                boards.forEach { b ->
                    val selected = b.id == boardId
                    val f = tvFocusOn(RoundedCornerShape(10.dp), "rank:board:${b.id}") { boardId = b.id }
                    Box(
                        Modifier.fillMaxWidth().then(f.modifier)
                            .background(
                                when {
                                    f.focused -> FocusYellow
                                    selected -> c.chip
                                    else -> Color.Transparent
                                }, RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            b.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = when {
                                f.focused -> FocusInk
                                selected -> c.text
                                else -> c.text2
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.width(16.dp))

            // 右栏：榜单标题 + 列表
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 43.dp)) {
                val boardName = boards.firstOrNull { it.id == boardId }?.name ?: "榜单"
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(boardName, fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.text)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (isActor) "按双周人气排序 · 演员榜" else "基于红果观看/互动以及个人兴趣排序",
                        fontSize = 12.sp, color = c.text3
                    )
                }
                Spacer(Modifier.height(8.dp))
                when {
                    err != null -> StateBox(err!!, error = true) { retry++ }
                    loading && items.isEmpty() -> StateBox("正在加载排行榜…")
                    items.isEmpty() -> StateBox("榜单暂无内容", onRetry = { retry++ })
                    isActor -> items.forEachIndexed { idx, item ->
                        ActorRow(idx, item, rankKey(idx, item))
                        Spacer(Modifier.height(8.dp))
                    }
                    else -> {
                        // Apple TV 风格 Top 3 大卡（48sp 排名数字），其余维持榜单行
                        val top3 = items.take(3)
                        if (top3.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                top3.forEachIndexed { idx, item ->
                                    val f = tvFocusOn(RoundedCornerShape(16.dp), rankKey(idx, item)) {
                                        if (item.seriesId.isNotBlank()) st.go(Route.Detail(item.seriesId, item.title))
                                    }
                                    Box(
                                        Modifier.size(200.dp, 300.dp).then(f.modifier)
                                            .shadow(if (f.focused) 26.dp else 10.dp, RoundedCornerShape(16.dp), clip = false)
                                            .clip(RoundedCornerShape(16.dp)).background(c.bg2)
                                    ) {
                                        AsyncImage(model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize())
                                        Box(Modifier.fillMaxSize().background(
                                            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))
                                        ))
                                        Text(
                                            "${item.position.takeIf { it > 0 } ?: (idx + 1)}",
                                            fontSize = 48.sp, fontWeight = FontWeight.Black, color = Color.White,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                                        )
                                        if (f.focused) Box(Modifier.fillMaxSize().border(3.dp, c.focusRing, RoundedCornerShape(16.dp)))
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        items.drop(3).forEachIndexed { di, item ->
                            val idx = di + 3
                            RankRow(idx, item, rankKey(idx, item)) {
                                if (item.seriesId.isNotBlank()) st.go(Route.Detail(item.seriesId, item.title))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                if (hasMore && items.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    TvButton(if (more) "加载中…" else "加载更多", onClick = { if (!more) loadMore() }, height = 42.dp, fontSize = 15.sp)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** 记住当前 items 属于哪个 content|board，避免切换时先闪旧数据。 */
private var itemLoadedFor: String = ""

/** 榜单条目的稳定焦点 key（加载更多后靠它把焦点送回上一批最后一个）。 */
private fun rankKey(idx: Int, item: RankItem): String =
    "rank:item:$idx:${item.seriesId.ifBlank { item.actor.ifBlank { item.title } }}"

@Composable
private fun RankRow(idx: Int, item: RankItem, focusKey: String, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(14.dp)
    val f = tvFocusOn(shape, focusKey, onClick)
    val ink = if (f.focused) FocusInk else c.text
    val ink2 = if (f.focused) FocusInk else c.text2
    Row(
        Modifier.fillMaxWidth().then(f.modifier).background(if (f.focused) FocusYellow else c.surface2, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val pos = item.position.takeIf { it > 0 } ?: (idx + 1)
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            Text(
                "$pos", fontSize = 22.sp, fontWeight = FontWeight.Black,
                color = when {
                    f.focused -> FocusInk
                    pos <= 3 -> c.accent
                    else -> c.text3
                }
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(88.dp, 117.dp).clip(RoundedCornerShape(10.dp)).background(c.bg2)) {
            AsyncImage(
                model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { "—" }, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(
                        if (item.episodeCount > 0) "全 ${item.episodeCount} 集" else null,
                        item.actor.takeIf { it.isNotBlank() }?.let { "主演 $it" }
                    ).joinToString(" · ").ifBlank { " " },
                    fontSize = 13.sp, color = ink2, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                if (item.score.isNotBlank()) {
                    Text(
                        item.score, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (f.focused) FocusInk else c.accent, maxLines = 1
                    )
                }
            }
            if (item.details.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    item.details.joinToString(" · "), fontSize = 12.sp, color = ink2,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text("详情 ›", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink2)
    }
}

@Composable
private fun ActorRow(idx: Int, item: RankItem, focusKey: String) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(14.dp)
    val f = tvFocusOn(shape, focusKey) { }
    val ink = if (f.focused) FocusInk else c.text
    val ink2 = if (f.focused) FocusInk else c.text2
    Row(
        Modifier.fillMaxWidth().then(f.modifier).background(if (f.focused) FocusYellow else c.surface2, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val pos = item.position.takeIf { it > 0 } ?: (idx + 1)
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            Text(
                "$pos", fontSize = 22.sp, fontWeight = FontWeight.Black,
                color = when {
                    f.focused -> FocusInk
                    pos <= 3 -> c.accent
                    else -> c.text3
                }
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.bg2)) {
            AsyncImage(
                model = item.avatarUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.actor.ifBlank { item.title }, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = ink, maxLines = 1)
            if (item.details.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(item.details.joinToString(" · "), fontSize = 13.sp, color = ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.intro.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(item.intro, fontSize = 12.sp, color = ink2, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
            }
        }
        if (item.score.isNotBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                "♥ " + item.score, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                color = if (f.focused) FocusInk else c.accent, maxLines = 1
            )
        }
    }
}

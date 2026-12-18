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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusInk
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

    // 第一次：拿全部 content / board 结构 + 默认榜（request 不带 content/board）
    LaunchedEffect(retry) {
        if (contents.isNotEmpty()) return@LaunchedEffect
        err = null; loading = true
        runCatching { Repo.shortRank(null, null) }
            .onSuccess { r ->
                contents = r.contents
                val selC = r.contents.firstOrNull { it.selected } ?: r.contents.firstOrNull()
                val selB = selC?.boards?.firstOrNull { it.selected } ?: selC?.boards?.firstOrNull()
                if (selC != null) {
                    contentId = selC.id
                    boardId = selB?.id
                    itemLoadedFor = "${selC.id}|${selB?.id}"
                }
                items = r.items; cursor = r.cursor; hasMore = r.hasMore
            }
            .onFailure { err = it.message ?: it.toString() }
        loading = false
    }

    // 切换分类/榜单 → 重新拉这一榜
    LaunchedEffect(contentId, boardId) {
        val cid = contentId ?: return@LaunchedEffect
        val bid = boardId ?: return@LaunchedEffect
        if (contents.isEmpty()) return@LaunchedEffect
        if (items.isNotEmpty() && itemLoadedFor == "$cid|$bid") return@LaunchedEffect
        loading = true; err = null
        runCatching { Repo.shortRank(cid, bid) }
            .onSuccess { r ->
                items = r.items; cursor = r.cursor; hasMore = r.hasMore
                itemLoadedFor = "$cid|$bid"
            }
            .onFailure { err = it.message ?: it.toString(); items = emptyList(); hasMore = false }
        loading = false
    }

    fun loadMore() {
        val cur = cursor ?: return
        val cid = contentId ?: return
        val bid = boardId ?: return
        scope.launch {
            more = true
            runCatching { Repo.shortRank(cid, bid, cur) }
                .onSuccess { r -> items = items + r.items; cursor = r.cursor; hasMore = r.hasMore }
                .onFailure { st.showToast("加载失败：${it.message}") }
            more = false
        }
    }

    val boards: List<RankBoard> = contents.firstOrNull { it.id == contentId }?.boards ?: emptyList()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("排行榜", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                contents.forEach { ct ->
                    TvChip(ct.name, selected = ct.id == contentId, height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                        if (contentId != ct.id) {
                            contentId = ct.id
                            val bs = ct.boards
                            boardId = bs.firstOrNull { it.id == boardId }?.id ?: bs.firstOrNull()?.id
                        }
                    }
                }
            }
        }
        if (boards.isNotEmpty()) {
            Row(
                Modifier.padding(horizontal = 43.dp).padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                boards.forEach { b ->
                    TvChip(b.name, selected = b.id == boardId, height = 34.dp, fontSize = 13.sp, horizontalPadding = 14.dp) {
                        boardId = b.id
                    }
                }
            }
        }

        when {
            err != null -> StateBox(err!!, error = true) { retry++ }
            loading && items.isEmpty() -> StateBox("正在加载排行榜…")
            items.isEmpty() -> StateBox("榜单暂无内容", onRetry = { retry++ })
            else -> Column(Modifier.padding(horizontal = 43.dp).padding(top = 12.dp)) {
                val boardName = boards.firstOrNull { it.id == boardId }?.name ?: "榜单"
                Text("$boardName · 已加载 ${items.size} 条", fontSize = 13.sp, color = c.text3)
                Spacer(Modifier.height(8.dp))
                items.forEachIndexed { idx, item ->
                    RankRow(idx, item) {
                        if (item.seriesId.isNotBlank()) st.go(Route.Detail(item.seriesId, item.title))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (hasMore) {
                    Spacer(Modifier.height(4.dp))
                    TvButton(if (more) "加载中…" else "加载更多", onClick = { if (!more) loadMore() }, height = 42.dp, fontSize = 15.sp)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/** 记住当前 items 属于哪个 content|board，避免切换时先闪旧数据。 */
private var itemLoadedFor: String = ""

@Composable
private fun RankRow(idx: Int, item: RankItem, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(14.dp)
    val f = tvFocus(shape, onClick)
    val ink = if (f.focused) FocusInk else c.text
    val ink2 = if (f.focused) FocusInk else c.text2
    Row(
        Modifier.fillMaxWidth().then(f.modifier).background(if (f.focused) FocusYellow else c.surface2, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val pos = item.position.takeIf { it > 0 } ?: (idx + 1)
        Box(Modifier.width(46.dp), contentAlignment = Alignment.Center) {
            if (item.promoted) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (f.focused) FocusInk else c.accent)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) { Text("推广", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
            } else if (pos <= 3) {
                val medal = when (pos) {
                    1 -> Color(0xFFF0A500); 2 -> Color(0xFF9AA3AE); else -> Color(0xFFC57B32)
                }
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (f.focused) FocusInk else medal),
                    contentAlignment = Alignment.Center
                ) { Text("$pos", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White) }
            } else {
                Text("$pos", fontSize = 20.sp, fontWeight = FontWeight.Black, color = ink2)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(60.dp, 82.dp).clip(RoundedCornerShape(9.dp)).background(c.bg2)) {
            AsyncImage(
                model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { "—" }, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.score.isNotBlank()) {
                    val hot = item.score.contains("热度") || item.score.contains("推荐")
                    Text(
                        item.score, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (f.focused) FocusInk else c.accent
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    listOfNotNull(
                        if (item.episodeCount > 0) "全 ${item.episodeCount} 集" else null,
                        item.actor.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { " " },
                    fontSize = 13.sp, color = ink2, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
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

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
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.tvClickable
import dev.openhongguo.RankBoard
import dev.openhongguo.RankItem
import dev.openhongguo.ShortRanking

@Composable
fun RankScreen(st: AppState) {
    val c = LocalTvColors.current
    var ranking by remember { mutableStateOf<ShortRanking?>(null) }
    var boards by remember { mutableStateOf<List<RankBoard>>(emptyList()) }
    var contentId by remember { mutableStateOf<String?>(null) }
    var boardId by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry, contentId, boardId) {
        err = null
        runCatching { Repo.shortRank(content = contentId, board = boardId) }
            .onSuccess { r ->
                ranking = r
                if (boards.isEmpty() || contentId == null) {
                    val first = r.contents.firstOrNull()
                    if (first != null) {
                        boards = first.boards
                        if (contentId == null) contentId = first.id
                        if (boardId == null) boardId = first.boards.firstOrNull()?.id
                    }
                }
            }
            .onFailure { err = it.message ?: it.toString() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("排行榜", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            if (boards.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    boards.forEach { b ->
                        val on = b.id == boardId
                        Box(
                            Modifier.height(36.dp)
                                .tvClickable(RoundedCornerShape(50)) { boardId = b.id }
                                .background(if (on) c.inverse else c.chip)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(b.name, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = if (on) c.inverseFg else c.chipFg)
                        }
                    }
                }
            }
        }

        when {
            err != null -> StateBox(err!!, error = true) { retry++ }
            ranking == null -> StateBox("正在加载排行榜…")
            ranking!!.items.isEmpty() -> StateBox("榜单暂无内容", onRetry = { retry++ })
            else -> Column(Modifier.padding(horizontal = 43.dp).padding(top = 10.dp)) {
                val boardName = boards.firstOrNull { it.id == boardId }?.name ?: "榜单"
                Text("$boardName · ${ranking!!.items.size} 条", fontSize = 13.sp, color = c.text3)
                Spacer(Modifier.height(6.dp))
                ranking!!.items.take(10).forEachIndexed { idx, item ->
                    RankRow(idx, item) {
                        if (item.seriesId.isNotBlank()) st.go(Route.Detail(item.seriesId, item.title))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun RankRow(idx: Int, item: RankItem, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().tvClickable(shape, onClick).background(c.surface2)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            Text("${item.position.takeIf { it > 0 } ?: (idx + 1)}", fontSize = 24.sp, fontWeight = FontWeight.Black,
                color = if (idx < 3) c.text else c.text3)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(48.dp, 66.dp).background(c.bg2, RoundedCornerShape(8.dp))) {
            AsyncImage(model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title.ifBlank { "—" }, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(
                    item.score.takeIf { it.isNotBlank() },
                    if (item.episodeCount > 0) "全 ${item.episodeCount} 集" else null,
                    item.actor.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifBlank { " " },
                fontSize = 13.sp, color = c.text2, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

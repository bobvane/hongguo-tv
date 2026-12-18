package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Poster
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.tvClickable
import dev.openhongguo.NewRelease
import dev.openhongguo.NewReleasePage

@Composable
fun NewScreen(st: AppState) {
    val c = LocalTvColors.current
    var page by remember { mutableStateOf<NewReleasePage?>(null) }
    var date by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry, date) {
        err = null
        runCatching { Repo.newReleases(date) }
            .onSuccess { page = it }
            .onFailure { err = it.message ?: it.toString() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("新剧", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(12.dp))
            Text("上新日历 · 可预约", fontSize = 13.sp, color = c.text3)
        }

        val dates = page?.dates ?: emptyList()
        if (dates.isNotEmpty()) {
            Row(
                Modifier.padding(horizontal = 43.dp).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dates.forEach { d ->
                    val on = (date ?: page?.date) == d
                    val label = if (d.length >= 8) "${d.substring(4, 6)}-${d.substring(6, 8)}" else d
                    Box(
                        Modifier.height(38.dp).tvClickable(RoundedCornerShape(50)) { date = d }
                            .background(if (on) c.inverse else c.chip).padding(horizontal = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("[ $label ]", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = if (on) c.inverseFg else c.chipFg)
                    }
                }
            }
        }

        when {
            err != null -> StateBox(err!!, error = true) { retry++ }
            page == null -> StateBox("正在加载上新日历…")
            page!!.items.isEmpty() -> StateBox("这一天暂无上新")
            else -> {
                // 多行网格：竖着往下翻
                Column(Modifier.padding(horizontal = 43.dp).padding(top = 14.dp)) {
                    page!!.items.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 13.dp)) {
                            row.forEach { n -> NewCard(n) { st.go(Route.Detail(n.seriesId, n.title)) } }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun NewCard(n: NewRelease, onClick: () -> Unit) {
    val c = LocalTvColors.current
    Column(Modifier.width(127.dp)) {
        Poster(
            n.coverUrl, n.title, onClick = onClick,
            badge = if (n.online) null else "预约",
            corner = if (n.online) "已上线" else null
        )
        Spacer(Modifier.height(6.dp))
        Text(n.heat.ifBlank { n.note.ifBlank { " " } }, fontSize = 11.sp, color = c.text2,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

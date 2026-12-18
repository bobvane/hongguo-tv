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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.PosterGrid
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.SectionHead
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvClickable
import dev.openhongguo.HotSearch
import dev.openhongguo.SeriesSummary
import kotlinx.coroutines.launch

@Composable
fun FindScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var hot by remember { mutableStateOf<HotSearch?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { Repo.hotSearch() }.onSuccess { hot = it }
    }

    fun runSearch(q: String) {
        val qq = q.trim()
        if (qq.isEmpty()) return
        query = qq
        submitted = qq
        scope.launch {
            loading = true
            err = null
            runCatching { Repo.search(qq).items }
                .onSuccess { results = it }
                .onFailure { err = it.message ?: it.toString(); results = null }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)

        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("找剧", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(18.dp))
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
        }

        val chips = hot?.let { hs ->
            (hs.guesses.map { it.title } + hs.boards.flatMap { b -> b.items.map { it.title } }).distinct().take(16)
        } ?: emptyList()
        if (chips.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 43.dp)) {
                SectionHead("热搜", "点一下即可搜索")
                chips.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEach { kw ->
                            Box(
                                Modifier.height(36.dp).tvClickable(RoundedCornerShape(50)) { runSearch(kw) }
                                    .background(c.chip).padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (kw.length > 8) kw.take(8) + "…" else kw,
                                    fontSize = 14.sp, color = c.chipFg, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        when {
            loading -> StateBox("正在搜索「$submitted」…")
            err != null -> StateBox(err!!, error = true)
            results != null && results!!.isEmpty() -> StateBox("没有找到「$submitted」相关的剧")
            results != null -> {
                SectionHead("「$submitted」的结果 · ${results!!.size} 部", null)
                PosterGrid(results!!.map { it.coverUrl to it.title }, onClick = { i ->
                    val s = results!!.getOrNull(i) ?: return@PosterGrid
                    st.go(Route.Detail(s.id, s.title))
                })
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

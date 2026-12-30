package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.ContinueShelf
import com.bobvane.hongguotv.ui.HeroCard
import com.bobvane.hongguotv.ui.PosterShelf
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import dev.openhongguo.SeriesSummary
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(st: AppState) {
    var items by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var hist by remember { mutableStateOf<List<Hist>>(emptyList()) }
    val homeScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(st.route) { hist = Prefs.history() }

    // 缓存优先：有旧数据先显示，后台刷新完成后 Repo.dataVersion 变化再自动更新
    LaunchedEffect(retry, Repo.dataVersion) {
        if (items == null) err = null
        runCatching { Repo.discover().items }
            .onSuccess { items = it; err = null }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (items.isNullOrEmpty()) err = it.message ?: it.toString() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(st)
        Column(Modifier.weight(1f).verticalScroll(homeScroll)) {
            when {
                err != null -> StateBox(err!!, error = true) { retry++ }
                items == null -> StateBox("正在加载红果内容…")
                items!!.isEmpty() -> StateBox("暂无内容", onRetry = { retry++ })
                else -> {
                    val list = items!!
                    val hero = list.first()
                    Spacer(Modifier.height(6.dp))
                    HeroCard(
                        hero,
                        onPlay = { st.go(Route.Play(hero.id, hero.title, hero.coverUrl, "", 1)) },
                        onDetail = { st.go(Route.Detail(hero.id, hero.title)) },
                        onReserve = { st.showToast("预约（首版预留）") },
                        // 从下方海报按上回到 Hero 按钮时，把滚动位置拉回顶部，保证整张 Hero 卡片的标题/简介/按钮完整可见
                        onButtonFocused = { scope.launch { homeScroll.scrollTo(0) } }
                    )
                    if (hist.isNotEmpty()) {
                        ContinueShelf(hist.take(6)) { h ->
                            val resume = Prefs.resumeFor(h.seriesId, h.seriesId, h.title)?.takeIf { it.epId == h.epId }?.posMs ?: 0L
                            st.go(Route.Play(h.seriesId, h.title, h.cover, h.epId, h.epNumber, resume))
                        }
                    }
                    PosterShelf("热播精选", "来自红果推荐", list.drop(1).take(10), "home:",
                        onOpen = { st.go(Route.Detail(it.id, it.title)) }, onMore = { st.tabTo("find") })
                    if (list.size > 8) {
                        PosterShelf("为你推荐", null, list.drop(8).take(10), "home2:",
                            onOpen = { st.go(Route.Detail(it.id, it.title)) }, onMore = { st.tabTo("find") })
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

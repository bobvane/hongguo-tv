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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CardGrid
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.StateBox
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.TvChip
import dev.openhongguo.SeriesSummary
import dev.openhongguo.SubscribeItem

@Composable
fun MineScreen(st: AppState) {
    val c = LocalTvColors.current
    var tab by remember { mutableStateOf(0) } // 0 本地收藏 1 本机历史 2 云收藏 3 追更预约
    var favs by remember { mutableStateOf<List<Fav>>(emptyList()) }
    var follows by remember { mutableStateOf<List<Fav>>(emptyList()) }
    var hist by remember { mutableStateOf<List<Hist>>(emptyList()) }
    var logged by remember { mutableStateOf(Prefs.loggedIn) }
    var cloudFavs by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var cloudSubs by remember { mutableStateOf<List<SubscribeItem>?>(null) }
    var cloudErr by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(st.route) {
        favs = Prefs.favorites()
        follows = Prefs.follows()
        hist = Prefs.history()
        logged = Prefs.loggedIn
        if (!logged && tab >= 3) tab = 0
    }
    LaunchedEffect(tab, logged, Repo.dataVersion) {
        if (tab == 3 && logged) {
            runCatching { Repo.favoriteSeries() }
                .onSuccess { cloudFavs = it; cloudErr = null }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (cloudFavs == null) cloudErr = it.message ?: it.toString() }
        }
        if (tab == 4 && logged) {
            runCatching { Repo.subscribeList() }
                .onSuccess { cloudSubs = it; cloudErr = null }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (cloudSubs == null) cloudErr = it.message ?: it.toString() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)

        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("我的", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            TvChip("收藏 · ${favs.size}", selected = tab == 0, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 0 }
            Spacer(Modifier.width(8.dp))
            TvChip("追更 · ${follows.size}", selected = tab == 1, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 1 }
            Spacer(Modifier.width(8.dp))
            TvChip("历史 · ${hist.size}", selected = tab == 2, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 2 }
            if (logged) {
                Spacer(Modifier.width(8.dp))
                TvChip("云收藏" + (cloudFavs?.let { " · ${it.size}" } ?: ""), selected = tab == 3, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 3 }
                Spacer(Modifier.width(8.dp))
                TvChip("追更预约" + (cloudSubs?.let { " · ${it.size}" } ?: ""), selected = tab == 4, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 4 }
            }
            Spacer(Modifier.weight(1f))
        }

        // 账号区
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 10.dp).fillMaxWidth()
                .background(c.surface2, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (logged) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(c.bg2)) {
                    AsyncImage(model = Prefs.userAvatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Prefs.userName.ifBlank { "已登录" }, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "红果账号已登录" + if (Prefs.douyinName.isNotBlank()) " · 抖音：${Prefs.douyinName}" else "",
                        fontSize = 13.sp, color = c.text2
                    )
                }
                TvButton("账号与登录", onClick = { st.go(Route.Login) }, height = 40.dp, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                TvButton("退出登录", onClick = {
                    Repo.logout(); logged = false; tab = 0; cloudFavs = null; cloudSubs = null
                    st.showToast("已退出登录")
                }, height = 40.dp, fontSize = 14.sp)
            } else {
                Column(Modifier.weight(1f)) {
                    Text("未登录", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                    Spacer(Modifier.height(2.dp))
                    Text("登录后可同步红果云端收藏、追更预约和消息", fontSize = 13.sp, color = c.text2)
                }
                TvButton("抖音扫码登录", onClick = { st.go(Route.Login) }, primary = true, height = 42.dp, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> LocalFavs(favs, st)
            1 -> LocalFollows(follows, st)
            2 -> LocalHist(hist, st) { hist = emptyList() }
            3 -> CloudFavs(logged, cloudFavs, cloudErr, st) { cloudFavs = null; cloudErr = null }
            else -> CloudSubs(logged, cloudSubs, cloudErr, st) { cloudSubs = null; cloudErr = null }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LocalFavs(favs: List<Fav>, st: AppState) {
    val c = LocalTvColors.current
    if (favs.isEmpty()) {
        Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("还没有本地收藏", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                Spacer(Modifier.height(6.dp))
                Text("在剧集详情页点「收藏」，会出现在这里。", fontSize = 13.sp, color = c.text3)
            }
        }
    } else {
        Column(Modifier.padding(horizontal = 43.dp).padding(top = 6.dp)) {
            CardGrid(favs) { f ->
                MediaCard(coverUrl = f.cover, title = f.title, onClick = { st.go(Route.Detail(f.seriesId, f.title)) }, focusKey = "mfav:${f.seriesId}")
            }
        }
    }
}

@Composable
private fun LocalFollows(follows: List<Fav>, st: AppState) {
    val c = LocalTvColors.current
    if (follows.isEmpty()) {
        Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("还没有本机追更", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                Spacer(Modifier.height(6.dp))
                Text("在播放页点追更图标，会出现在这里。", fontSize = 13.sp, color = c.text3)
            }
        }
    } else {
        Column(Modifier.padding(horizontal = 43.dp).padding(top = 6.dp)) {
            CardGrid(follows) { f ->
                MediaCard(coverUrl = f.cover, title = f.title, onClick = { st.go(Route.Detail(f.seriesId, f.title)) }, focusKey = "mfol:${f.seriesId}")
            }
        }
    }
}

@Composable
private fun LocalHist(hist: List<Hist>, st: AppState, onCleared: () -> Unit) {
    val c = LocalTvColors.current
    if (hist.isEmpty()) {
        Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("还没有观看记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                Spacer(Modifier.height(6.dp))
                Text("看过的剧会出现在这里，点一下接着看。", fontSize = 13.sp, color = c.text3)
            }
        }
    } else {
        Column(Modifier.padding(horizontal = 43.dp).padding(top = 6.dp)) {
            CardGrid(hist.take(28)) { h ->
                MediaCard(
                    coverUrl = h.cover, title = h.title, corner = "第 ${h.epNumber} 集",
                    onClick = { st.go(Route.Play(h.seriesId, h.title, h.cover, h.epId, h.epNumber)) },
                    focusKey = "mhist:${h.seriesId}:${h.epId}"
                )
            }
            Spacer(Modifier.height(4.dp))
            TvButton("清空历史", onClick = {
                Prefs.clearHistory(); onCleared(); st.showToast("已清空本机历史")
                com.bobvane.hongguotv.ui.FocusBus.request("tab:mine")
            }, height = 38.dp, fontSize = 14.sp)
        }
    }
}

@Composable
private fun CloudFavs(logged: Boolean, list: List<SeriesSummary>?, err: String?, st: AppState, onRetry: () -> Unit) {
    val c = LocalTvColors.current
    when {
        !logged -> Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) { Text("登录后显示红果云端收藏", fontSize = 14.sp, color = c.text3) }
        err != null -> StateBox("加载失败：$err", error = true) { onRetry() }
        list == null -> StateBox("正在加载云端收藏…")
        list.isEmpty() -> Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) { Text("云端收藏为空", fontSize = 14.sp, color = c.text3) }
        else -> Column(Modifier.padding(horizontal = 43.dp).padding(top = 6.dp)) {
            CardGrid(list) { s ->
                MediaCard(
                    coverUrl = s.coverUrl, title = s.title,
                    badge = s.category.takeIf { it.isNotBlank() },
                    corner = if (s.episodeCount > 0) "全 ${s.episodeCount} 集" else null,
                    onClick = { st.go(Route.Detail(s.id, s.title)) },
                    focusKey = "mcloud:${s.id}"
                )
            }
        }
    }
}

@Composable
private fun CloudSubs(logged: Boolean, list: List<SubscribeItem>?, err: String?, st: AppState, onRetry: () -> Unit) {
    val c = LocalTvColors.current
    when {
        !logged -> Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) { Text("登录后显示追更 / 预约", fontSize = 14.sp, color = c.text3) }
        err != null -> StateBox("加载失败：$err", error = true) { onRetry() }
        list == null -> StateBox("正在加载追更 / 预约…")
        list.isEmpty() -> Box(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp)) { Text("还没有追更或预约", fontSize = 14.sp, color = c.text3) }
        else -> Column(Modifier.padding(horizontal = 43.dp).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { it2 ->
                Row(
                    Modifier.fillMaxWidth().background(c.surface2, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(it2.name.ifBlank { "—" }, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (it2.desc.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(it2.desc, fontSize = 12.sp, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(if (it2.online) "已上线" else "预约中", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (it2.online) c.accent else c.text3)
                }
            }
        }
    }
}

package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Follow
import com.bobvane.hongguotv.data.FollowUpdates
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.atvGlass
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
    // 0 本地收藏 1 本机追更 2 本机历史 3 云收藏 4 云端追更预约
    var tab by remember { mutableStateOf(0) }
    var favs by remember { mutableStateOf<List<Fav>>(emptyList()) }
    var follows by remember { mutableStateOf<List<Follow>>(emptyList()) }
    var hist by remember { mutableStateOf<List<Hist>>(emptyList()) }
    var logged by remember { mutableStateOf(Prefs.loggedIn) }
    var cloudFavs by remember { mutableStateOf<List<SeriesSummary>?>(null) }
    var cloudSubs by remember { mutableStateOf<List<SubscribeItem>?>(null) }
    var cloudErr by remember { mutableStateOf<String?>(null) }

    val reloadLocal: () -> Unit = {
        favs = Prefs.favorites()
        follows = Prefs.follows()
        hist = Prefs.history()
        logged = Prefs.loggedIn
    }

    LaunchedEffect(st.route) {
        reloadLocal()
        if (!logged && tab >= 3) tab = 0
    }
    // 进入「追更」Tab 或看完剧返回时，联网比对一次新季/新集（10 分钟内不重复请求）
    LaunchedEffect(tab, st.route) {
        if (tab == 1) {
            reloadLocal()
            FollowUpdates.checkAsync(10 * 60_000L) { updates ->
                reloadLocal()
                if (updates.isNotEmpty()) st.showToast("有 ${updates.size} 部追更剧有新季/新集更新")
            }
        }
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
            Box {
                TvChip("追更 · ${follows.size}", selected = tab == 1, height = 38.dp, fontSize = 15.sp, horizontalPadding = 16.dp) { tab = 1 }
                if (follows.any { it.hasUpdate }) {
                    Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(10.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                }
            }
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
                .atvGlass(RoundedCornerShape(20.dp), 12.dp).padding(horizontal = 18.dp, vertical = 14.dp),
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
        // 4 个玻璃统计胶囊（Apple TV 我的页风格），点击直达对应列表
        Row(Modifier.padding(horizontal = 43.dp).padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val updates = follows.count { it.hasUpdate }
            TvChip("收藏 · ${favs.size}", selected = tab == 0, height = 44.dp, fontSize = 14.sp,
                horizontalPadding = 12.dp, modifier = Modifier.weight(1f)) { tab = 0 }
            TvChip("追更 · ${follows.size}" + if (updates > 0) " ●" else "", selected = tab == 1, height = 44.dp, fontSize = 14.sp,
                horizontalPadding = 12.dp, modifier = Modifier.weight(1f)) { tab = 1 }
            TvChip("历史 · ${hist.size}", selected = tab == 2, height = 44.dp, fontSize = 14.sp,
                horizontalPadding = 12.dp, modifier = Modifier.weight(1f)) { tab = 2 }
            TvChip("更新 · $updates", selected = false, height = 44.dp, fontSize = 14.sp,
                horizontalPadding = 12.dp, modifier = Modifier.weight(1f)) { tab = 1 }
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> LocalFavs(favs, st, reloadLocal)
            1 -> LocalFollows(follows, st, reloadLocal)
            2 -> LocalHist(hist, st, reloadLocal)
            3 -> CloudFavs(logged, cloudFavs, cloudErr, st) { cloudFavs = null; cloudErr = null }
            else -> CloudSubs(logged, cloudSubs, cloudErr, st) { cloudSubs = null; cloudErr = null }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** 三个本机列表共用的「管理」头部：单条选择、删除选中、清空全部。 */
@Composable
private fun ManageHeader(
    title: String, count: Int, manage: Boolean, selectedCount: Int,
    onToggleManage: () -> Unit, onDeleteSelected: () -> Unit, onClearAll: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    val c = LocalTvColors.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$title · $count", fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.text)
        Spacer(Modifier.weight(1f))
        extra?.invoke()
        if (extra != null) Spacer(Modifier.width(8.dp))
        TvChip(if (manage) "完成" else "管理", selected = manage, height = 34.dp, fontSize = 13.sp, horizontalPadding = 12.dp) { onToggleManage() }
        if (manage) {
            Spacer(Modifier.width(8.dp))
            TvChip(
                if (selectedCount > 0) "删除选中 ($selectedCount)" else "删除选中",
                height = 34.dp, fontSize = 13.sp, horizontalPadding = 12.dp
            ) { onDeleteSelected() }
            Spacer(Modifier.width(8.dp))
            TvChip("清空全部", height = 34.dp, fontSize = 13.sp, horizontalPadding = 12.dp) { onClearAll() }
        }
    }
}

@Composable
private fun SelectableItem(selected: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Box {
        content()
        Box(
            Modifier.align(Alignment.TopStart).padding(8.dp).size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFFFF3B30) else Color(0xAA15161B))
                .border(1.5.dp, Color.White, CircleShape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun DeleteConfirmDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalTvColors.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)) {
        Column(
            Modifier.width(520.dp).background(c.surface2, RoundedCornerShape(18.dp)).padding(24.dp)
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.height(10.dp))
            Text(message, fontSize = 14.sp, color = c.text2)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton("取消", onClick = onDismiss, height = 40.dp, fontSize = 14.sp)
                TvButton("确认删除", onClick = onConfirm, primary = true, height = 40.dp, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun LocalFavs(favs: List<Fav>, st: AppState, onChanged: () -> Unit) {
    val c = LocalTvColors.current
    var manage by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun finish(action: () -> Unit, msg: String) {
        action(); selected = emptySet(); manage = false; onChanged(); st.showToast(msg)
    }

    Column(Modifier.padding(horizontal = 43.dp).atvGlass(RoundedCornerShape(20.dp), 8.dp).padding(12.dp)) {
        if (favs.isEmpty()) {
            Box(Modifier.padding(top = 24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有本地收藏", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                    Spacer(Modifier.height(6.dp))
                    Text("在剧集详情页点「收藏」，会出现在这里。", fontSize = 13.sp, color = c.text3)
                }
            }
        } else {
            ManageHeader("本机收藏", favs.size, manage, selected.size,
                onToggleManage = { manage = !manage; selected = emptySet() },
                onDeleteSelected = {
                    if (selected.isEmpty()) st.showToast("请先选择要删除的收藏")
                    else confirm = "删除选中的 ${selected.size} 部收藏？" to { finish({ Prefs.removeFavorites(selected) }, "已删除 ${selected.size} 部收藏") }
                },
                onClearAll = { confirm = "清空全部本机收藏？" to { finish({ Prefs.clearFavorites() }, "已清空本机收藏") } }
            )
            CardGrid(favs) { f ->
                val id = f.seriesId
                if (manage) {
                    SelectableItem(selected = id in selected, onToggle = {
                        selected = if (id in selected) selected - id else selected + id
                    }) {
                        MediaCard(coverUrl = f.cover, title = f.title, onClick = {
                            selected = if (id in selected) selected - id else selected + id
                        }, focusKey = "mfav:$id")
                    }
                } else {
                    MediaCard(coverUrl = f.cover, title = f.title, onClick = { st.go(Route.Detail(id, f.title)) }, focusKey = "mfav:$id")
                }
            }
        }
    }
    confirm?.let { (msg, act) -> DeleteConfirmDialog("删除收藏", msg, onConfirm = { confirm = null; act() }, onDismiss = { confirm = null }) }
}

@Composable
private fun LocalFollows(follows: List<Follow>, st: AppState, onChanged: () -> Unit) {
    val c = LocalTvColors.current
    var manage by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val updates = follows.filter { it.hasUpdate }

    fun finish(action: () -> Unit, msg: String) {
        action(); selected = emptySet(); manage = false; onChanged(); st.showToast(msg)
    }

    Column(Modifier.padding(horizontal = 43.dp).atvGlass(RoundedCornerShape(20.dp), 8.dp).padding(12.dp)) {
        if (follows.isEmpty()) {
            Box(Modifier.padding(top = 24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有本机追更", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                    Spacer(Modifier.height(6.dp))
                    Text("在播放页点追更图标，会出现在这里。", fontSize = 13.sp, color = c.text3)
                }
            }
        } else {
            ManageHeader("本机追更", follows.size, manage, selected.size,
                onToggleManage = { manage = !manage; selected = emptySet() },
                onDeleteSelected = {
                    if (selected.isEmpty()) st.showToast("请先选择要删除的追更")
                    else confirm = "删除选中的 ${selected.size} 部追更？" to { finish({ Prefs.removeFollows(selected) }, "已删除 ${selected.size} 部追更") }
                },
                onClearAll = { confirm = "清空全部本机追更？" to { finish({ Prefs.saveFollows(emptyList()) }, "已清空本机追更") } },
                extra = {
                    TvChip(if (FollowUpdates.checking) "检查中…" else "刷新更新", height = 34.dp, fontSize = 13.sp, horizontalPadding = 12.dp) {
                        FollowUpdates.checkAsync(0L) { u ->
                            onChanged()
                            st.showToast(if (u.isNotEmpty()) "有 ${u.size} 部追更剧更新" else "追更暂无新季/新集")
                        }
                    }
                }
            )
            if (updates.isNotEmpty() && !manage) {
                Row(
                    Modifier.fillMaxWidth().background(c.surface2, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("有 ${updates.size} 部追更剧更新", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            updates.take(2).joinToString("；") { "${it.title} ${it.updateLabel}" },
                            fontSize = 12.sp, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    TvButton("全部已读", onClick = { Prefs.clearAllFollowUpdates(); onChanged(); st.showToast("已清除更新提示") }, height = 34.dp, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
            }
            CardGrid(follows) { f ->
                val id = f.rootId
                val resume = Prefs.resumeFor(f.rootId, f.seasonSeriesId.ifBlank { f.checkSeriesId }, f.title)
                val fallbackHist = Prefs.history().firstOrNull { h ->
                    h.title == f.title || h.seriesId == f.seasonSeriesId || h.seriesId == f.checkSeriesId || h.seriesId == f.rootId
                }
                val playSeriesId = if (f.epId.isNotBlank()) f.seasonSeriesId.ifBlank { f.checkSeriesId }
                    else (resume?.seasonSeriesId ?: fallbackHist?.seriesId ?: f.checkSeriesId)
                val playEpId = f.epId.ifBlank { resume?.epId ?: fallbackHist?.epId.orEmpty() }
                val playEpNum = if (f.epNumber > 0) f.epNumber else (resume?.epNumber ?: fallbackHist?.epNumber ?: 1)
                val playPos = resume?.takeIf { it.epId == playEpId }?.posMs ?: 0L
                val sIdx = if (f.seasonIndex > 0) f.seasonIndex else (resume?.seasonIndex ?: 0)
                val progress = when {
                    sIdx > 0 && playEpNum > 0 -> "第 $sIdx 季第 $playEpNum 集"
                    playEpNum > 0 -> "第 $playEpNum 集"
                    else -> null
                }
                if (manage) {
                    SelectableItem(selected = id in selected, onToggle = {
                        selected = if (id in selected) selected - id else selected + id
                    }) {
                        MediaCard(
                            coverUrl = f.cover, title = f.title, corner = progress,
                            onClick = { selected = if (id in selected) selected - id else selected + id },
                            focusKey = "mfol:$id"
                        )
                    }
                } else {
                    MediaCard(
                        coverUrl = f.cover, title = f.title, corner = progress,
                        subtitle = f.updateLabel.takeIf { f.hasUpdate },
                        redDot = f.hasUpdate,
                        onClick = {
                            if (f.hasUpdate) { Prefs.clearFollowUpdate(id); onChanged() }
                            if (playEpId.isNotBlank()) st.go(Route.Play(playSeriesId, f.title, f.cover, playEpId, playEpNum, playPos))
                            else st.go(Route.Detail(playSeriesId.ifBlank { f.checkSeriesId }, f.title))
                        },
                        focusKey = "mfol:$id"
                    )
                }
            }
        }
    }
    confirm?.let { (msg, act) -> DeleteConfirmDialog("删除追更", msg, onConfirm = { confirm = null; act() }, onDismiss = { confirm = null }) }
}

@Composable
private fun LocalHist(hist: List<Hist>, st: AppState, onChanged: () -> Unit) {
    val c = LocalTvColors.current
    var manage by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun finish(action: () -> Unit, msg: String) {
        action(); selected = emptySet(); manage = false; onChanged(); st.showToast(msg)
    }

    Column(Modifier.padding(horizontal = 43.dp).atvGlass(RoundedCornerShape(20.dp), 8.dp).padding(12.dp)) {
        if (hist.isEmpty()) {
            Box(Modifier.padding(top = 24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有观看记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                    Spacer(Modifier.height(6.dp))
                    Text("看过的剧会出现在这里，点一下接着看。", fontSize = 13.sp, color = c.text3)
                }
            }
        } else {
            ManageHeader("观看记录", hist.size, manage, selected.size,
                onToggleManage = { manage = !manage; selected = emptySet() },
                onDeleteSelected = {
                    if (selected.isEmpty()) st.showToast("请先选择要删除的记录")
                    else confirm = "删除选中的 ${selected.size} 条观看记录？" to { finish({ Prefs.removeHistory(selected) }, "已删除 ${selected.size} 条记录") }
                },
                onClearAll = { confirm = "清空全部观看记录？" to { finish({ Prefs.clearHistory() }, "已清空本机历史") } }
            )
            CardGrid(hist.take(28)) { h ->
                val id = h.seriesId
                if (manage) {
                    SelectableItem(selected = id in selected, onToggle = {
                        selected = if (id in selected) selected - id else selected + id
                    }) {
                        MediaCard(
                            coverUrl = h.cover, title = h.title, corner = "第 ${h.epNumber} 集",
                            onClick = { selected = if (id in selected) selected - id else selected + id },
                            focusKey = "mhist:$id:${h.epId}"
                        )
                    }
                } else {
                    MediaCard(
                        coverUrl = h.cover, title = h.title, corner = "第 ${h.epNumber} 集",
                        onClick = {
                            val resume = Prefs.resumeFor(h.seriesId, h.seriesId, h.title)?.takeIf { it.epId == h.epId }?.posMs ?: 0L
                            st.go(Route.Play(h.seriesId, h.title, h.cover, h.epId, h.epNumber, resume))
                        },
                        focusKey = "mhist:$id:${h.epId}"
                    )
                }
            }
            if (!manage) {
                Spacer(Modifier.height(4.dp))
                TvButton("清空历史", onClick = {
                    confirm = "清空全部观看记录？" to { finish({ Prefs.clearHistory() }, "已清空本机历史") }
                }, height = 38.dp, fontSize = 14.sp)
            }
        }
    }
    confirm?.let { (msg, act) -> DeleteConfirmDialog("删除记录", msg, onConfirm = { confirm = null; act() }, onDismiss = { confirm = null }) }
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

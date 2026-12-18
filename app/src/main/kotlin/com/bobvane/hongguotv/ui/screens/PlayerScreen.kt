package com.bobvane.hongguotv.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bobvane.hongguotv.data.CencDecryptor
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CircleBtn
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvClickable
import dev.openhongguo.Episode
import dev.openhongguo.Stream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private val SPEEDS = listOf(1.0f, 1.25f, 1.5f, 2.0f)

/**
 * S2 播放页：resolvePlayback → 下载 MP4 → CencDecryptor 解密到本地缓存 → ExoPlayer 播放。
 * 竖屏 9:16 居中、两侧剧照模糊底（低分辨率封面放大模拟）、进度条、上一集/下一集、
 * 选集面板、清晰度、倍速、自动连播、断点续播；评论/分享/下载/弹幕为预留位。
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun PlayerScreen(st: AppState, r: Route.Play) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var epId by remember(r.seriesId, r.epId, r.epNumber) { mutableStateOf(r.epId) }
    var epNumber by remember(r.seriesId, r.epId, r.epNumber) { mutableIntStateOf(r.epNumber) }
    var episodes by remember(r.seriesId) { mutableStateOf<List<Episode>>(emptyList()) }
    var streams by remember { mutableStateOf<List<Stream>>(emptyList()) }
    var qualityIdx by remember { mutableIntStateOf(0) }
    var epPanel by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("准备中…") }
    var err by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var speedIdx by remember { mutableIntStateOf(0) }
    var fav by remember(r.seriesId) { mutableStateOf(Prefs.isFav(r.seriesId)) }
    var curEp by remember { mutableStateOf(r.epId) }
    var loadToken by remember { mutableIntStateOf(0) }

    val cacheDir = remember { File(ctx.cacheDir, "play").apply { mkdirs() } }
    val player = remember { ExoPlayer.Builder(ctx).build() }

    suspend fun load(target: Episode, preferIdx: Int? = null) {
        val token = ++loadToken
        err = null; ready = false; playing = false; posMs = 0; durMs = 0
        status = "解析播放地址…"
        epId = target.id; epNumber = target.number; curEp = target.id
        Prefs.addHistory(Hist(r.seriesId, r.title, r.cover, target.number, target.id, System.currentTimeMillis()))
        try {
            val res = Repo.resolvePlayback(target.id)
            if (token != loadToken) return
            val pb = res.playback
            val list = pb.streams.sortedByDescending { it.height }
            if (list.isEmpty()) { err = "没有可用的播放地址"; return }
            streams = list
            val qi = (preferIdx ?: 0).let { if (it !in list.indices) 0 else it }   // 默认最高清晰度（1080p）
            qualityIdx = qi
            val chosen = list[qi]
            val uri: Uri
            if (pb.protected) {
                val key = res.contentKey?.key ?: ""
                if (key.isEmpty()) {
                    err = "解密密钥获取失败：" + (res.contentKeyError?.message ?: "未知")
                    return
                }
                val out = File(cacheDir, "${target.id}_${chosen.definition}.mp4")
                if (!out.exists() || out.length() < 10_000) {
                    val enc = File(cacheDir, "${target.id}_${chosen.definition}.enc")
                    status = "下载中 0%"
                    downloadTo(chosen.url, enc) { pct -> if (token == loadToken) status = "下载中 $pct%" }
                    if (token != loadToken) return
                    status = "解密中…"
                    if (!CencDecryptor.decrypt(enc, out, key)) { err = "解密失败（密钥或文件结构不匹配）"; return }
                    enc.delete()
                }
                uri = Uri.fromFile(out)
            } else {
                uri = Uri.parse(chosen.url)
            }
            if (token != loadToken) return
            status = "缓冲中…"
            player.setMediaItem(MediaItem.fromUri(uri))
            val resume = Prefs.pos(target.id)
            if (resume in 1_000..3_600_000) player.seekTo(resume)
            player.setPlaybackSpeed(SPEEDS[speedIdx])
            player.prepare()
            player.playWhenReady = true
        } catch (t: Throwable) {
            if (token == loadToken) err = t.message ?: t.toString()
        }
    }

    fun nextEpisode(step: Int = 1) {
        val idx = episodes.indexOfFirst { it.id == epId }
        val nxt = episodes.getOrNull(idx + step)
        if (nxt != null) scope.launch { load(nxt) } else st.showToast(if (step > 0) "已经是最后一集了" else "已经是第一集了")
    }

    LaunchedEffect(r.seriesId, r.epId, r.epNumber) {
        val eps = runCatching { Repo.listEpisodes(r.seriesId) }.getOrDefault(emptyList())
        episodes = eps
        // 没带 epId（如首页「播放第 1 集」）时，用刚拿到的分集列表定位到要播的那一集
        val target = eps.firstOrNull { it.id == epId }
            ?: eps.firstOrNull { it.number == epNumber }
            ?: eps.firstOrNull()
            ?: Episode(id = epId, number = epNumber)
        load(target)
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(s: Int) {
                when (s) {
                    Player.STATE_READY -> {
                        ready = true
                        status = ""
                        durMs = player.duration.coerceAtLeast(0)
                    }
                    Player.STATE_ENDED -> {
                        ready = false
                        scope.launch { nextEpisode(1) }
                    }
                    Player.STATE_BUFFERING -> if (ready) status = "缓冲中…"
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying && status.startsWith("缓冲")) status = ""
            }
            override fun onPlayerError(error: PlaybackException) {
                err = "播放失败：${error.errorCodeName} ${error.message ?: ""}"
            }
        }
        player.addListener(l)
        onDispose {
            runCatching { Prefs.savePos(curEp, player.currentPosition) }
            player.removeListener(l)
            player.release()
        }
    }

    LaunchedEffect(player) {
        var tick = 0
        while (true) {
            if (ready) {
                posMs = player.currentPosition
                if (player.duration > 0) durMs = player.duration
                if (tick % 10 == 0) Prefs.savePos(curEp, posMs)
            }
            tick++
            delay(500)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 剧照模糊底：取 40px 小图放大（API 28 无 Modifier.blur）
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(r.cover).size(40).build(),
            contentDescription = null, contentScale = ContentScale.Crop,
            alpha = 0.55f, modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xAA000000), Color(0x22000000), Color(0xCC000000)))
            )
        )

        AndroidView(
            factory = { ctx2 ->
                PlayerView(ctx2).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { it.player = player },
            // 竖屏剧在横屏里左右留模糊底；横屏剧自动铺满宽度（RESIZE_MODE_FIT）
            modifier = Modifier.fillMaxSize()
        )

        Row(
            Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleBtn("‹") { st.back() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, fontSize = 19.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
                Text(
                    "第 $epNumber 集" + (streams.getOrNull(qualityIdx)?.definition?.let { " · $it" } ?: ""),
                    fontSize = 13.sp, color = Color(0xFFDDDDDD)
                )
            }
            if (episodes.isNotEmpty()) {
                Text("第 $epNumber / ${episodes.size} 集", fontSize = 13.sp, color = Color(0xFFDDDDDD))
            }
        }

        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RailBtn(if (fav) "★\n已收藏" else "☆\n收藏") {
                val now = Prefs.toggleFav(Fav(r.seriesId, r.title, r.cover))
                fav = now
                st.showToast(if (now) "已收藏（本机）" else "已取消收藏")
            }
            RailBtn("💬\n评论") { st.showToast("评论（首版预留）") }
            RailBtn("⇪\n分享") { st.showToast("分享（首版预留）") }
            RailBtn("↓\n下载") { st.showToast("下载（首版预留）") }
        }

        if (err != null || !ready) {
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC111318)).padding(horizontal = 28.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (err != null) {
                    Text("播放失败", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Spacer(Modifier.height(6.dp))
                    Text(err!!, fontSize = 13.sp, color = Color(0xFFFFB4A8))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("重试", onClick = {
                            scope.launch {
                                val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
                                load(target)
                            }
                        }, primary = true)
                        TvButton("返回", onClick = { st.back() })
                    }
                } else {
                    Text(status.ifBlank { "加载中…" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = 34.dp, end = 34.dp, bottom = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmt(posMs), fontSize = 12.sp, color = Color(0xFFDDDDDD), fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(Color(0x55FFFFFF))
                ) {
                    val frac = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth(frac).height(6.dp).background(Color.White))
                }
                Spacer(Modifier.width(10.dp))
                Text(fmt(durMs), fontSize = 12.sp, color = Color(0xFFDDDDDD), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CtrlBtn("⏪ 10s") { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
                CtrlBtn(if (playing) "⏸ 暂停" else "▶ 播放", primary = true) {
                    if (player.isPlaying) player.pause()
                    else if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0); player.play() }
                    else player.play()
                }
                CtrlBtn("10s ⏩") { player.seekTo((player.currentPosition + 10_000).coerceAtMost(player.duration.coerceAtLeast(0))) }
                CtrlBtn("◀ 上一集") { nextEpisode(-1) }
                CtrlBtn("下一集 ▶") { nextEpisode(1) }
                Spacer(Modifier.weight(1f))
                CtrlBtn(if (epPanel) "选集 ▲" else "选集") { epPanel = !epPanel }
                CtrlBtn("清晰度 ${streams.getOrNull(qualityIdx)?.definition ?: "-"}") {
                    if (streams.size > 1) {
                        val next = (qualityIdx + 1) % streams.size
                        val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
                        scope.launch { load(target, next) }
                        st.showToast("清晰度：${streams[next].definition}")
                    } else st.showToast("只有一档清晰度")
                }
                CtrlBtn("倍速 ${SPEEDS[speedIdx]}x") {
                    speedIdx = (speedIdx + 1) % SPEEDS.size
                    player.setPlaybackSpeed(SPEEDS[speedIdx])
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("弹幕", fontSize = 13.sp, color = Color(0xFFCCCCCC), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    ResBadge()
                }
            }
        }

        if (epPanel) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 90.dp, top = 80.dp, bottom = 90.dp)
                    .width(520.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color(0xF2111318)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("选集", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("共 ${episodes.size} 集", fontSize = 12.sp, color = Color(0xFFAAAAAA))
                    Spacer(Modifier.weight(1f))
                    Text("返回键关闭", fontSize = 11.sp, color = Color(0xFF888888))
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    episodes.chunked(8).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(bottom = 7.dp)) {
                            row.forEach { e ->
                                val on = e.id == epId
                                Box(
                                    Modifier.size(54.dp, 38.dp)
                                        .tvClickable(RoundedCornerShape(9.dp)) {
                                            epPanel = false
                                            scope.launch { load(e) }
                                        }
                                        .background(if (on) Color.White else Color(0x22FFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${e.number}", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                        color = if (on) Color(0xFF111318) else Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CtrlBtn(text: String, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.height(42.dp).tvClickable(RoundedCornerShape(50), onClick)
            .background(if (primary) Color.White else Color(0x33FFFFFF))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            color = if (primary) Color(0xFF111318) else Color.White, maxLines = 1)
    }
}

@Composable
private fun RailBtn(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(58.dp).tvClickable(RoundedCornerShape(14.dp), onClick)
            .background(Color(0x33FFFFFF)),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private suspend fun downloadTo(url: String, dst: File, onProgress: (Int) -> Unit) =
    withContext(Dispatchers.IO) {
        val tmp = File(dst.parentFile, dst.name + ".part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9) hongguo-tv")
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        done += r
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct && pct % 4 == 0) { lastPct = pct; onProgress(pct) }
                        }
                    }
                }
            }
            if (dst.exists()) dst.delete()
            if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
        } finally {
            conn.disconnect()
        }
    }

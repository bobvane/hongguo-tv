package com.bobvane.hongguotv.ui.screens

import android.app.Activity
import android.view.LayoutInflater
import android.net.ConnectivityManager
import android.net.NetworkRequest
import android.net.Uri
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bobvane.hongguotv.data.CencDecryptor
import com.bobvane.hongguotv.data.Follow
import com.bobvane.hongguotv.data.Resume
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.PlayCache
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.DarkColors
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.FocusInk
import com.bobvane.hongguotv.ui.TvButton
import dev.openhongguo.Episode
import dev.openhongguo.OpenhongguoException
import dev.openhongguo.Season
import dev.openhongguo.Stream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private val SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val FOCUS_YELLOW = Color(0xFFFFD60A)
private val PANEL_BG = Color(0x40111318)   // 75% 透明（更透）

/** 弹窗类型：null / "ep" 选集 / "quality" 清晰度 / "speed" 倍速 */
private enum class Popup { NONE, EP, QUALITY, SPEED }

/** 已预缓存好的下一集：文件 + 码流列表 + 清晰度下标（切集时免解析、免缓冲，直接本地播放）。 */
private data class Prefetched(val ep: Episode, val file: File, val streams: List<Stream>, val qi: Int, val cookie: String)

/**
 * S2+ 播放页：resolvePlayback → 下载 MP4 → CencDecryptor 解密到本地缓存 → ExoPlayer 播放。
 * 竖屏 9:16 居中、两侧剧照模糊底、进度条、上一集/下一集、选集（含季）、清晰度/倍速弹窗、
 * 自动连播、断点续播；评论/分享/下载/弹幕为预留位。播放时保持屏幕常亮。
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun PlayerScreen(st: AppState, r: Route.Play) {
    CompositionLocalProvider(LocalTvColors provides DarkColors) {
        PlayerContent(st, r)
    }
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun PlayerContent(st: AppState, r: Route.Play) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var epId by remember(r.seriesId, r.epId, r.epNumber) { mutableStateOf(r.epId) }
    var epNumber by remember(r.seriesId, r.epId, r.epNumber) { mutableIntStateOf(r.epNumber) }
    var episodes by remember(r.seriesId) { mutableStateOf<List<Episode>>(emptyList()) }
    var seasons by remember(r.seriesId) { mutableStateOf<List<Season>>(emptyList()) }
    var seasonIdx by remember(r.seriesId) { mutableIntStateOf(0) }
    var seasonSeriesId by remember(r.seriesId) { mutableStateOf(r.seriesId) }
    var streams by remember { mutableStateOf<List<Stream>>(emptyList()) }
    var qualityIdx by remember { mutableIntStateOf(0) }
    var qualityDef by remember { mutableStateOf("") }
    var albumId by remember(r.seriesId) { mutableStateOf(r.seriesId) }
    var followed by remember { mutableStateOf(Prefs.isFollow(r.seriesId, r.seriesId, r.title)) }
    var followFocused by remember { mutableStateOf(false) }
    var popup by remember { mutableStateOf(Popup.NONE) }
    val epScroll = rememberScrollState()
    val density = LocalDensity.current
    var status by remember { mutableStateOf("准备中…") }
    var err by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var wantPlaying by remember { mutableStateOf(false) }
    var manualPaused by remember { mutableStateOf(false) }
    var pausedPosMs by remember { mutableLongStateOf(0L) }
    var decoderBroken by remember { mutableStateOf(false) }
    var decoderRecovering by remember { mutableStateOf(false) }
    var decoderRetries by remember { mutableIntStateOf(0) }
    var corruptRepairEp by remember { mutableStateOf("") }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var speedIdx by remember { mutableIntStateOf(1) }
    var curEp by remember { mutableStateOf(r.epId) }
    var loadToken by remember { mutableIntStateOf(0) }
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    var prefetchEpId by remember { mutableStateOf<String?>(null) }
    var prefetched by remember { mutableStateOf<Prefetched?>(null) }
    var epsLoading by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var autoNextDoneFor by remember { mutableStateOf("") }
    var playerRetry by remember { mutableIntStateOf(0) }
    val osdHideSec = remember { Prefs.osdHideSec }
    var osdVisible by remember { mutableStateOf(true) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val scrubInteraction = remember { MutableInteractionSource() }
    val scrubFocused by scrubInteraction.collectIsFocusedAsState()
    val scrubFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var lastScrubAt by remember { mutableStateOf(0L) }
    LaunchedEffect(FocusBus.pending) {
        if (FocusBus.pending != "player:scrub") return@LaunchedEffect
        repeat(12) {
            kotlinx.coroutines.delay(80)
            runCatching { scrubFocus.requestFocus() }
            if (scrubFocused) return@repeat
        }
    }
    var pokeKey by remember { mutableIntStateOf(0) }
    var immersive by remember { mutableStateOf(false) }
    var netTick by remember { mutableIntStateOf(0) }
    var showNextSeason by remember { mutableStateOf(false) }
    var nextSeasonCountdown by remember { mutableIntStateOf(5) }
    var dialogFocusNext by remember { mutableStateOf(true) }

    val cacheDir = remember { File(ctx.cacheDir, "play").apply { mkdirs() } }
    val decryptMutex = remember { Mutex() }
    // 播放缓存规则：只保留当前集 + 下一集，其余立即清掉（上限 1.5GB）
    fun prunePlayCache(curId: String) {
        val i = episodes.indexOfFirst { it.id == curId }
        val keep = LinkedHashSet<String>()
        keep.add(curId)
        episodes.getOrNull(i + 1)?.let { keep.add(it.id) }
        // 文件清理放到 IO 线程，避免播放/起播时卡主线程
        scope.launch(Dispatchers.IO) { decryptMutex.withLock { runCatching { PlayCache.cleanup(cacheDir, keep) } } }
    }
    val bufferSec = remember { Prefs.bufferSec }
    val player = remember {
        val minBuf = maxOf(bufferSec * 1000, 15_000)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuf, maxOf(minBuf * 4, 120_000), 2_500, 5_000)
            .build()
        ExoPlayer.Builder(ctx).setLoadControl(loadControl).build()
    }
    fun scrubSeek(deltaMs: Long) {
        val base = scrubPreviewMs ?: player.currentPosition
        val max = player.duration.coerceAtLeast(0L)
        val next = (base + deltaMs).coerceIn(0L, max)
        scrubPreviewMs = next
        player.seekTo(next)
    }
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val rootFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var rootFocused by remember { mutableStateOf(false) }
    var initialFocusDone by remember { mutableStateOf(false) }
    var initialReadyFocusDone by remember { mutableStateOf(false) }
    var lastOsdKey by remember { mutableStateOf("player:play") }
    LaunchedEffect(FocusBus.active) {
        val k = FocusBus.active
        if (k != null && k.startsWith("player:")) lastOsdKey = k
    }
    val popupCurrentFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var popupCurrentFocused by remember { mutableStateOf(false) }

    /** 单剧唯一续播断点：每部剧只留最后一个有效位置；接近片尾视为已看完并清除。 */
    fun saveCurrentResume(pos: Long, dur: Long = player.duration) {
        if (curEp.isBlank() || pos <= 1500) return
        val completed = dur > 0 && (dur - pos <= 15_000 || pos >= dur * 0.95)
        if (completed) {
            Prefs.clearResume(albumId, r.title)
            Log.d("ohg", "resume cleared (completed) ep=$curEp pos=$pos dur=$dur")
            return
        }
        val sIdx = seasons.getOrNull(seasonIdx)?.index ?: (seasonIdx + 1)
        Prefs.saveResume(Resume(albumId, seasonSeriesId, sIdx, curEp, epNumber, pos, dur, r.title, System.currentTimeMillis()))
    }

    /** 追更进度：把当前季/集/断点写回本机追更记录（未追更则空操作）。 */
    fun syncFollowProgress(target: Episode, pos: Long = 0L) {
        if (target.id.isBlank()) return
        val sIdx = seasons.getOrNull(seasonIdx)?.index ?: (seasonIdx + 1)
        Prefs.updateFollowProgress(albumId, albumId, seasonSeriesId, r.title, sIdx, seasonSeriesId, target.number, target.id, pos)
    }

    // 直接播本地已解密缓存（预取好的下一集/已缓存集）：不走网络解析，断网也能连播
    fun playLocal(target: Episode, file: File, list: List<Stream>? = null, qi: Int? = null, resumeMs: Long = 0L) {
        // 同一集重载/重试时保留用户暂停状态；换集则恢复播放
        val keepPaused = manualPaused && target.id == curEp
        epId = target.id; epNumber = target.number; curEp = target.id
        Prefs.addHistory(Hist(seasonSeriesId, r.title, r.cover, target.number, target.id, System.currentTimeMillis()))
        syncFollowProgress(target)
        if (list != null) {
            streams = list; qualityIdx = qi ?: 0
            qualityDef = list.getOrNull(qi ?: 0)?.definition ?: ""
        } else {
            streams = emptyList(); qualityIdx = 0
            // 本地缓存文件名是 <剧集id>_<清晰度>.mp4，直接取清晰度显示
            qualityDef = file.name.removePrefix("${target.id}_").removeSuffix(".mp4").takeIf { it.isNotBlank() && !it.contains(".") } ?: "1080p"
        }
        prefetched = null
        prefetchJob?.cancel(); prefetchJob = null; prefetchEpId = null
        autoNextDoneFor = ""
        status = ""
        bufferedMs = 0L
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        if (resumeMs in 1_000..3_600_000) player.seekTo(resumeMs)
        player.setPlaybackSpeed(SPEEDS[speedIdx])
        player.prepare()
        started = true
        decoderRecovering = false
        if (!keepPaused) { manualPaused = false; decoderBroken = false; decoderRetries = 0 }
        player.playWhenReady = !keepPaused
        Log.d("ohg", "playLocal ${target.id} keepPaused=$keepPaused pos=${player.currentPosition}")
        prunePlayCache(target.id)
    }

    /** 解码器异常时直接用已解密缓存重建播放器（不走网络解析、不触发重连卡片）；返回 false 表示没有本地缓存文件。 */
    fun recoverLocal(target: Episode, posMs: Long, keepPaused: Boolean, reason: String): Boolean {
        val file = cacheDir.listFiles { f -> f.name.startsWith("${target.id}_") && f.name.endsWith(".mp4") && f.length() > 10_000 }
            ?.maxByOrNull { it.length() } ?: return false
        loadToken++
        err = null
        status = ""
        epId = target.id; epNumber = target.number; curEp = target.id
        val qDef = file.name.removePrefix("${target.id}_").removeSuffix(".mp4").takeIf { it.isNotBlank() && !it.contains(".") }
        if (qDef != null) qualityDef = qDef
        decoderRecovering = true
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        val seekPos = posMs.coerceAtLeast(0)
        if (seekPos > 0) player.seekTo(seekPos)
        player.setPlaybackSpeed(SPEEDS[speedIdx])
        player.playWhenReady = false
        manualPaused = keepPaused
        if (!keepPaused) decoderBroken = false
        player.prepare()
        player.playWhenReady = !keepPaused
        started = true
        Log.d("ohg", "recoverLocal ep=${target.id} pos=$seekPos keepPaused=$keepPaused reason=$reason q=$qDef")
        return true
    }


    // 播放时保持屏幕常亮（拦截系统屏保/休眠）
    DisposableEffect(Unit) {
        val w = (ctx as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // 像腾讯视频/爱奇艺一样监听系统网络变化：网络恢复时立刻叫醒重试等待，不用等退避倒计时，更不用退 App
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                scope.launch { netTick++ }
            }
        }
        val ok = runCatching { cm?.registerNetworkCallback(NetworkRequest.Builder().build(), cb) }.isSuccess
        onDispose { if (ok) runCatching { cm?.unregisterNetworkCallback(cb) } }
    }

    // 当前集就绪后，后台把下一集（同清晰度）下载+解密到缓存；切集时直接本地播放
    fun prefetchNext(curId: String) {
        val idx = episodes.indexOfFirst { it.id == curId }
        val nxt = episodes.getOrNull(idx + 1) ?: return
        if (prefetched?.ep?.id == nxt.id && prefetched?.file?.exists() == true) return
        if (prefetchEpId == nxt.id && prefetchJob?.isActive == true) return
        if (!PlayCache.hasFreeSpace(ctx)) return // 剩余空间 <100MB 不预取（参考爱奇艺）
        val qi = qualityIdx
        val cookieAtStart = Prefs.sessionCookie
        prefetchEpId = nxt.id
        prefetchJob = scope.launch {
            runCatching {
                val res = Repo.resolvePlayback(nxt.id)
                val pb = res.playback
                if (!pb.protected) return@runCatching
                val key = res.contentKey?.key ?: return@runCatching
                val list = pb.streams.sortedByDescending { it.height }
                val qi2 = qi.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                val chosen = list.getOrNull(qi2) ?: return@runCatching
                // 下载 + 解密全部在 IO 线程完成，绝不阻塞主线程/正在播放的画面
                val pf = withContext(Dispatchers.IO) {
                    val out = File(cacheDir, "${nxt.id}_${chosen.definition}.mp4")
                    if (!out.exists() || out.length() < 10_000) {
                        val enc = File(cacheDir, "${nxt.id}_${chosen.definition}.enc")
                        downloadTo(chosen.url, enc) { }
                        Log.d("ohg", "prefetch decrypt ${nxt.id} thread=${Thread.currentThread().name}")
                        val ok = decryptMutex.withLock { CencDecryptor.decrypt(enc, out, key) }
                        if (ok) enc.delete()
                    }
                    if (out.exists() && out.length() > 10_000) Prefetched(nxt, out, list, qi2, cookieAtStart) else null
                }
                if (pf != null) prefetched = pf
            }
            prefetchEpId = null
        }
    }

    suspend fun load(target: Episode, preferIdx: Int? = null, resumeMs: Long = 0L) {
        val token = ++loadToken
        val keepPaused = manualPaused && target.id == curEp
        err = null; ready = false; playing = false; posMs = 0; durMs = 0; bufferedMs = 0L; started = false; decoderRecovering = false
        // 下一集已预缓存好：跳过网络解析与起播缓冲，直接本地播放（切集无停顿）
        fun canUsePrefetch(pf: Prefetched?): Boolean =
            preferIdx == null && pf != null && pf.ep.id == target.id && pf.file.exists() &&
                pf.file.length() > 10_000 && pf.cookie == Prefs.sessionCookie
        val pf = prefetched
        if (canUsePrefetch(pf)) {
            playLocal(target, pf!!.file, pf.streams, pf.qi, resumeMs)
            return
        }
        val pj = prefetchJob
        if (prefetchEpId == target.id && pj != null && pj.isActive) {
            // 正好在预缓存这一集：等它下完/解完；join 完再检查一次，预取成功就直接本地播放，不再重新联网解析
            status = "正在准备下一集…"
            runCatching { pj.join() }
            val pf2 = prefetched
            if (canUsePrefetch(pf2)) {
                playLocal(target, pf2!!.file, pf2.streams, pf2.qi, resumeMs)
                return
            }
        } else {
            prefetchJob?.cancel(); prefetchJob = null; prefetchEpId = null
        }
        // 缓存目录里已经有这一集的已解密文件（预取完成但状态丢失等）：直接本地播放
        if (preferIdx == null) {
            val cached = withContext(Dispatchers.IO) {
                cacheDir.listFiles { f -> f.name.startsWith("${target.id}_") && f.name.endsWith(".mp4") && f.length() > 10_000 }
                    ?.maxByOrNull { it.length() }
            }
            if (cached != null) {
                playLocal(target, cached, resumeMs = resumeMs)
                return
            }
        }
        autoNextDoneFor = ""
        epId = target.id; epNumber = target.number; curEp = target.id
        Prefs.addHistory(Hist(seasonSeriesId, r.title, r.cover, target.number, target.id, System.currentTimeMillis()))
        syncFollowProgress(target)
        var attempt = 0
        // 网络失败不再退出/卡死：自动退避重试，每次重建客户端和连接，网络恢复后自动继续播放
        while (true) {
            if (token != loadToken) return
            if (attempt == 0) status = "解析播放地址…"
            try {
                val res = Repo.resolvePlayback(target.id)
                if (token != loadToken) return
                val pb = res.playback
                val list = pb.streams.sortedByDescending { it.height }
                if (list.isEmpty()) { err = "没有可用的播放地址"; status = ""; return }
                streams = list
                val qi = (preferIdx ?: 0).let { if (it !in list.indices) 0 else it }   // 默认最高清晰度（1080p）
                qualityIdx = qi
                val chosen = list[qi]
                qualityDef = chosen.definition
                val uri: Uri
                if (pb.protected) {
                    val key = res.contentKey?.key ?: ""
                    if (key.isEmpty()) {
                        err = "解密密钥获取失败：" + (res.contentKeyError?.message ?: "未知"); status = ""
                        return
                    }
                    val out = File(cacheDir, "${target.id}_${chosen.definition}.mp4")
                    if (!out.exists() || out.length() < 10_000) {
                        val enc = File(cacheDir, "${target.id}_${chosen.definition}.enc")
                        status = "下载中 0%"
                        downloadTo(chosen.url, enc) { pct -> if (token == loadToken) status = "下载中 $pct%" }
                        if (token != loadToken) return
                        status = "解密中…"
                        val decrypted = withContext(Dispatchers.IO) {
                            Log.d("ohg", "load decrypt ${target.id} thread=${Thread.currentThread().name}")
                            val ok = decryptMutex.withLock { CencDecryptor.decrypt(enc, out, key) }
                            if (ok) enc.delete()
                            ok
                        }
                        if (!decrypted) { err = "解密失败（密钥或文件结构不匹配）"; status = ""; return }
                    }
                    uri = Uri.fromFile(out)
                } else {
                    uri = Uri.parse(chosen.url)
                }
                if (token != loadToken) return
                status = "缓冲中…"
                player.setMediaItem(MediaItem.fromUri(uri))
                if (resumeMs in 1_000..3_600_000) player.seekTo(resumeMs)
                player.setPlaybackSpeed(SPEEDS[speedIdx])
                player.playWhenReady = false
                player.prepare()
                // 起播缓冲：只对网络流（非本地文件）等缓冲够 bufferSec 秒；本地完整文件直接播
                if (uri.scheme != "file") {
                    val needMs = bufferSec * 1000L
                    val t0 = System.currentTimeMillis()
                    while (System.currentTimeMillis() - t0 < 20_000) {
                        if (token != loadToken) return
                        val dur = player.duration
                        val buffered = player.bufferedPosition
                        if (player.playbackState == Player.STATE_READY && (dur in 1..needMs || buffered >= needMs)) break
                        if (player.playbackState == Player.STATE_ENDED) break
                        status = "缓冲中 ${(buffered / 1000).coerceAtLeast(0)}s / ${bufferSec}s…"
                        delay(100)
                    }
                    if (token != loadToken) return
                }
                started = true
                decoderRecovering = false
                if (!keepPaused) { manualPaused = false; decoderBroken = false }
                player.playWhenReady = !keepPaused
                Log.d("ohg", "load ready ${target.id} keepPaused=$keepPaused pos=${player.currentPosition}")
                prunePlayCache(target.id)
                if (token == loadToken) status = ""
                return
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (token != loadToken) return
                val retryable = t is java.io.IOException || (t is OpenhongguoException && t.retryable)
                if (!retryable) {
                    err = t.message ?: t.toString(); status = ""
                    return
                }
                attempt++
                Log.d("ohg", "load retry #$attempt (${target.id}): ${t.javaClass.simpleName}: ${t.message}")
                val waitMs = when { attempt <= 2 -> 2000L; attempt <= 4 -> 4000L; else -> 6000L }
                Repo.resetNetwork()
                err = null
                ready = false
                status = "连接中断，${waitMs / 1000} 秒后自动重试（第 $attempt 次）…"
                val tickAtWait = netTick
                var waited = 0L
                while (waited < waitMs && token == loadToken && netTick == tickAtWait) {
                    delay(150)
                    waited += 150
                }
                if (token != loadToken) return
                status = if (netTick != tickAtWait) "网络已恢复，正在重新连接…" else "正在重新连接（第 $attempt 次）…"
            }
        }
    }

    /** 用户按暂停：记录精确位置并保存，避免解码器恢复/重试后位置回退。 */
    fun pausePlayback() {
        pausedPosMs = player.currentPosition.coerceAtLeast(0)
        saveCurrentResume(pausedPosMs)
        manualPaused = true
        player.pause()
        Log.d("ohg", "user pause pos=$pausedPosMs")
    }

    /** 用户按播放 / 错误后按 OK：按当前状态选择本地恢复或继续播放；绝不自动被错误重试触发。 */
    fun resumePlayback() {
        val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
        val wasBroken = decoderBroken || err != null || !started || player.playbackState == Player.STATE_IDLE
        manualPaused = false
        decoderBroken = false
        decoderRetries = 0
        playerRetry = 0
        corruptRepairEp = ""
        if (decoderRecovering) {
            Log.d("ohg", "user play during decoder recovery pos=${player.currentPosition}")
            runCatching { player.play() }
            return
        }
        if (wasBroken) {
            err = null
            val pos = pausedPosMs
            if (recoverLocal(target, pos, keepPaused = false, reason = "user-play")) {
                Log.d("ohg", "user play -> local recover pos=$pos")
            } else {
                scope.launch { load(target, qualityIdx.takeIf { streams.isNotEmpty() }, pausedPosMs) }
            }
            return
        }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
        Log.d("ohg", "user play pos=${player.currentPosition}")
    }

    fun newEpisodeReset() {
        manualPaused = false
        pausedPosMs = 0L
        decoderBroken = false
        decoderRecovering = false
        decoderRetries = 0
        playerRetry = 0
        corruptRepairEp = ""
    }

    /** ExoPlayer onPlayerError：解码器/MediaCodec 异常与网络/IO 异常分开处理。 */
    fun handlePlayerError(error: PlaybackException) {
        val decoderErr = isDecoderPlaybackError(error)
        val corruptErr = isCorruptSourceError(error)
        if (!manualPaused) {
            val p = player.currentPosition.coerceAtLeast(0)
            if (p > 0) pausedPosMs = p   // 记录当前播放位置，错误后重试/恢复都从这里继续
        }
        Log.d("ohg", "playerError code=${error.errorCodeName} decoder=$decoderErr corrupt=$corruptErr manualPaused=$manualPaused wantPlaying=$wantPlaying pausedPos=$pausedPosMs decoderRetries=$decoderRetries playerRetry=$playerRetry msg=${error.message} cause=${error.cause?.javaClass?.simpleName}:${error.cause?.message}")
        if (decoderErr) {
            val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
            if (manualPaused) {
                decoderRetries++
                val pos = if (pausedPosMs > 0) pausedPosMs else player.currentPosition.coerceAtLeast(0)
                pausedPosMs = pos
                saveCurrentResume(pos)
                if (decoderRetries <= 1) {
                    decoderRecovering = true
                    err = null
                    status = ""
                    Log.d("ohg", "decoder error while paused -> silent local recovery #$decoderRetries pos=$pos")
                    scope.launch {
                        delay(120)
                        val keep = manualPaused
                        if (!recoverLocal(target, if (keep) pausedPosMs else pos, keepPaused = keep, reason = "paused-decoder-error")) {
                            decoderRecovering = false
                            if (keep) {
                                decoderBroken = true; ready = false; started = true; err = null; status = ""
                            } else {
                                load(target, qualityIdx.takeIf { streams.isNotEmpty() }, pos)
                            }
                        }
                    }
                } else {
                    decoderRecovering = false
                    decoderBroken = true
                    ready = false; started = true; err = null; status = ""
                    Log.d("ohg", "decoder error while paused -> recovery capped; waiting for user play")
                }
            } else {
                decoderRetries++
                val pos = player.currentPosition.coerceAtLeast(0)
                if (decoderRetries <= 2) {
                    decoderRecovering = true
                    err = null
                    status = ""
                    Log.d("ohg", "decoder error while playing -> local recovery #$decoderRetries pos=$pos")
                    scope.launch {
                        delay(350)
                        if (manualPaused) {
                            val p = if (pausedPosMs > 0) pausedPosMs else pos
                            if (!recoverLocal(target, p, keepPaused = true, reason = "paused-during-decoder-recovery")) {
                                decoderRecovering = false; decoderBroken = true; ready = false; started = true
                            }
                        } else {
                            if (!recoverLocal(target, pos, keepPaused = false, reason = "playing-decoder-error")) {
                                decoderRecovering = false
                                load(target, qualityIdx.takeIf { streams.isNotEmpty() }, pos)
                            }
                        }
                    }
                } else {
                    decoderRecovering = false
                    ready = false; started = true
                    err = "解码器异常（硬件解码失败）"
                    status = ""
                    Log.d("ohg", "decoder error while playing -> cap reached")
                }
            }
        } else if (corruptErr) {
            // 源文件/本地缓存损坏（如 Mp4Extractor Invalid NAL length）：删掉该集缓存，重新解析地址+下载+解密一次
            val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
            val pos = if (manualPaused) pausedPosMs else player.currentPosition.coerceAtLeast(0).let { p -> if (p > 0) p else pausedPosMs }
            if (pos > 0) { pausedPosMs = pos; saveCurrentResume(pos) }
            if (corruptRepairEp != target.id) {
                corruptRepairEp = target.id
                decoderRecovering = false
                err = null
                ready = false
                started = false
                status = "缓存文件损坏，正在重新下载…"
                Log.d("ohg", "corrupt source error ep=${target.id} pos=$pos -> delete cache & re-download once")
                player.stop()
                if (prefetched?.ep?.id == target.id) { prefetched = null; prefetchJob?.cancel(); prefetchJob = null; prefetchEpId = null }
                scope.launch {
                    withContext(Dispatchers.IO) {
                        decryptMutex.withLock {
                            runCatching { cacheDir.listFiles { f -> f.name.startsWith("${target.id}_") }?.forEach { it.delete() } }
                        }
                    }
                    if (epId != target.id) return@launch
                    load(target, resumeMs = pos)
                }
            } else {
                decoderRecovering = false
                player.stop()
                ready = false; started = true; playing = false
                err = "源文件损坏（第 $epNumber 集解析失败）"
                status = ""
                Log.d("ohg", "corrupt source error ep=${target.id} -> repair already tried, waiting user")
                scope.launch(Dispatchers.IO) {
                    decryptMutex.withLock {
                        runCatching { cacheDir.listFiles { f -> f.name.startsWith("${target.id}_") }?.forEach { it.delete() } }
                    }
                }
            }
        } else if (playerRetry < 2) {
            playerRetry++
            status = "播放出错，正在自动重试（$playerRetry/2）…"
            scope.launch {
                delay(900)
                val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
                load(target, qualityIdx.takeIf { streams.isNotEmpty() })
            }
        } else {
            err = "播放失败：${error.errorCodeName} ${error.message ?: ""}"
            status = ""
        }
    }

    suspend fun ensureSeasons() {
        if (seasons.isEmpty()) {
            runCatching { Repo.seasons(seasonSeriesId) }.onSuccess { album ->
                if (album.seasons.isNotEmpty()) {
                    seasons = album.seasons
                    if (album.id.isNotBlank()) albumId = album.id
                    followed = Prefs.isFollow(albumId, seasonSeriesId, r.title)
                    val i = album.seasons.indexOfFirst { it.seriesId == seasonSeriesId }
                    if (i >= 0) seasonIdx = i
                }
            }
        }
    }
    /** 当前季的下一季（按季序号 index 取最近的一季，避免季列表顺序异常）。 */
    fun nextSeasonPair(): Pair<Int, Season>? {
        val cur = seasons.getOrNull(seasonIdx)
        if (cur != null) {
            val cand = seasons.withIndex().filter { it.value.index > cur.index }.minByOrNull { it.value.index }
            if (cand != null) return cand.index to cand.value
        }
        val ni = seasonIdx + 1
        return if (ni in seasons.indices) ni to seasons[ni] else null
    }
    fun cancelNextSeason() {
        showNextSeason = false
        osdVisible = true
        pokeKey++
        val origin = FocusBus.popOrigin()
        if (origin != null) FocusBus.request(origin)
    }
    fun jumpNextSeason() {
        val pair = nextSeasonPair() ?: return
        val (ni, sn) = pair
        showNextSeason = false
        popup = Popup.NONE
        osdVisible = true
        seasonIdx = ni
        seasonSeriesId = sn.seriesId
        newEpisodeReset()
        ready = false; playing = false; started = false; err = null
        status = "正在进入下一季…"
        scope.launch {
            var attempt = 0
            while (true) {
                if (seasonSeriesId != sn.seriesId || seasonIdx != ni) return@launch
                if (attempt > 0) status = "正在重新连接（第 $attempt 次）…"
                val eps = runCatching { Repo.listEpisodes(sn.seriesId) }.getOrNull().orEmpty()
                if (eps.isNotEmpty()) {
                    episodes = eps
                    val first = eps.firstOrNull { it.number == 1 } ?: eps.minByOrNull { it.number } ?: eps.first()
                    load(first)
                    return@launch
                }
                attempt++
                Repo.resetNetwork()
                val waitMs = when { attempt <= 2 -> 2000L; attempt <= 4 -> 4000L; else -> 6000L }
                status = "连接中断，${waitMs / 1000} 秒后自动重试（第 $attempt 次）…"
                val tickAt = netTick
                var waited = 0L
                while (waited < waitMs && seasonSeriesId == sn.seriesId && netTick == tickAt) { delay(150); waited += 150 }
            }
        }
    }
    fun nextEpisode(step: Int = 1) {
        scope.launch {
            var eps = episodes
            // 分集列表没拉到/当前集不在列表里：重新拉一次再找下一集，避免失败后永远不跳集
            if (eps.isEmpty() || eps.none { it.id == epId }) {
                val fresh = runCatching { Repo.listEpisodes(seasonSeriesId) }.getOrNull()
                if (!fresh.isNullOrEmpty()) { eps = fresh; episodes = fresh }
            }
            val idx = eps.indexOfFirst { it.id == epId }
            val nxt = if (idx >= 0) eps.getOrNull(idx + step) else null
            if (nxt != null) {
                newEpisodeReset()
                load(nxt)
            } else if (step > 0 && idx >= 0) {
                // 本季最后一集：如果有下一季，弹出 5 秒自动跳转提示
                ensureSeasons()
                if (nextSeasonPair() != null) {
                    popup = Popup.NONE
                    osdVisible = true
                    showNextSeason = true
                } else {
                    st.showToast("已经是最后一集了")
                }
            } else {
                st.showToast(if (step > 0) "已经是最后一集了" else "已经是第一集了")
            }
        }
    }
    fun maybeAutoNext() {
        if (autoNextDoneFor == epId) return
        autoNextDoneFor = epId
        nextEpisode(1)
    }

    // 本季最后一集播完：默认焦点在「下一季」，5 秒倒计时不操作自动跳转下一季
    LaunchedEffect(showNextSeason) {
        if (showNextSeason) {
            dialogFocusNext = true
            nextSeasonCountdown = 5
            while (showNextSeason && nextSeasonCountdown > 0) {
                delay(1000)
                if (showNextSeason) nextSeasonCountdown -= 1
            }
            if (showNextSeason && nextSeasonCountdown <= 0) jumpNextSeason()
        }
    }

    LaunchedEffect(r.seriesId, r.epId, r.epNumber) {
        // 季列表（单季剧只有一项）
        runCatching { Repo.seasons(r.seriesId) }.onSuccess { album ->
            if (album.seasons.isNotEmpty()) {
                seasons = album.seasons
                if (album.id.isNotBlank()) albumId = album.id
                followed = Prefs.isFollow(albumId, seasonSeriesId, r.title)
                val i = album.seasons.indexOfFirst { it.seriesId == r.seriesId }
                if (i >= 0) seasonIdx = i
            }
        }
        val eps = runCatching { Repo.listEpisodes(r.seriesId) }.getOrDefault(emptyList())
        episodes = eps
        // 没带 epId（如首页「播放第 1 集」）时，用刚拿到的分集列表定位到要播的那一集
        val target = eps.firstOrNull { it.id == epId }
            ?: eps.firstOrNull { it.number == epNumber }
            ?: eps.firstOrNull()
            ?: Episode(id = epId, number = epNumber)
        load(target, resumeMs = if (target.id == r.epId) r.resumeMs else 0L)
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(s: Int) {
                Log.d("ohg", "state=$s pos=${player.currentPosition} manualPaused=$manualPaused decoderRecovering=$decoderRecovering")
                when (s) {
                    Player.STATE_READY -> {
                        ready = true
                        decoderRecovering = false
                        status = ""
                        durMs = player.duration.coerceAtLeast(0)
                        // 新一集真正起播后，允许它播完时再次自动连播
                        autoNextDoneFor = ""
                    }
                    Player.STATE_ENDED -> {
                        ready = false
                        decoderRecovering = false
                        Prefs.clearResume(albumId, r.title)
                        maybeAutoNext()
                    }
                    Player.STATE_BUFFERING -> if (ready) status = "缓冲中…"
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wantPlaying = playWhenReady
                Log.d("ohg", "playWhenReady=$playWhenReady reason=$reason manualPaused=$manualPaused")
                // 暂停状态下任何非用户主动的自动起播都立即按回暂停
                if (playWhenReady && manualPaused) {
                    Log.d("ohg", "blocked auto-resume while paused (reason=$reason)")
                    player.pause()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying && status.startsWith("缓冲")) status = ""
            }
            override fun onPlayerError(error: PlaybackException) {
                handlePlayerError(error)
            }
        }
        player.addListener(l)
        onDispose {
            runCatching { saveCurrentResume(player.currentPosition) }
            player.removeListener(l)
            player.release()
        }
    }

    // 仅首次进入/首次就绪时给「暂停/播放」一个默认焦点；之后换集/起播不再抢焦点
    LaunchedEffect(Unit) {
        if (!initialFocusDone) {
            initialFocusDone = true
            delay(120)
            FocusBus.clear()
            FocusBus.request("player:play")
        }
    }
    LaunchedEffect(ready) {
        if (ready && !initialReadyFocusDone) {
            initialReadyFocusDone = true
            FocusBus.request(lastOsdKey)
        }
    }

    LaunchedEffect(player) {
        var tick = 0
        var endTicks = 0
        var stableTicks = 0
        var stableEp = ""
        while (true) {
            if (ready) {
                posMs = player.currentPosition
                if (player.duration > 0) durMs = player.duration
                bufferedMs = maxOf(player.bufferedPosition, posMs).coerceIn(0L, durMs.coerceAtLeast(0L))
                if (tick % 10 == 0) {
                    saveCurrentResume(posMs)
                    if (followed) syncFollowProgress(episodes.firstOrNull { it.id == curEp } ?: Episode(id = curEp, number = epNumber), posMs)
                }
                if (epId != stableEp) { stableEp = epId; stableTicks = 0 }
                // 连续稳定播放 10 秒才清零重试计数，避免每次 READY 都清零造成错误无限重试
                if (player.isPlaying && wantPlaying && !manualPaused) {
                    stableTicks++
                    if (stableTicks == 20) {
                        if (decoderRetries != 0 || playerRetry != 0) Log.d("ohg", "stable playback 10s -> reset retry counters")
                        decoderRetries = 0; playerRetry = 0
                    }
                } else {
                    stableTicks = 0
                }
                val remain = durMs - posMs
                // 参考腾讯 EpisodePreloadModule：剩余播放时间降到 60 秒内才预取下一集（解密在 IO 线程，不卡主线程）
                if (remain in 1..60_000L && epId.isNotBlank()) prefetchNext(epId)
                // 兜底：硬件解码/个别设备偶尔不回调 STATE_ENDED 时，播放头停在片尾且 playWhenReady=true，连续确认后也自动下一集
                if (durMs > 0 && posMs >= durMs - 250 && player.playWhenReady && !player.isPlaying && !manualPaused) {
                    endTicks++
                    if (endTicks >= 2) { endTicks = 0; ready = false; maybeAutoNext() }
                } else {
                    endTicks = 0
                }
            }
            tick++
            delay(500)
        }
    }



    // 控制栏自动隐藏（秒数可在设置里改：3 / 5 / 8，默认 3）；弹窗打开或全屏时不隐藏
    LaunchedEffect(pokeKey, popup, osdHideSec, immersive, ready) {
        if (ready && popup == Popup.NONE && !immersive && osdHideSec > 0) {
            delay(osdHideSec * 1000L)
            osdVisible = false
        }
    }
    // 隐藏时把焦点放到不可见的根节点（保证任意键能唤回控制栏）；
    // 唤回时回到隐藏前最后所在的播放器控件，而不是一律跳到「暂停/播放」。
    LaunchedEffect(osdVisible) {
        if (!osdVisible) {
            delay(60)
            runCatching { rootFocus.requestFocus() }
        } else if (popup == Popup.NONE && rootFocused) {
            delay(80)
            FocusBus.request(lastOsdKey)
        }
    }
    // 弹窗（倍速/清晰度/选集）打开后把遥控焦点直接定位到当前集/当前清晰度/当前倍速；关闭后恢复打开弹窗前的焦点
    var popupOriginPushed by remember { mutableStateOf(false) }
    LaunchedEffect(popup) {
        popupCurrentFocused = false
        if (popup != Popup.NONE && !immersive) {
            if (!popupOriginPushed) { FocusBus.pushOrigin(FocusBus.active); popupOriginPushed = true }
            // 选集弹窗：先滚动到当前集所在行（12 列，每行 32dp 按钮 + 6dp 间距），再聚焦当前集
            if (popup == Popup.EP) {
                delay(60)
                val idx = episodes.indexOfFirst { it.id == epId }
                if (idx >= 0) {
                    val row = idx / 12
                    val y = with(density) { (row * 38).dp.roundToPx() }
                    runCatching { epScroll.scrollTo(y.coerceIn(0, epScroll.maxValue)) }
                }
            }
            repeat(12) {
                runCatching { popupCurrentFocus.requestFocus() }
                delay(80)
                if (popupCurrentFocused) return@LaunchedEffect
            }
        } else if (popup == Popup.NONE && osdVisible && popupOriginPushed) {
            popupOriginPushed = false
            val origin = FocusBus.popOrigin()
            if (origin != null) FocusBus.request(origin)
        }
    }

    // Debug-only 故障注入：用 adb broadcast 模拟解码器/网络错误，验证错误分类与暂停保持（Release 不包含）
    if (com.bobvane.hongguotv.BuildConfig.DEBUG) {
        DisposableEffect(Unit) {
            val br = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                    when (intent?.action) {
                        "com.bobvane.hongguotv.DEBUG_DECODER_ERROR" -> {
                            Log.d("ohg", "DEBUG inject decoder error manualPaused=$manualPaused pos=${player.currentPosition}")
                            handlePlayerError(PlaybackException(
                                "injected decoder error",
                                RuntimeException("Decoder failed: OMX.realtek.video.dec.hevc ERROR(0x80001001)"),
                                PlaybackException.ERROR_CODE_DECODING_FAILED
                            ))
                        }
                        "com.bobvane.hongguotv.DEBUG_NETWORK_ERROR" -> {
                            Log.d("ohg", "DEBUG inject network error")
                            handlePlayerError(PlaybackException(
                                "injected network error",
                                java.io.IOException("injected network failure"),
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                            ))
                        }
                        "com.bobvane.hongguotv.DEBUG_CORRUPT_ERROR" -> {
                            Log.d("ohg", "DEBUG inject corrupt source error manualPaused=$manualPaused pos=${player.currentPosition}")
                            handlePlayerError(PlaybackException(
                                "Source error",
                                RuntimeException("Invalid NAL length"),
                                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                            ))
                        }
                    }
                }
            }
            val filter = android.content.IntentFilter().apply {
                addAction("com.bobvane.hongguotv.DEBUG_DECODER_ERROR")
                addAction("com.bobvane.hongguotv.DEBUG_NETWORK_ERROR")
                addAction("com.bobvane.hongguotv.DEBUG_CORRUPT_ERROR")
            }
            val ok = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(br, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
                else ctx.registerReceiver(br, filter)
            }.isSuccess
            onDispose { if (ok) runCatching { ctx.unregisterReceiver(br) } }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(rootFocus).focusable()
            .onFocusChanged { rootFocused = it.isFocused }
            .onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                // 返回键自己接管：本季弹窗 → 取消；全屏 → 退出全屏；控制栏隐藏 → 显示控制栏；弹窗 → 关弹窗；错误框 → 退出；否则离开播放页
                when {
                    showNextSeason -> cancelNextSeason()
                    immersive -> { immersive = false; osdVisible = true; pokeKey++ }
                    !osdVisible -> { osdVisible = true; pokeKey++ }
                    popup != Popup.NONE -> popup = Popup.NONE
                    err != null -> st.back()
                    else -> st.back()
                }
                return@onPreviewKeyEvent true
            }
            if (showNextSeason) {
                // 本季结束弹窗：左右切换「下一季 / 取消」，OK 确认；上下吞掉，不把焦点漏到下面控制栏
                when (ev.key) {
                    Key.DirectionLeft, Key.DirectionRight -> { dialogFocusNext = !dialogFocusNext; true }
                    Key.DirectionUp, Key.DirectionDown -> true
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (dialogFocusNext) jumpNextSeason() else cancelNextSeason()
                        true
                    }
                    else -> false
                }
            } else when {
                // 全屏：任意键退出全屏并显示控制栏
                immersive -> { immersive = false; osdVisible = true; pokeKey++; true }
                // 控制栏隐藏：任意键先叫出控制栏；错误卡片时按 OK 直接重试（符合「按 OK 重试」提示）
                !osdVisible -> {
                    osdVisible = true; pokeKey++
                    if (err != null && (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)) resumePlayback()
                    true
                }
                else -> { pokeKey++; false }
            }
        }
    ) {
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
                (LayoutInflater.from(ctx2).inflate(com.bobvane.hongguotv.R.layout.player_view_texture, null) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                }
            },
            update = { it.player = player },
            // 竖屏剧在横屏里左右留模糊底；横屏剧自动铺满宽度（RESIZE_MODE_FIT）
            modifier = Modifier.fillMaxSize()
        )

        // 加载 / 自动重试 / 错误提示（不抢焦点、不挡底部按钮；按 OK 立即重试，网络恢复自动继续播放）
        if (!immersive && (err != null || (!ready && !started) || status.startsWith("缓冲"))) {
            Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xC71C1C26))
                        .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(22.dp))
                        .padding(horizontal = 30.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (err != null) {
                        Text("播放失败", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text(err ?: "", fontSize = 13.sp, color = Color(0xE6FFFFFF), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text("按 OK 重试 · 按返回退出", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0x99FFFFFF))
                    } else {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(status.ifBlank { "准备中…" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                        if (!ready) {
                            Spacer(Modifier.height(6.dp))
                            Text("连接失败会自动重试，无需退出清理后台", fontSize = 12.sp, color = Color(0x99FFFFFF))
                        }
                    }
                }
            }
        }

        if (osdVisible && !immersive) {
            // Apple TV 参考：控制层显示时整幅画面压暗到约 46% 亮度（54% 黑遮罩，不遮满屏），
            // 5 秒后控制层自动隐藏，遮罩同步撤掉恢复全亮。
            Box(Modifier.fillMaxSize().background(Color(0x8A000000)))
            // 顶部：返回圆钮 + 剧名玻璃胶囊；右上：选集 / 清晰度 玻璃胶囊
            Row(
                Modifier.fillMaxWidth().padding(start = 42.dp, end = 42.dp, top = 30.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PvBtn("‹", focusKey = "player:back", width = 46.dp, height = 46.dp, fontSize = 20.sp, shape = CircleShape, padH = 0.dp) { st.back() }
                Spacer(Modifier.width(12.dp))
                Row(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
                        .background(Color(0x8C1C1C26)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(23.dp))
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(r.title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        (if (seasons.size > 1) "第 ${seasons.getOrNull(seasonIdx)?.index ?: (seasonIdx + 1)} 季 · " else "") +
                            "第 $epNumber 集" +
                            (if (episodes.isNotEmpty()) " / 共 ${episodes.size} 集" else ""),
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xB3FFFFFF), maxLines = 1
                    )
                }
            }

            // 底部：方案 A 双行居中分组（进度条上行；下行播放组 | 功能组：选集 / 分辨率 / 倍速 / 全屏符号）
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = 140.dp, end = 140.dp, bottom = 18.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Color(0x9E1C1C26)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    // Apple TV 式可聚焦进度条：聚焦后左右键按 10 秒步长拖动/跳转，拖点上方显示目标时间
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val shownPos = scrubPreviewMs ?: posMs
                        Text(fmt(shownPos), fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        // Apple TV 标准：聚焦不加 3dp 外框，只通过轨道加粗 + 拖点放大 + 时间预览提示焦点；左右键 ±10 秒
                        LaunchedEffect(scrubFocused) { if (!scrubFocused) scrubPreviewMs = null }
                        Box(
                            Modifier.weight(1f).height(48.dp)
                                .focusRequester(scrubFocus).focusable(interactionSource = scrubInteraction)
                                .onFocusChanged { if (it.isFocused) FocusBus.active = "player:scrub" }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val left = ev.key == Key.DirectionLeft ||
                                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT
                                    val right = ev.key == Key.DirectionRight ||
                                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                                    if (!left && !right) return@onPreviewKeyEvent false
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    if (now - lastScrubAt >= 140L) {
                                        lastScrubAt = now
                                        scrubSeek(if (left) -10_000L else 10_000L)
                                    }
                                    true
                                }
                                .padding(horizontal = 2.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val frac = if (durMs > 0) (shownPos.toFloat() / durMs).coerceIn(0f, 1f) else 0f
                            val bufFrac = if (durMs > 0) (bufferedMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
                            val trackH = if (scrubFocused) 7.dp else 5.dp
                            val thumb = if (scrubFocused) 20.dp else 14.dp
                            Box(
                                Modifier.fillMaxWidth().height(trackH)
                                    .clip(RoundedCornerShape(3.dp)).background(Color(0x38FFFFFF))
                            )
                            // 淡淡的缓冲进度（位于底轨与播放进度之间，播放进度覆盖其上）
                            Box(
                                Modifier.fillMaxWidth(bufFrac).height(trackH)
                                    .clip(RoundedCornerShape(3.dp)).background(Color(0x5CFFFFFF))
                            )
                            Box(
                                Modifier.fillMaxWidth(frac).height(trackH)
                                    .clip(RoundedCornerShape(3.dp)).background(Color.White)
                            )
                            if (frac > 0f) {
                                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac), contentAlignment = Alignment.CenterEnd) {
                                    Box(Modifier.size(thumb).clip(CircleShape).background(Color.White))
                                }
                                if (scrubFocused) {
                                    // Apple TV 风格时间预览气泡：深色圆角胶囊 + 12sp 中等字重，文字水平/垂直居中且紧贴包裹
                                    Box(
                                        Modifier.align(Alignment.TopStart).fillMaxWidth(frac).height(20.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Box(
                                            Modifier.clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xEB1C1C26))
                                                .border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                fmt(shownPos), fontSize = 12.sp, lineHeight = 12.sp,
                                                color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(fmt(durMs), fontSize = 12.sp, color = Color(0xCCFFFFFF), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        // 播放控制组
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PvBtn("‹‹ 上一集", focusKey = "player:prev", height = 40.dp, fontSize = 13.sp) { nextEpisode(-1) }
                            PvBtn("« 10 秒", focusKey = "player:rw", height = 40.dp, fontSize = 13.sp) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
                            PvBtn(
                                if (wantPlaying) "Ⅱ" else "▶", primary = true, focusKey = "player:play", width = 54.dp, height = 54.dp,
                                fontSize = 18.sp, shape = CircleShape, padH = 0.dp,
                                focusRequester = playFocus
                            ) {
                                err = null
                                if (player.playWhenReady) pausePlayback() else resumePlayback()
                            }
                            PvBtn("10 秒 »", focusKey = "player:ff", height = 40.dp, fontSize = 13.sp) { player.seekTo((player.currentPosition + 10_000).coerceAtMost(player.duration.coerceAtLeast(0))) }
                            PvBtn("下一集 ››", focusKey = "player:next", height = 40.dp, fontSize = 13.sp) { nextEpisode(1) }
                        }
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.width(1.dp).height(28.dp).background(Color(0x2EFFFFFF)))
                        Spacer(Modifier.width(16.dp))
                        // 功能组
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (episodes.isNotEmpty()) {
                                PvBtn("选集", selected = popup == Popup.EP, focusKey = "player:ep", height = 40.dp, fontSize = 13.sp, padH = 14.dp) {
                                    popup = if (popup == Popup.EP) Popup.NONE else Popup.EP
                                }
                            }
                            PvBtn(
                                (streams.getOrNull(qualityIdx)?.definition ?: qualityDef.ifBlank { "1080p" }).uppercase(),
                                selected = popup == Popup.QUALITY, focusKey = "player:quality", height = 40.dp, fontSize = 13.sp, padH = 14.dp
                            ) {
                                popup = if (popup == Popup.QUALITY) Popup.NONE else Popup.QUALITY
                            }
                            PvBtn(speedLabel(SPEEDS[speedIdx]), selected = popup == Popup.SPEED, focusKey = "player:speed", height = 40.dp, fontSize = 13.sp, padH = 14.dp) {
                                popup = if (popup == Popup.SPEED) Popup.NONE else Popup.SPEED
                            }
                            // 追更：图标按钮；只有聚焦（选中）时才展开显示中文提示「追更/已追更」
                            PvBtn(
                                "", selected = followed, focusKey = "player:follow",
                                width = if (followFocused) 96.dp else 42.dp,
                                height = 40.dp, fontSize = 13.sp, padH = 0.dp,
                                modifier = Modifier.onFocusChanged { followFocused = it.isFocused },
                                focusContent = { fg, focused ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        FollowGlyph(fg, followed)
                                        if (focused) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (followed) "已追更" else "追更", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
                                        }
                                    }
                                }
                            ) {
                                val latest = seasons.maxByOrNull { it.index }
                                val now = Prefs.toggleFollow(Follow(
                                    rootId = albumId, checkSeriesId = seasonSeriesId,
                                    title = r.title, cover = r.cover,
                                    seasonIndex = seasons.getOrNull(seasonIdx)?.index ?: 1,
                                    seasonSeriesId = seasonSeriesId, epNumber = epNumber, epId = epId,
                                    posMs = Prefs.resumeFor(albumId, seasonSeriesId, r.title)?.takeIf { it.epId == epId }?.posMs ?: 0L,
                                    knownSeasonCount = maxOf(seasons.size, 1),
                                    knownSeasonIndex = latest?.index ?: (seasons.getOrNull(seasonIdx)?.index ?: 1),
                                    knownEpisodeCount = latest?.episodeCount?.takeIf { it > 0 } ?: episodes.size,
                                ))
                                followed = now
                                st.showToast(if (now) "已追更（本机）" else "已取消追更")
                            }
                            PvBtn("", width = 42.dp, height = 40.dp, padH = 0.dp, content = { fg -> FullscreenGlyph(fg) }) {
                                popup = Popup.NONE
                                osdVisible = false
                                immersive = true
                            }
                        }
                    }
                }
            }
        }

        // ===== 弹窗（选集 / 清晰度 / 倍速）：贴着底部控制栏上方，50% 透明底 =====
        if (!immersive) when (popup) {
            Popup.EP -> {
                PanelBox(
                    title = "选集",
                    subtitle = "共 ${episodes.size} 集" + if (seasons.size > 1) " · 共 ${seasons.size} 季" else "",
                    width = 650.dp
                ) {
                    if (seasons.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(bottom = 10.dp).horizontalScroll(rememberScrollState())
                        ) {
                            seasons.forEachIndexed { idx, sn ->
                                PvBtn(
                                    seasonLabel(sn),
                                    selected = idx == seasonIdx, height = 30.dp, fontSize = 11.sp, shape = RoundedCornerShape(50)
                                ) {
                                    if (idx != seasonIdx) {
                                        seasonIdx = idx
                                        seasonSeriesId = sn.seriesId
                                        epsLoading = true
                                        scope.launch {
                                            episodes = runCatching { Repo.listEpisodes(sn.seriesId) }.getOrDefault(emptyList())
                                            epsLoading = false
                                        }
                                    }
                                }
                            }
                        }
                    }
                    when {
                        epsLoading -> Text("正在加载…", fontSize = 13.sp, color = Color(0xFFCCCCCC), modifier = Modifier.padding(vertical = 14.dp))
                        episodes.isEmpty() -> Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("敬请期待！", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White)
                            Spacer(Modifier.height(3.dp))
                            Text("这一季还没有更新剧集", fontSize = 11.sp, color = Color(0xFFAAAAAA))
                        }
                        else -> Column(Modifier.verticalScroll(epScroll)) {
                            episodes.chunked(12).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                                    row.forEach { e ->
                                        PvBtn(
                                            "${e.number}", selected = e.id == epId,
                                            width = 46.dp, height = 32.dp, fontSize = 12.sp, shape = RoundedCornerShape(8.dp), padH = 0.dp,
                                            modifier = if (e.id == epId) Modifier.focusRequester(popupCurrentFocus).onFocusChanged { popupCurrentFocused = it.isFocused } else Modifier
                                        ) {
                                            popup = Popup.NONE
                                            newEpisodeReset()
                                            scope.launch { load(e) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Popup.QUALITY -> {
                PanelBox(title = "清晰度", subtitle = "当前 ${(streams.getOrNull(qualityIdx)?.definition ?: qualityDef.ifBlank { "-" }).uppercase()}", width = 330.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        streams.forEachIndexed { i, s ->
                            val mb = if (s.size > 0) " · ${"%.1f".format(s.size / 1048576.0)} MB" else ""
                            PvBtn(
                                "${s.definition}  ${s.width}×${s.height}$mb" + (if (s.codec.isNotBlank()) " · ${s.codec}" else ""),
                                selected = i == qualityIdx, height = 32.dp, fontSize = 12.sp, shape = RoundedCornerShape(8.dp), padH = 12.dp,
                                modifier = if (i == qualityIdx) Modifier.focusRequester(popupCurrentFocus).onFocusChanged { popupCurrentFocused = it.isFocused } else Modifier
                            ) {
                                popup = Popup.NONE
                                if (i != qualityIdx) {
                                    val target = episodes.firstOrNull { it.id == epId } ?: Episode(id = epId, number = epNumber)
                                    scope.launch { load(target, i) }
                                    st.showToast("清晰度：${streams[i].definition}")
                                }
                            }
                        }
                        if (streams.isEmpty()) Text("暂无清晰度信息", fontSize = 12.sp, color = Color(0xFFAAAAAA))
                    }
                }
            }
            Popup.SPEED -> {
                PanelBox(title = "播放速度", subtitle = "当前 ${speedLabel(SPEEDS[speedIdx])}", width = 210.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SPEEDS.forEachIndexed { i, sp ->
                            PvBtn(
                                speedLabel(sp),
                                selected = i == speedIdx, height = 32.dp, fontSize = 12.sp, shape = RoundedCornerShape(8.dp), padH = 12.dp,
                                modifier = if (i == speedIdx) Modifier.focusRequester(popupCurrentFocus).onFocusChanged { popupCurrentFocused = it.isFocused } else Modifier
                            ) {
                                speedIdx = i
                                player.setPlaybackSpeed(sp)
                                popup = Popup.NONE
                                st.showToast("倍速：${speedLabel(sp)}")
                            }
                        }
                    }
                }
            }
            Popup.NONE -> {}
        }

        // ===== 本季最后一集结束弹窗：下一季（5 秒倒计时自动跳转） / 取消 =====
        if (showNextSeason) {
            Box(
                Modifier.fillMaxSize().background(Color(0x99000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.width(560.dp).clip(RoundedCornerShape(24.dp))
                        .background(Color(0xF21C1C26)).border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("本季已播完", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("是否跳转下一季？", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xE6FFFFFF))
                    Spacer(Modifier.height(6.dp))
                    Text("${nextSeasonCountdown} 秒后自动播放下一季", fontSize = 13.sp, color = Color(0xB3FFFFFF))
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PvBtn(
                            "下一季（${nextSeasonCountdown}s）", primary = true, width = 180.dp, height = 44.dp,
                            fontSize = 14.sp, forceFocused = dialogFocusNext
                        ) { jumpNextSeason() }
                        PvBtn(
                            "取消", width = 112.dp, height = 44.dp, fontSize = 14.sp,
                            forceFocused = !dialogFocusNext
                        ) { cancelNextSeason() }
                    }
                }
            }
        }
    }
}

private fun trimSpeed(v: Float): String = if (v == v.toInt().toFloat()) "${v.toInt()}.0" else v.toString()
private fun speedLabel(v: Float): String = (if (v == v.toInt().toFloat()) "${v.toInt()}" else v.toString()) + "X"

@Composable
private fun FullscreenGlyph(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width; val h = size.height
        val t = 2.dp.toPx()
        val p = t / 2f
        val l = w * 0.34f
        // 左上、右上、左下、右下四个角
        drawLine(color, Offset(p, p + l), Offset(p, p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(p, p), Offset(p + l, p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(w - p - l, p), Offset(w - p, p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(w - p, p), Offset(w - p, p + l), t, cap = StrokeCap.Round)
        drawLine(color, Offset(p, h - p - l), Offset(p, h - p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(p, h - p), Offset(p + l, h - p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(w - p - l, h - p), Offset(w - p, h - p), t, cap = StrokeCap.Round)
        drawLine(color, Offset(w - p, h - p), Offset(w - p, h - p - l), t, cap = StrokeCap.Round)
    }
}

@Composable
private fun FollowGlyph(color: Color, followed: Boolean) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width; val h = size.height
        val bell = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            cubicTo(w * 0.28f, h * 0.10f, w * 0.22f, h * 0.32f, w * 0.22f, h * 0.52f)
            lineTo(w * 0.22f, h * 0.68f)
            lineTo(w * 0.10f, h * 0.80f)
            lineTo(w * 0.90f, h * 0.80f)
            lineTo(w * 0.78f, h * 0.68f)
            lineTo(w * 0.78f, h * 0.52f)
            cubicTo(w * 0.78f, h * 0.32f, w * 0.72f, h * 0.10f, w * 0.50f, h * 0.10f)
            close()
        }
        if (followed) {
            drawPath(bell, color)
        } else {
            drawPath(bell, color, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
        }
        drawCircle(color, radius = w * 0.075f, center = Offset(w * 0.5f, h * 0.90f))
    }
}

/** 播放页液态玻璃材质（深色）。 */
@Composable
private fun Modifier.atvGlassLocal(shape: Shape, elevation: Dp = 14.dp): Modifier =
    this.shadow(elevation, shape, clip = false)
        .clip(shape)
        .background(Color(0xA61C1C26))
        .border(1.dp, Color(0x24FFFFFF), shape)

/** 半透明面板容器：浮动在控制栏上方的玻璃面板 */
@Composable
private fun BoxScope.PanelBox(title: String, subtitle: String, width: Dp? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.align(Alignment.BottomEnd).padding(end = 42.dp, bottom = 140.dp)
            .then(if (width != null) Modifier.width(width) else Modifier)
            .atvGlassLocal(RoundedCornerShape(24.dp), 18.dp).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(subtitle, fontSize = 11.sp, color = Color(0xFFCCCCCC))
            Spacer(Modifier.weight(1f))
            Text("返回键关闭", fontSize = 10.sp, color = Color(0xFFAAAAAA))
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 播放页按钮：只有聚焦项是纯白底黑字（+放大/投影），未聚焦的主按钮/已选项是半透明玻璃（避免白底白焦点分不清）。 */
@Composable
private fun PvBtn(
    text: String,
    primary: Boolean = false,
    selected: Boolean = false,
    width: Dp? = null,
    height: Dp = 42.dp,
    fontSize: TextUnit = 14.sp,
    shape: Shape = RoundedCornerShape(50),
    fullWidth: Boolean = false,
    padH: Dp = 14.dp,
    forceFocused: Boolean? = null,
    focusKey: String? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    content: (@Composable (Color) -> Unit)? = null,
    focusContent: (@Composable (Color, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focusedState by interaction.collectIsFocusedAsState()
    val focused = forceFocused ?: focusedState
    val pvRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val effectiveRequester = focusRequester ?: pvRequester
    if (focusKey != null) {
        LaunchedEffect(focusKey, FocusBus.pending) {
            if (FocusBus.pending != focusKey) return@LaunchedEffect
            repeat(30) {
                kotlinx.coroutines.delay(100)
                runCatching { effectiveRequester.requestFocus() }
                if (focusedState) { FocusBus.consume(focusKey); return@LaunchedEffect }
            }
        }
    }
    val bg = when {
        focused -> Color.White
        primary || selected -> Color(0x3DFFFFFF)
        else -> Color(0x26FFFFFF)
    }
    val fg = if (focused) Color(0xFF111318) else Color.White
    val border = when {
        focused -> Modifier
        primary || selected -> Modifier.border(1.dp, Color(0x66FFFFFF), shape)
        else -> Modifier.border(1.dp, Color(0x38FFFFFF), shape)
    }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester)
                  else if (focusKey != null) Modifier.focusRequester(pvRequester) else Modifier)
            .onFocusChanged { if (it.isFocused && focusKey != null) FocusBus.active = focusKey }
            .then(if (fullWidth) Modifier.fillMaxWidth() else if (width != null) Modifier.width(width) else Modifier)
            .height(height)
            .graphicsLayer {
                val s = if (focused) 1.10f else 1f
                scaleX = s; scaleY = s
                shadowElevation = if (focused) 22.dp.toPx() else 0f
                this.shape = shape
                clip = false
            }
            .clip(shape)
            .background(bg)
            .then(border)
            .clickable(interactionSource = interaction, indication = null, onClick = {
                if (focusKey != null) FocusBus.active = focusKey
                onClick()
            })
            .padding(horizontal = padH),
        contentAlignment = Alignment.Center
    ) {
        if (focusContent != null) focusContent(fg, focused)
        else if (content != null) content(fg)
        else Text(text, fontSize = fontSize, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

/** 判断是否源文件/容器解析损坏（如 Mp4Extractor Invalid NAL length）。 */
private fun isCorruptSourceError(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) return true
    var t: Throwable? = error.cause
    var depth = 0
    while (t != null && depth < 8) {
        val n = t.javaClass.name
        val m = t.message ?: ""
        if (n.contains("ParserException") && (m.contains("Malformed", ignoreCase = true) || m.contains("Invalid NAL", ignoreCase = true))) return true
        t = t.cause
        depth++
    }
    return false
}

/** 判断 ExoPlayer 的 PlaybackException 是否属于解码器/MediaCodec 异常（不是网络/IO）。 */
private fun isDecoderPlaybackError(error: PlaybackException): Boolean {
    val code = error.errorCode
    if (code in 4001..4006 || code == 7000 || code == 7001) return true
    var t: Throwable? = error.cause
    var depth = 0
    while (t != null && depth < 8) {
        val n = t.javaClass.name
        val m = t.message ?: ""
        if (n.contains("MediaCodec") || n.contains("CodecException") ||
            m.contains("OMX", ignoreCase = true) ||
            m.contains("Decoder failed", ignoreCase = true) ||
            m.contains("MediaCodec", ignoreCase = true)) return true
        t = t.cause
        depth++
    }
    return false
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private suspend fun downloadTo(url: String, dst: File, onProgress: (Int) -> Unit) =
    withContext(Dispatchers.IO) {
        val tmp = File(dst.parentFile, dst.name + ".part")
        for (pass in 0..1) {
            var existing = if (tmp.exists()) tmp.length() else 0L
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                useCaches = false
                // 媒体下载不复用 Java 全局 keep-alive 连接池：断网后池里的死连接会让重试一直失败，
                // 每次重试都走全新 TCP 连接（进程内重连才会真正生效）。
                setRequestProperty("Connection", "close")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9) hongguo-tv")
                if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
            }
            try {
                conn.connect()
                val code = conn.responseCode
                when {
                    code == 206 && existing > 0 -> { /* 续传：追加到 .part */ }
                    code == 200 -> { if (existing > 0) { tmp.delete(); existing = 0L } }
                    code == 416 -> { tmp.delete(); continue }   // Range 不合法：删掉 .part 重来一次
                    else -> error("HTTP $code")
                }
                val total = if (code == 206) existing + conn.contentLengthLong else conn.contentLengthLong
                conn.inputStream.use { input ->
                    java.io.FileOutputStream(tmp, existing > 0).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = existing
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
                return@withContext
            } finally {
                conn.disconnect()
            }
        }
        error("下载失败")
    }

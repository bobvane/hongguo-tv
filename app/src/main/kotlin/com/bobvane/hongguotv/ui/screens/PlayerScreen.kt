package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CircleBtn
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.TvButton
import kotlinx.coroutines.launch

/**
 * 播放页（S1 阶段）：占位 + 「解析播放信息」自检按钮（验证协议/解密链路）。
 * S2 阶段替换成 ExoPlayer 竖屏 + 两侧剧照模糊底 + 选集 OSD。
 */
@Composable
fun PlayerScreen(st: AppState, r: Route.Play) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    var epId by remember(r.seriesId, r.epId, r.epNumber) { mutableStateOf(r.epId) }
    var epNumber by remember(r.seriesId, r.epId, r.epNumber) { mutableIntStateOf(r.epNumber) }
    var info by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(r.seriesId, r.epId) {
        if (epId.isBlank()) {
            runCatching { Repo.listEpisodes(r.seriesId) }.onSuccess { eps ->
                val e = eps.firstOrNull { it.number == r.epNumber } ?: eps.firstOrNull()
                if (e != null) {
                    epId = e.id
                    epNumber = e.number
                    Prefs.addHistory(Hist(r.seriesId, r.title, r.cover, e.number, e.id, System.currentTimeMillis()))
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 43.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleBtn("‹") { st.back() }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(r.title, fontSize = 18.sp, fontWeight = FontWeight.Black, color = c.text)
                Text("第 $epNumber 集 · 竖屏 9:16", fontSize = 13.sp, color = c.text2)
            }
        }

        Box(
            Modifier.fillMaxSize().padding(start = 43.dp, end = 43.dp, bottom = 26.dp)
                .background(c.bg2, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("播放器（S2 接入）", fontSize = 24.sp, fontWeight = FontWeight.Black, color = c.text)
                Spacer(Modifier.height(6.dp))
                Text("竖屏全屏 · 两侧剧照模糊底 · 1080p HEVC · CENC 解密与自动连播在下一阶段实现",
                    fontSize = 14.sp, color = c.text2)
                Spacer(Modifier.height(14.dp))
                TvButton(
                    if (busy) "正在解析…" else "① 自检：解析本集播放信息",
                    onClick = {
                        if (epId.isBlank()) { st.showToast("还没有拿到分集 id"); return@TvButton }
                        scope.launch {
                            busy = true
                            info = null
                            runCatching { Repo.resolvePlayback(epId) }
                                .onSuccess { res ->
                                    val pb = res.playback
                                    info = buildString {
                                        append("episodeId=").append(pb.episodeId).append('\n')
                                        append("protected=").append(pb.protected)
                                        append("  streams=").append(pb.streams.size)
                                        append("  expiresAt=").append(pb.expiresAt).append('\n')
                                        pb.streams.forEach { s ->
                                            append("· ").append(s.definition).append(' ').append(s.codec)
                                            append(' ').append(s.width).append('x').append(s.height)
                                            append("  hls=").append(s.hls).append(" dash=").append(s.dash)
                                            append(" enc=").append(s.encryption).append('\n')
                                        }
                                        val k = res.contentKey
                                        append("contentKey=").append(k?.key ?: "null")
                                        if (k == null) append("  err=").append(res.contentKeyError?.message)
                                    }
                                }
                                .onFailure { info = "解析失败：" + (it.message ?: it.toString()) }
                            busy = false
                        }
                    },
                    primary = true, height = 46.dp, fontSize = 16.sp
                )
                info?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, fontSize = 13.sp, color = c.text2, fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 30.dp))
                }
            }
        }
    }
}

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.MediaCard
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.TvChip

@Composable
fun MineScreen(st: AppState) {
    val c = LocalTvColors.current
    var tab by remember { mutableStateOf(0) } // 0 收藏 / 1 历史
    var favs by remember { mutableStateOf<List<Fav>>(emptyList()) }
    var hist by remember { mutableStateOf<List<Hist>>(emptyList()) }

    LaunchedEffect(st.route) {
        favs = Prefs.favorites()
        hist = Prefs.history()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)

        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("我的", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(16.dp))
            TvChip("收藏 · ${favs.size}", selected = tab == 0, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { tab = 0 }
            Spacer(Modifier.width(8.dp))
            TvChip("历史 · ${hist.size}", selected = tab == 1, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) { tab = 1 }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvChip("未登录 · 扫码登录", height = 42.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                    st.showToast("抖音扫码登录：下一版接入")
                }
                Spacer(Modifier.width(8.dp))
                ResBadge()
            }
        }

        if (tab == 0) {
            if (favs.isEmpty()) {
                Box(Modifier.padding(horizontal = 43.dp).padding(top = 40.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有收藏", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                        Spacer(Modifier.height(6.dp))
                        Text("在剧集详情页点「收藏」，会出现在这里。", fontSize = 13.sp, color = c.text3)
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 43.dp).padding(top = 14.dp)) {
                    favs.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                            row.forEach { f ->
                                MediaCard(
                                    coverUrl = f.cover, title = f.title,
                                    onClick = { st.go(Route.Detail(f.seriesId, f.title)) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (hist.isEmpty()) {
                Box(Modifier.padding(horizontal = 43.dp).padding(top = 40.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有观看记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text2)
                        Spacer(Modifier.height(6.dp))
                        Text("看过的剧会出现在这里，点一下接着看。", fontSize = 13.sp, color = c.text3)
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 43.dp).padding(top = 14.dp)) {
                    hist.take(28).chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                            row.forEach { h ->
                                MediaCard(
                                    coverUrl = h.cover, title = h.title,
                                    corner = "第 ${h.epNumber} 集",
                                    onClick = { st.go(Route.Play(h.seriesId, h.title, h.cover, h.epId, h.epNumber)) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    TvButton("清空历史", onClick = {
                        Prefs.clearHistory(); hist = emptyList(); st.showToast("已清空本机历史")
                    }, height = 38.dp, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

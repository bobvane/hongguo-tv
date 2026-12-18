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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Fav
import com.bobvane.hongguotv.data.Hist
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.PosterGrid
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.SectionHead
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvClickable

@Composable
fun MineScreen(st: AppState) {
    val c = LocalTvColors.current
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
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.height(44.dp).tvClickable(RoundedCornerShape(50)) { st.showToast("扫码登录（首版预留）") }
                        .background(c.chip).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("未登录 · 扫码登录", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
                Spacer(Modifier.width(8.dp))
                ResBadge()
            }
        }

        SectionHead("本机收藏", if (favs.isEmpty()) null else "${favs.size} 部")
        if (favs.isEmpty()) {
            Box(Modifier.padding(horizontal = 43.dp).padding(vertical = 6.dp)) {
                Text("还没有收藏。在详情页点「收藏」会出现在这里。", fontSize = 14.sp, color = c.text3)
            }
        } else {
            PosterGrid(favs.map { it.cover to it.title }, onClick = { i ->
                favs.getOrNull(i)?.let { st.go(Route.Detail(it.seriesId, it.title)) }
            })
        }

        SectionHead("观看历史", if (hist.isEmpty()) null else "${hist.size} 条")
        if (hist.isEmpty()) {
            Box(Modifier.padding(horizontal = 43.dp).padding(vertical = 6.dp)) {
                Text("还没有观看记录。", fontSize = 14.sp, color = c.text3)
            }
        } else {
            Column(Modifier.padding(horizontal = 43.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                hist.take(12).forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().tvClickable(RoundedCornerShape(14.dp)) {
                            st.go(Route.Play(h.seriesId, h.title, h.cover, h.epId, h.epNumber))
                        }.background(c.surface2).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(44.dp).height(58.dp).clip(RoundedCornerShape(6.dp)).background(c.bg2)) {
                            AsyncImage(model = h.cover, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1)
                            Text("第 ${h.epNumber} 集", fontSize = 13.sp, color = c.text2)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TvButton("清空历史", onClick = {
                    Prefs.clearHistory(); hist = emptyList(); st.showToast("已清空本机历史")
                }, height = 38.dp, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

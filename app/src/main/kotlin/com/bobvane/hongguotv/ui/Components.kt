package com.bobvane.hongguotv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.openhongguo.SeriesSummary

/** 焦点：放大 + 描边环（与设计稿一致）。 */
@Composable
fun Modifier.tvClickable(shape: Shape = RoundedCornerShape(12.dp), onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val c = LocalTvColors.current
    return this
        .graphicsLayer {
            val s = if (focused) 1.03f else 1f
            scaleX = s; scaleY = s
        }
        .border(if (focused) 3.dp else 0.dp, if (focused) c.ring else Color.Transparent, shape)
        .clip(shape)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fontSize: TextUnit = 16.sp
) {
    val c = LocalTvColors.current
    Box(
        modifier
            .height(height)
            .tvClickable(RoundedCornerShape(50), onClick)
            .background(if (primary) c.inverse else c.chip)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (primary) c.inverseFg else c.text, fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun CircleBtn(label: String, size: Dp = 38.dp, onClick: () -> Unit) {
    val c = LocalTvColors.current
    Box(
        Modifier.size(size).tvClickable(CircleShape, onClick).background(c.chip),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 17.sp, color = c.text, fontWeight = FontWeight.Bold)
    }
}

/** 「预留」小标签（首版不做但界面留位的功能）。 */
@Composable
fun ResBadge(text: String = "预留") {
    val c = LocalTvColors.current
    Box(
        Modifier
            .border(1.dp, c.text3, RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 11.sp, color = c.text2, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TopBar(st: AppState) {
    val c = LocalTvColors.current
    val tabs = listOf("home" to "首页", "find" to "找剧", "rank" to "排行榜", "new" to "新剧", "mine" to "我的")
    Row(
        Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 43.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text("红果TV", fontSize = 21.sp, fontWeight = FontWeight.Black, color = c.text)
        }
        Spacer(Modifier.width(18.dp))
        tabs.forEach { (key, label) ->
            val selected = st.tab == key
            Box(
                Modifier
                    .padding(horizontal = 2.dp)
                    .tvClickable(RoundedCornerShape(50)) { st.tabTo(key) }
                    .background(if (selected) c.chip else Color.Transparent)
                    .height(40.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (selected) c.text else c.text2)
            }
        }
        Spacer(Modifier.weight(1f))
        TvButton("◐ ${if (st.theme == "light") "白" else "灰"}色主题", onClick = { st.toggleTheme() }, height = 38.dp, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        CircleBtn("⚙") { st.tabTo("settings") }
    }
}

@Composable
fun Poster(
    coverUrl: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    corner: String? = null
) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.size(127.dp, 167.dp).tvClickable(shape, onClick).background(LocalTvColors.current.bg2)) {
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // 底部压暗 + 标题
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0x99101114)))
            )
        )
        Text(
            title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(9.dp)
        )
        if (badge != null) {
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xE6FFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp)
            ) { Text(badge, fontSize = 11.sp, color = Color(0xFF15161B), fontWeight = FontWeight.Bold) }
        }
        if (corner != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xB8111318)).padding(horizontal = 8.dp, vertical = 2.dp)
            ) { Text(corner, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun SectionHead(title: String, sub: String? = null, more: String? = null, onMore: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = LocalTvColors.current
    Row(modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
        if (sub != null) {
            Spacer(Modifier.width(10.dp))
            Text(sub, fontSize = 12.sp, color = c.text3)
        }
        if (more != null && onMore != null) {
            Spacer(Modifier.weight(1f))
            TvButton(more, onClick = onMore, height = 34.dp, fontSize = 13.sp)
        }
    }
}

@Composable
fun PosterRow(title: String, sub: String?, items: List<SeriesSummary>, onOpen: (SeriesSummary) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead(title, sub)
        // 多行网格：竖着往下翻（不用遥控器横向平移）
        items.chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.padding(bottom = 13.dp)) {
                row.forEach { it2 ->
                    Poster(it2.coverUrl, it2.title, onClick = { onOpen(it2) }, badge = if (it2.category.isNotEmpty()) it2.category else null)
                }
            }
        }
    }
}

@Composable
fun PosterRowFixed(title: String, sub: String?, covers: List<Pair<String, String>>, badge: List<String?> = emptyList(), onOpen: (Int) -> Unit) {
    if (covers.isEmpty()) return
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead(title, sub)
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            covers.take(8).forEachIndexed { i, (cover, t) ->
                Poster(cover, t, onClick = { onOpen(i) }, badge = badge.getOrNull(i))
            }
        }
    }
}

@Composable
fun HeroCard(item: SeriesSummary, onPlay: () -> Unit, onDetail: () -> Unit, onReserve: () -> Unit) {
    val c = LocalTvColors.current
    Box(
        Modifier.padding(horizontal = 43.dp).fillMaxWidth().height(248.dp)
            .clip(RoundedCornerShape(20.dp)).background(c.bg2)
    ) {
        AsyncImage(
            model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(), alpha = 0.9f
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(c.bg, c.bg.copy(alpha = 0.78f), Color.Transparent))
            )
        )
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 30.dp).width(540.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.category.isNotEmpty()) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(c.inverse).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(item.category, fontSize = 12.sp, color = c.inverseFg, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                if (item.episodeCount > 0) {
                    Text("全 ${item.episodeCount} 集", fontSize = 13.sp, color = c.text2, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(item.title, fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text, maxLines = 2,
                overflow = TextOverflow.Ellipsis, lineHeight = 36.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                item.description.ifBlank { "红果短剧 · 免费短剧" }, fontSize = 13.sp, color = c.text2,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvButton("▶ 播放第 1 集", onClick = onPlay, primary = true, height = 46.dp, fontSize = 16.sp)
                Spacer(Modifier.width(10.dp))
                TvButton("详情", onClick = onDetail, height = 46.dp, fontSize = 16.sp)
                Spacer(Modifier.width(10.dp))
                TvButton("＋ 预约", onClick = onReserve, height = 46.dp, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun StateBox(text: String, error: Boolean = false, onRetry: (() -> Unit)? = null) {
    val c = LocalTvColors.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 43.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (error) "加载失败：$text" else text, fontSize = 16.sp, color = if (error) c.accent else c.text2)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            TvButton("重试", onClick = onRetry)
        }
    }
}

/** 每行固定列数的海报网格（放在可滚动 Column 里用）。 */
@Composable
fun PosterGrid(items: List<Pair<String, String>>, onClick: (Int) -> Unit, cols: Int = 7) {
    Column(Modifier.padding(horizontal = 43.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        items.chunked(cols).forEachIndexed { rowIdx, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                row.forEachIndexed { colIdx, (cover, title) ->
                    Poster(cover, title, onClick = { onClick(rowIdx * cols + colIdx) })
                }
            }
        }
    }
}

/** 首页「继续观看」条：点一下回到上次看的那一集。 */
@Composable
fun ContinueCard(h: com.bobvane.hongguotv.data.Hist, onClick: () -> Unit) {
    val c = LocalTvColors.current
    Row(
        Modifier.padding(horizontal = 43.dp).padding(top = 14.dp).fillMaxWidth().height(66.dp)
            .background(c.surface2, RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("继续观看", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text3)
        Spacer(Modifier.width(14.dp))
        Text(h.title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = c.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text("第 ${h.epNumber} 集", fontSize = 14.sp, color = c.text2, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(14.dp))
        TvButton("▶ 继续播放", onClick = onClick, primary = true, height = 40.dp, fontSize = 14.sp)
    }
}

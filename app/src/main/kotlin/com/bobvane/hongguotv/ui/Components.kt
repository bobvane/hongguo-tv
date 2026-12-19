package com.bobvane.hongguotv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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

/** 方案 B：焦点 = 琥珀黄底 + 墨黑字 + 深色描边 + 放大 6% + 投影（浅色页与播放器一致）。 */
val FocusYellow = Color(0xFFFFD60A)
val FocusInk = Color(0xFF111318)

class TvFocus internal constructor(val modifier: Modifier, val focused: Boolean)

/** 焦点态 + 点击（放大、投影、聚焦描边）；返回 modifier 与当前是否聚焦，供调用方切换底色/字色。 */
@Composable
fun tvFocus(shape: Shape = RoundedCornerShape(12.dp), onClick: () -> Unit): TvFocus =
    tvFocusOn(shape, null, onClick)

/** 带 focusKey 的焦点控件：页面/标签切换后，FocusBus 按 key 把焦点送回这里（遥控定位原地不动）。 */
@Composable
fun tvFocusOn(shape: Shape, focusKey: String?, onClick: () -> Unit): TvFocus {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (focusKey != null) {
        LaunchedEffect(focusKey, FocusBus.pending) {
            if (FocusBus.pending != focusKey) return@LaunchedEffect
            // 新页面刚组合时节点可能还没 attach，或被旧页面的焦点清理冲掉：连续几帧请求并确认到位
            repeat(12) {
                kotlinx.coroutines.delay(80)
                runCatching { requester.requestFocus() }
                if (focused) {
                    FocusBus.consume(focusKey)
                    return@LaunchedEffect
                }
            }
        }
    }
    val m = Modifier
        .then(if (focusKey != null) Modifier.focusRequester(requester) else Modifier)
        .onFocusChanged { focused = it.isFocused }
        .graphicsLayer {
            val s = if (focused) 1.06f else 1f
            scaleX = s; scaleY = s
            shadowElevation = if (focused) 18.dp.toPx() else 0f
            this.shape = shape
            clip = false
        }
        .then(if (focused) Modifier.border(3.dp, FocusInk, shape) else Modifier)
        .clip(shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    return TvFocus(m, focused)
}

/** 兼容旧写法：只返回 modifier（不换底色）。新代码请用 tvFocus 或 TvChip/TvButton。 */
@Composable
fun Modifier.tvClickable(shape: Shape = RoundedCornerShape(12.dp), onClick: () -> Unit): Modifier =
    tvFocus(shape, onClick).modifier

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fontSize: TextUnit = 16.sp,
    focusKey: String? = null
) {
    val c = LocalTvColors.current
    val f = tvFocusOn(RoundedCornerShape(50), focusKey, onClick)
    Box(
        modifier
            .then(f.modifier)
            .height(height)
            .background(
                when {
                    f.focused -> FocusYellow
                    primary -> c.inverse
                    else -> c.chip
                }
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = when {
                f.focused -> FocusInk
                primary -> c.inverseFg
                else -> c.text
            },
            fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

@Composable
fun CircleBtn(label: String, size: Dp = 38.dp, focusKey: String? = null, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val f = tvFocusOn(CircleShape, focusKey, onClick)
    Box(
        Modifier.size(size).then(f.modifier).background(if (f.focused) FocusYellow else c.chip),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 17.sp, color = if (f.focused) FocusInk else c.text, fontWeight = FontWeight.Bold)
    }
}

/** 通用「胶囊/方块」选项（tab、热搜词、日期、榜单、季、集数…）：聚焦时整块变黄底黑字。 */
@Composable
fun TvChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    width: Dp? = null,
    fontSize: TextUnit = 14.sp,
    shape: Shape = RoundedCornerShape(50),
    horizontalPadding: Dp = 15.dp,
    focusKey: String? = null,
    onClick: () -> Unit
) {
    val c = LocalTvColors.current
    val f = tvFocusOn(shape, focusKey, onClick)
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .then(f.modifier)
            .height(height)
            .background(
                when {
                    f.focused -> FocusYellow
                    selected -> c.inverse
                    else -> c.chip
                }
            )
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = when {
                f.focused -> FocusInk
                selected -> c.inverseFg
                else -> c.chipFg
            },
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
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
            val f = tvFocusOn(RoundedCornerShape(50), "tab:$key") { st.tabTo(key) }
            Box(
                Modifier
                    .padding(horizontal = 2.dp)
                    .then(f.modifier)
                    .background(
                        when {
                            f.focused -> FocusYellow
                            selected -> c.chip
                            else -> Color.Transparent
                        }
                    )
                    .height(40.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = when {
                        f.focused -> FocusInk
                        selected -> c.text
                        else -> c.text2
                    }
                )
            }
        }
        Spacer(Modifier.weight(1f))
        TvButton("◐ ${if (st.theme == "light") "白" else "灰"}色主题", onClick = { st.toggleTheme() }, height = 38.dp, fontSize = 14.sp, focusKey = "top:theme")
        Spacer(Modifier.width(8.dp))
        CircleBtn("⚙", focusKey = "top:settings") { st.tabTo("settings") }
    }
}

@Composable
fun Poster(
    coverUrl: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    corner: String? = null,
    focusKey: String? = null
) {
    val shape = RoundedCornerShape(12.dp)
    val f = tvFocusOn(shape, focusKey, onClick)
    Box(modifier.size(127.dp, 167.dp).then(f.modifier).background(LocalTvColors.current.bg2)) {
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
        // 方案 B：聚焦时整张海报盖一层琥珀黄（仍能看清封面）
        if (f.focused) {
            Box(Modifier.fillMaxSize().background(Color(0x8CFFD60A)))
        }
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

/** 自适应卡片网格：按可用宽度算每行能放几张（保持卡片原始尺寸，排不下就换行，绝不挤压）。 */
@Composable
fun <T> CardGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    spacing: Dp = 13.dp,
    cardWidth: Dp = 168.dp,
    bottomPadding: Dp = 14.dp,
    content: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier) {
        val cols = maxOf(1, ((maxWidth + spacing) / (cardWidth + spacing)).toInt())
        Column {
            items.chunked(cols).forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    modifier = Modifier.padding(bottom = bottomPadding)
                ) {
                    row.forEach { content(it) }
                }
            }
        }
    }
}

/** 参考 PC 端的竖版卡片：封面 + 角标（集数/状态/季）+ 底部小字（热度）+ 标题 + 副标题 + 标签。 */
@Composable
fun MediaCard(
    coverUrl: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 168.dp,
    coverHeight: Dp = 222.dp,
    badge: String? = null,
    corner: String? = null,
    foot: String? = null,
    subtitle: String? = null,
    tags: List<String> = emptyList(),
    focusKey: String? = null
) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(12.dp)
    val f = tvFocusOn(shape, focusKey, onClick)
    Column(modifier.width(width)) {
        Box(Modifier.fillMaxWidth().height(coverHeight).then(f.modifier).clip(RoundedCornerShape(12.dp)).background(c.bg2)) {
            AsyncImage(
                model = coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x22101114), Color.Transparent, Color(0xAA101114)))
                )
            )
            if (f.focused) Box(Modifier.fillMaxSize().background(Color(0x8CFFD60A)))
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(7.dp).clip(RoundedCornerShape(50))
                        .background(Color(0xE6FFFFFF)).padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text(badge, fontSize = 10.sp, color = Color(0xFF15161B), fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            if (corner != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).clip(RoundedCornerShape(50))
                        .background(Color(0xB8111318)).padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text(corner, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            if (foot != null) {
                Text(
                    foot, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            title.ifBlank { "—" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp, minLines = 1
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.sp, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tags.take(2).forEach { t ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(c.chip).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(t, fontSize = 10.sp, color = c.chipFg, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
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

/** 多行网格：竖着往下翻（不用遥控器横向平移）。 */
@Composable
fun PosterRow(title: String, sub: String?, items: List<SeriesSummary>, onOpen: (SeriesSummary) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead(title, sub)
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

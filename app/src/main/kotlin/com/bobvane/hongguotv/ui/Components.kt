package com.bobvane.hongguotv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.bobvane.hongguotv.data.Prefs
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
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

/** Apple TV 式焦点：白色胶囊/白色描边 + 放大 6% + 柔光阴影（浅色/深色一致）。 */
val FocusYellow = Color(0xFFFFFFFF)
val FocusInk = Color(0xFF111318)

/** 玻璃材质：半透明表面 + 细白描边 + 柔和投影（Android 9 无实时模糊，用亮度/透明层次模拟）。 */
@Composable
fun Modifier.atvGlass(shape: Shape = RoundedCornerShape(20.dp), elevation: Dp = 10.dp): Modifier {
    val c = LocalTvColors.current
    return this
        .shadow(elevation, shape, clip = false,
            ambientColor = if (c.dark) Color(0x80000000) else Color(0x241C1C30),
            spotColor = if (c.dark) Color(0x80000000) else Color(0x241C1C30))
        .background(c.glass, shape)
        .border(1.dp, c.glassBorder, shape)
}

class TvFocus internal constructor(val modifier: Modifier, val focused: Boolean)

@Composable
fun tvFocus(shape: Shape = RoundedCornerShape(12.dp), onClick: () -> Unit): TvFocus =
    tvFocusOn(shape, null, onClick)

/** 带 focusKey 的焦点控件：页面/标签切换后，FocusBus 按 key 把焦点送回这里（遥控定位原地不动）。 */
@Composable
fun tvFocusOn(shape: Shape, focusKey: String?, onClick: () -> Unit): TvFocus =
    tvFocusOn(shape, focusKey, null, onClick)

@Composable
fun tvFocusOn(shape: Shape, focusKey: String?, onFocus: ((Boolean) -> Unit)?, onClick: () -> Unit): TvFocus {
    val c = LocalTvColors.current
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (focusKey != null) {
        LaunchedEffect(focusKey, FocusBus.pending) {
            if (FocusBus.pending != focusKey) return@LaunchedEffect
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
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused && focusKey != null) FocusBus.active = focusKey
            onFocus?.invoke(it.isFocused)
        }
        .graphicsLayer {
            val s = if (focused) 1.06f else 1f
            scaleX = s; scaleY = s
            shadowElevation = if (focused) 28.dp.toPx() else 0f
            this.shape = shape
            clip = false
        }
        .then(if (focused) Modifier.border(3.dp, c.focusRing, shape) else Modifier)
        .clip(shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {
            // 点击瞬间同步记录来源 key，避免 onFocusChanged 尚未触发导致跳转丢失返回锚点
            if (focusKey != null) FocusBus.active = focusKey
            onClick()
        })
    return TvFocus(m, focused)
}

@Composable
fun Modifier.tvClickable(shape: Shape = RoundedCornerShape(12.dp), onClick: () -> Unit): Modifier =
    tvFocus(shape, onClick).modifier

/** 自定义整卡焦点（整卡放大、封面描白环，适合海报卡）。 */
@Composable
private fun cardFocusModifier(shape: Shape, focusKey: String?, onClick: () -> Unit): TvFocus {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (focusKey != null) {
        LaunchedEffect(focusKey, FocusBus.pending) {
            if (FocusBus.pending != focusKey) return@LaunchedEffect
            repeat(12) {
                kotlinx.coroutines.delay(80)
                runCatching { requester.requestFocus() }
                if (focused) { FocusBus.consume(focusKey); return@LaunchedEffect }
            }
        }
    }
    val m = Modifier
        .then(if (focusKey != null) Modifier.focusRequester(requester) else Modifier)
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused && focusKey != null) FocusBus.active = focusKey
        }
        .graphicsLayer {
            val s = if (focused) 1.06f else 1f
            scaleX = s; scaleY = s
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {
            if (focusKey != null) FocusBus.active = focusKey
            onClick()
        })
    return TvFocus(m, focused)
}

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    fontSize: TextUnit = 16.sp,
    focusKey: String? = null
) {
    val c = LocalTvColors.current
    val f = tvFocusOn(RoundedCornerShape(50), focusKey, onClick)
    Box(
        modifier
            .then(f.modifier)
            .height(height)
            .background(if (f.focused) Color.White else c.glass, RoundedCornerShape(50))
            .then(if (!f.focused) Modifier.border(1.dp, c.glassBorder, RoundedCornerShape(50)) else Modifier)
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (f.focused) FocusInk else c.text,
            fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

@Composable
fun CircleBtn(label: String, size: Dp = 42.dp, focusKey: String? = null, onClick: () -> Unit) {
    val c = LocalTvColors.current
    val f = tvFocusOn(CircleShape, focusKey, onClick)
    Box(
        Modifier.size(size).then(f.modifier)
            .background(if (f.focused) Color.White else c.glass, CircleShape)
            .then(if (!f.focused) Modifier.border(1.dp, c.glassBorder, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 17.sp, color = if (f.focused) FocusInk else c.text, fontWeight = FontWeight.Bold)
    }
}

/** 通用「胶囊/方块」选项（tab、热搜词、日期、榜单、季、集数…）：聚焦时白底黑字。 */
@Composable
fun TvChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    width: Dp? = null,
    fontSize: TextUnit = 16.sp,
    shape: Shape = RoundedCornerShape(50),
    horizontalPadding: Dp = 20.dp,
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
                    f.focused -> Color.White
                    selected -> c.accent.copy(alpha = 0.14f)
                    else -> c.glass
                }, shape
            )
            .then(if (!f.focused && !selected) Modifier.border(1.dp, c.glassBorder, shape) else Modifier)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = when {
                f.focused -> FocusInk
                selected -> c.accent
                else -> c.chipFg
            },
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** 「预留」小标签。 */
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

/** Apple TV 风格顶部导航：左 Logo、中间悬浮玻璃胶囊标签栏、右侧圆形玻璃按钮。 */
@Composable
fun TopBar(st: AppState) {
    val c = LocalTvColors.current
    // 订阅追更写入版本；有未读追更更新时在「我的」菜单叠红点
    Prefs.followUpdateVersion
    val hasFollowUpdates = Prefs.follows().any { it.hasUpdate }
    val tabs = listOf("home" to "首页", "find" to "找剧", "rank" to "排行榜", "new" to "新剧", "mine" to "我的")
    Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 43.dp)) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(13.dp).clip(CircleShape).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text("红果TV", fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.accent)
        }
        Row(
            Modifier.align(Alignment.Center).atvGlass(RoundedCornerShape(50), 8.dp).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (key, label) ->
                val selected = st.tab == key
                val f = tvFocusOn(RoundedCornerShape(50), "tab:$key") { st.tabTo(key) }
                Box(
                    Modifier.then(f.modifier).height(42.dp).clip(RoundedCornerShape(21.dp))
                        .background(if (f.focused) Color.White else Color.Transparent)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                        color = when { f.focused -> FocusInk; selected -> c.accent; else -> c.text2 }
                    )
                    if (key == "mine" && hasFollowUpdates) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp)
                                .size(9.dp).clip(CircleShape).background(Color(0xFFFF3B30))
                        )
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn("◐", size = 38.dp, focusKey = "top:theme") { st.toggleTheme() }
            Spacer(Modifier.width(8.dp))
            CircleBtn("⚙", size = 38.dp, focusKey = "top:settings") { st.tabTo("settings") }
        }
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
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(14.dp)
    val f = tvFocusOn(shape, focusKey, onClick)
    Box(modifier.size(127.dp, 167.dp).then(f.modifier).background(c.bg2, shape)) {
        AsyncImage(
            model = coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99101114)))))
        if (f.focused) Box(Modifier.fillMaxSize().border(3.dp, c.focusRing, shape))
        Text(
            title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(9.dp)
        )
        if (badge != null) {
            Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xE6FFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(badge, fontSize = 11.sp, color = Color(0xFF15161B), fontWeight = FontWeight.Bold)
            }
        }
        if (corner != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xB8111318)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(corner, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** 自适应卡片网格：按可用宽度算每行能放几张（保持卡片原始尺寸，排不下就换行，绝不挤压）。 */
@Composable
fun <T> CardGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    spacing: Dp = 18.dp,
    cardWidth: Dp = 166.dp,
    bottomPadding: Dp = 14.dp,
    content: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier) {
        val cols = maxOf(1, ((maxWidth + spacing) / (cardWidth + spacing)).toInt())
        Column {
            items.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing), modifier = Modifier.padding(bottom = bottomPadding)) {
                    row.forEach { content(it) }
                }
            }
        }
    }
}

/** Apple TV 风格竖版海报卡（2:3）：整卡聚焦放大 + 白色描边 + 阴影，标题随卡放大。 */
@Composable
fun MediaCard(
    coverUrl: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 166.dp,
    coverHeight: Dp = 249.dp,
    badge: String? = null,
    corner: String? = null,
    foot: String? = null,
    subtitle: String? = null,
    tags: List<String> = emptyList(),
    redDot: Boolean = false,
    focusKey: String? = null
) {
    val c = LocalTvColors.current
    val shape = RoundedCornerShape(16.dp)
    val f = cardFocusModifier(shape, focusKey, onClick)
    val parallax = if (f.focused) 1f else 0f
    Column(modifier.width(width).then(f.modifier)) {
        Box(
            Modifier.fillMaxWidth().height(coverHeight)
                .shadow(if (f.focused) 30.dp else 8.dp, shape, clip = false)
        ) {
            Box(Modifier.fillMaxSize().clip(shape).background(c.bg2)) {
                // 聚焦分层视差：封面轻微上浮放大 + 斜向高光扫过（纯 GPU 合成，Android 9 可跑）
                Box(Modifier.fillMaxSize().graphicsLayer {
                    translationY = -5.dp.toPx() * parallax
                    scaleX = 1f + 0.025f * parallax; scaleY = scaleX
                }) {
                    AsyncImage(model = coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22101114), Color.Transparent, Color(0xAA101114)))))
                if (parallax > 0.01f) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.42f * parallax }.background(
                        Brush.linearGradient(listOf(Color.Transparent, Color(0x55FFFFFF), Color.Transparent),
                            start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(400f, 600f))
                    ))
                }
                if (badge != null) {
                    Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xEBFFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(badge, fontSize = 12.sp, color = Color(0xFF15161B), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                if (redDot) {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(7.dp).size(13.dp)
                            .clip(CircleShape).background(Color(0xFFFF3B30))
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                }
                if (corner != null) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xB8111318)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(corner, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                if (foot != null) {
                    Text(foot, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp))
                }
            }
            if (f.focused) Box(Modifier.fillMaxSize().border(3.dp, c.focusRing, shape))
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title.ifBlank { "—" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp, minLines = 1
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 12.sp, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Black, color = c.text)
        if (sub != null) {
            Spacer(Modifier.width(12.dp))
            Text(sub, fontSize = 12.sp, color = c.text3, fontWeight = FontWeight.SemiBold)
        }
        if (more != null && onMore != null) {
            Spacer(Modifier.weight(1f))
            Text(more, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.accent)
        }
    }
}

/** Apple TV 风格横向海报货架（竖版 2:3 大卡）。 */
@Composable
fun PosterShelf(
    title: String,
    sub: String?,
    items: List<SeriesSummary>,
    focusPrefix: String = "shelf:",
    onOpen: (SeriesSummary) -> Unit,
    onMore: (() -> Unit)? = null
) {
    if (items.isEmpty()) return
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead(title, sub, more = if (onMore != null) "查看全部 ›" else null, onMore = onMore)
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(316.dp),
        contentPadding = PaddingValues(horizontal = 43.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(items.size) { idx ->
            val it2 = items[idx]
            MediaCard(
                coverUrl = it2.coverUrl, title = it2.title,
                badge = it2.category.takeIf { it.isNotBlank() },
                corner = if (it2.episodeCount > 0) "全 ${it2.episodeCount} 集" else null,
                onClick = { onOpen(it2) },
                focusKey = "$focusPrefix${it2.id}"
            )
        }
    }
}

/** 旧版多行网格（保留给其它页面/兼容）。 */
@Composable
fun PosterRow(title: String, sub: String?, items: List<SeriesSummary>, onOpen: (SeriesSummary) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead(title, sub)
        CardGrid(items) { it2 ->
            MediaCard(
                coverUrl = it2.coverUrl, title = it2.title,
                badge = it2.category.takeIf { it.isNotBlank() },
                onClick = { onOpen(it2) }
            )
        }
    }
}

/** Apple TV 风格 Hero：全宽圆角大卡（始终深色画面 + 白字），主按钮白色胶囊。 */
@Composable
fun HeroCard(item: SeriesSummary, onPlay: () -> Unit, onDetail: () -> Unit, onReserve: () -> Unit, onButtonFocused: () -> Unit = {}) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.padding(horizontal = 43.dp).fillMaxWidth().height(288.dp).clip(shape).background(Color(0xFF1B1A28))
    ) {
        AsyncImage(model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), alpha = 0.55f)
        Box(Modifier.fillMaxSize().background(
            Brush.horizontalGradient(listOf(Color(0xF0141320), Color(0xC0141320), Color(0x55141320), Color(0x22141320)))
        ))
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0xAA000000)))
        ))
        Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 86.dp).width(138.dp).height(207.dp)
                .shadow(20.dp, RoundedCornerShape(16.dp), clip = false)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xFF2A2938))
        ) {
            AsyncImage(model = item.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.align(Alignment.CenterStart).padding(start = 36.dp).width(640.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(LocalTvColors.current.accent).padding(horizontal = 10.dp, vertical = 3.dp)) {
                    Text("红果热播 · 第 1 名", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(item.title.ifBlank { "红果短剧" }, fontSize = 44.sp, fontWeight = FontWeight.Black, color = Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 50.sp)
            Spacer(Modifier.height(6.dp))
            // Apple TV 风格元数据胶囊行
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = listOfNotNull(
                    item.category.takeIf { it.isNotBlank() },
                    if (item.episodeCount > 0) "全 ${item.episodeCount} 集" else null
                )
                chips.forEach { label ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))
                        .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(label, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                item.description.ifBlank { "红果短剧 · 免费短剧" }, fontSize = 14.sp,
                color = Color(0xCCFFFFFF), maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeroButton("▶ 播放第 1 集", primary = true, focusKey = "hero:play", onClick = onPlay, onFocused = onButtonFocused)
                HeroButton("详情", primary = false, focusKey = "hero:detail", onClick = onDetail, onFocused = onButtonFocused)
                HeroButton("＋ 预约", primary = false, focusKey = "hero:reserve", onClick = onReserve, onFocused = onButtonFocused)
            }
        }
    }
}

@Composable
private fun HeroButton(text: String, primary: Boolean, focusKey: String, onClick: () -> Unit, onFocused: () -> Unit = {}) {
    val f = tvFocusOn(RoundedCornerShape(50), focusKey, onFocus = { if (it) onFocused() }, onClick = onClick)
    Box(
        Modifier.then(f.modifier).height(48.dp)
            .shadow(if (primary) 12.dp else 0.dp, RoundedCornerShape(50), clip = false)
            .background(if (f.focused) Color.White else if (primary) Color(0x4DFFFFFF) else Color(0x33FFFFFF), RoundedCornerShape(50))
            .then(if (!f.focused) Modifier.border(1.dp, if (primary) Color(0xAAFFFFFF) else Color(0x55FFFFFF), RoundedCornerShape(50)) else Modifier)
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = if (f.focused) FocusInk else Color.White, maxLines = 1)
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

/** 首页「继续观看」Apple TV Up Next 风格横向宽卡（16:9）。 */
@Composable
fun ContinueShelf(items: List<com.bobvane.hongguotv.data.Hist>, onOpen: (com.bobvane.hongguotv.data.Hist) -> Unit) {
    if (items.isEmpty()) return
    val c = LocalTvColors.current
    Column(Modifier.padding(horizontal = 43.dp)) {
        SectionHead("继续观看", "接着上次看到的地方")
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(190.dp),
        contentPadding = PaddingValues(horizontal = 43.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(items.size) { idx ->
            val h = items[idx]
            val shape = RoundedCornerShape(18.dp)
            val f = cardFocusModifier(shape, "cont:${h.seriesId}", { onOpen(h) })
            Column(Modifier.width(248.dp).then(f.modifier)) {
                Box(Modifier.width(248.dp).height(140.dp).shadow(if (f.focused) 22.dp else 8.dp, shape, clip = false)) {
                    Box(Modifier.fillMaxSize().clip(shape).background(c.bg2)) {
                        AsyncImage(model = h.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33101114), Color(0x22101114), Color(0xBB0C0C14)))))
                        Box(
                            Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color(0x40FFFFFF))
                                .border(1.dp, Color(0x88FFFFFF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("▶", color = Color.White, fontSize = 15.sp) }
                        Box(Modifier.align(Alignment.TopEnd).padding(9.dp).clip(RoundedCornerShape(50)).background(Color(0x9E0A0A12)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("第 ${h.epNumber} 集", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 9.dp).height(4.dp).fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF))) {
                            Box(Modifier.fillMaxWidth(0.42f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                        }
                    }
                    if (f.focused) Box(Modifier.fillMaxSize().border(3.dp, c.focusRing, shape))
                }
                Spacer(Modifier.height(7.dp))
                Text(h.title.ifBlank { "—" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("第 ${h.epNumber} 集 · 继续观看", fontSize = 12.sp, color = c.text3, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** 兼容旧调用：单条历史记录横条（保留给其它页面）。 */
@Composable
fun ContinueCard(h: com.bobvane.hongguotv.data.Hist, onClick: () -> Unit) {
    val c = LocalTvColors.current
    Row(
        Modifier.padding(horizontal = 43.dp).padding(top = 14.dp).fillMaxWidth().height(66.dp)
            .atvGlass(RoundedCornerShape(18.dp), 8.dp)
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
        TvButton("▶ 继续播放", onClick = onClick, primary = true, height = 44.dp, fontSize = 16.sp)
    }
}

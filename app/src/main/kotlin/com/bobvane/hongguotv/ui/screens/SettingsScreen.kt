package com.bobvane.hongguotv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusInk
import com.bobvane.hongguotv.ui.FocusYellow
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.TvChip
import com.bobvane.hongguotv.ui.atvGlass
import com.bobvane.hongguotv.ui.tvFocus

private val CATS = listOf("外观", "播放", "账号与互动", "内容与缓存", "关于")

@Composable
fun SettingsScreen(st: AppState) {
    val c = LocalTvColors.current
    var cat by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("设置", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(12.dp))
            Text("红果TV v${com.bobvane.hongguotv.BuildConfig.VERSION_NAME.removePrefix("v")}", fontSize = 13.sp, color = c.text3)
        }
        Spacer(Modifier.height(12.dp))

        // 方案 2：左分类 + 右内容
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 43.dp)) {
            Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CATS.forEachIndexed { i, name ->
                    val f = tvFocus(RoundedCornerShape(12.dp)) { cat = i }
                    Box(
                        Modifier.fillMaxWidth().then(f.modifier)
                            .background(
                                when {
                                    f.focused -> FocusYellow
                                    cat == i -> c.chip
                                    else -> Color.Transparent
                                }, RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        Text(
                            name, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            color = when {
                                f.focused -> FocusInk
                                cat == i -> c.text
                                else -> c.text2
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.width(22.dp))
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                    .padding(end = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (cat) {
                    0 -> { // 外观
                        SettingCard("主题配色", "Apple 系统色两套：灰色（systemGroupedBackground + 白色卡片）/ 黑色（纯黑 + 深灰卡片）。播放区域固定黑色。") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("gray" to "灰色", "dark" to "黑色").forEach { (k, label) ->
                                    TvChip(label, selected = st.theme == k, height = 38.dp, fontSize = 15.sp, horizontalPadding = 18.dp) {
                                        if (st.theme != k) st.toggleTheme()
                                    }
                                }
                            }
                        }
                        SettingCard("遥控焦点", "Apple TV 式焦点：白色胶囊 + 白色 3dp 描边 + 柔光投影 + 放大；选中用 systemRed 强调色（不占白色）。") {
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(FocusYellow)
                                    .border(1.dp, c.line, RoundedCornerShape(50))
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) { Text("焦点示例", fontSize = 14.sp, color = FocusInk, fontWeight = FontWeight.Bold) }
                        }
                    }
                    1 -> { // 播放
                        var sec by remember { mutableStateOf(Prefs.bufferSec) }
                        SettingCard("起播缓冲", "网络流开始播放前先缓冲的时长；本地预缓存文件不等。") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15 to "15 秒", 30 to "30 秒", 60 to "60 秒").forEach { (v, label) ->
                                    TvChip(label, selected = sec == v, height = 38.dp, fontSize = 14.sp, horizontalPadding = 14.dp) {
                                        sec = v; Prefs.bufferSec = v
                                    }
                                }
                            }
                        }
                        var hide by remember { mutableStateOf(Prefs.osdHideSec) }
                        SettingCard("控制栏自动隐藏", "播放时不操作，进度条/按钮自动消失。") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(5 to "5 秒", 10 to "10 秒", 0 to "不隐藏").forEach { (v, label) ->
                                    TvChip(label, selected = hide == v, height = 38.dp, fontSize = 14.sp, horizontalPadding = 14.dp) {
                                        hide = v; Prefs.osdHideSec = v
                                    }
                                }
                            }
                        }
                        SettingCard("清晰度上限", "当前最高 1080p（播放页可随时切换）；后续按解码器自动选流。") {
                            Text("1080p", fontSize = 15.sp, color = c.text2, fontWeight = FontWeight.Bold)
                        }
                        SettingCard("自动连播 / 断点续播", "播完自动下一集；重开 App 从上次位置继续。") {
                            Text("开", fontSize = 15.sp, color = c.text2, fontWeight = FontWeight.Bold)
                        }
                    }
                    2 -> { // 账号与互动
                        SettingCard(
                            "账号 · 抖音扫码登录",
                            if (com.bobvane.hongguotv.data.Prefs.loggedIn) "已登录：${com.bobvane.hongguotv.data.Prefs.userName}" else "用抖音 App 扫码授权，登录红果账号（云端收藏/追更/消息）"
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TvChip(
                                    if (com.bobvane.hongguotv.data.Prefs.loggedIn) "账号与登录" else "抖音扫码登录",
                                    height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp
                                ) { st.go(com.bobvane.hongguotv.ui.Route.Login) }
                                if (!com.bobvane.hongguotv.data.Prefs.loggedIn) {
                                    Spacer(Modifier.width(8.dp))
                                    ResBadge("新")
                                }
                            }
                        }
                        SettingCard("弹幕", "弹幕条 / 输入 / 开关") { ResBadge() }
                        SettingCard("评论 / 剧评", "评论区与剧评") { ResBadge() }
                    }
                    3 -> { // 内容与缓存
                        SettingCard("本机观看记录", "清空本机观看历史（收藏不动）。") {
                            TvChip("清空历史", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                Prefs.clearHistory(); st.showToast("已清空本机观看历史")
                            }
                        }
                        val context = androidx.compose.ui.platform.LocalContext.current
                        var pageStats by remember { mutableStateOf(com.bobvane.hongguotv.data.Cache.stats()) }
                        var playStats by remember { mutableStateOf(com.bobvane.hongguotv.data.PlayCache.stats(context)) }
                        fun fmt(b: Long): String = when {
                            b >= 1024 * 1024 -> "%.1f MB".format(b / 1048576.0)
                            b >= 1024 -> "%.0f KB".format(b / 1024.0)
                            else -> "$b B"
                        }
                        SettingCard(
                            "页面缓存",
                            "首页/找剧/排行榜/新剧/详情等接口数据（最多 ${com.bobvane.hongguotv.data.Cache.MAX_ENTRIES} 条/8MB，7 天自动过期清理）· 当前 ${pageStats.entries} 条 ${fmt(pageStats.bytes)}"
                        ) {
                            TvChip("清除页面缓存", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                com.bobvane.hongguotv.data.Cache.clear(); pageStats = com.bobvane.hongguotv.data.Cache.stats()
                                st.showToast("已清除页面缓存")
                            }
                        }
                        SettingCard(
                            "播放缓存",
                            "预缓存的剧集视频（只保留当前集+下一集，上限 1.5GB，72 小时残留自动清理；剩余空间 <100MB 不预取）· 当前 ${playStats.first} 个文件 ${fmt(playStats.second)}"
                        ) {
                            TvChip("清除播放缓存", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                com.bobvane.hongguotv.data.PlayCache.clear(context); playStats = com.bobvane.hongguotv.data.PlayCache.stats(context)
                                st.showToast("已清除播放缓存")
                            }
                        }
                        var imgStats by remember { mutableStateOf(com.bobvane.hongguotv.data.ImageCache.stats(context)) }
                        SettingCard(
                            "图片缓存",
                            "剧集封面/剧照磁盘缓存（Coil）· 当前 ${imgStats.first} 个文件 ${fmt(imgStats.second)}"
                        ) {
                            TvChip("清除图片缓存", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                com.bobvane.hongguotv.data.ImageCache.clear(context); imgStats = com.bobvane.hongguotv.data.ImageCache.stats(context)
                                st.showToast("已清除图片缓存")
                            }
                        }
                        SettingCard(
                            "一键清理",
                            "普通清理：页面缓存 + 播放缓存；深度清理：再清图片缓存（下次进页面重新拉取）"
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TvChip("普通清理", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                    com.bobvane.hongguotv.data.Cache.clear(); com.bobvane.hongguotv.data.PlayCache.clear(context)
                                    pageStats = com.bobvane.hongguotv.data.Cache.stats(); playStats = com.bobvane.hongguotv.data.PlayCache.stats(context)
                                    imgStats = com.bobvane.hongguotv.data.ImageCache.stats(context)
                                    st.showToast("已清理页面缓存与播放缓存")
                                }
                                Spacer(Modifier.width(8.dp))
                                TvChip("深度清理", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                    com.bobvane.hongguotv.data.Cache.clear(); com.bobvane.hongguotv.data.PlayCache.clear(context)
                                    com.bobvane.hongguotv.data.ImageCache.clear(context)
                                    pageStats = com.bobvane.hongguotv.data.Cache.stats(); playStats = com.bobvane.hongguotv.data.PlayCache.stats(context)
                                    imgStats = com.bobvane.hongguotv.data.ImageCache.stats(context)
                                    st.showToast("已深度清理全部缓存")
                                }
                            }
                        }
                    }
                    else -> { // 关于
                        SettingCard(
                            "红果TV",
                            "红果短剧非官方 Android TV 客户端 · 与红果官方无关 · 仅个人自用 · 开源学习用途\n版本 v${com.bobvane.hongguotv.BuildConfig.VERSION_NAME.removePrefix("v")} · 仅 32 位 / 64 位通用 APK"
                        ) {
                            TvChip("检查更新", height = 38.dp, fontSize = 14.sp, horizontalPadding = 16.dp) {
                                st.showToast("正在检查更新…")
                                st.requestUpdateCheck()
                            }
                        }
                        SettingCard("项目地址", "github.com/bobvane/hongguo-tv") {
                            Text("GitHub", fontSize = 14.sp, color = c.text3, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, desc: String, control: @Composable () -> Unit) {
    val c = LocalTvColors.current
    Column(
        Modifier.fillMaxWidth().atvGlass(RoundedCornerShape(16.dp), 8.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Text("•", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.accent) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text(desc, fontSize = 13.sp, color = c.text2, lineHeight = 18.sp)
            }
            Spacer(Modifier.width(16.dp))
            control()
        }
    }
}

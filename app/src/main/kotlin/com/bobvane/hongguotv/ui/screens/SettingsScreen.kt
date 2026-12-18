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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.ResBadge
import com.bobvane.hongguotv.ui.TopBar
import com.bobvane.hongguotv.ui.tvClickable

@Composable
fun SettingsScreen(st: AppState) {
    val c = LocalTvColors.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(st)
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("设置", fontSize = 30.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.width(12.dp))
            Text("红果TV v${com.bobvane.hongguotv.BuildConfig.VERSION_NAME.removePrefix("v")}", fontSize = 13.sp, color = c.text3)
        }

        Column(Modifier.padding(horizontal = 43.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingRow("主题", "默认白；可切灰（无黑色主题）") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("light" to "白", "gray" to "灰").forEach { (k, label) ->
                        val on = st.theme == k
                        Box(
                            Modifier.height(38.dp)
                                .tvClickable(RoundedCornerShape(50)) { if (st.theme != k) st.toggleTheme() }
                                .background(if (on) c.inverse else c.chip).padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = if (on) c.inverseFg else c.chipFg)
                        }
                    }
                }
            }
            SettingRow("清晰度上限", "首版默认最高 1080p（后续可在播放页切换）") {
                Text("1080p", fontSize = 15.sp, color = c.text2, fontWeight = FontWeight.Bold)
            }
            SettingRow("自动连播 / 断点续播", "播完自动下一集；重开 App 从上次位置继续") {
                Text("开", fontSize = 15.sp, color = c.text2, fontWeight = FontWeight.Bold)
            }
            SettingRow("弹幕", "弹幕条/输入/开关（首版不开发）") { ResBadge() }
            SettingRow("评论 / 剧评", "评论区与剧评（首版不开发）") { ResBadge() }
            SettingRow("账号 / 扫码登录", "红果账号与本机记录分开（首版不开发）") { ResBadge() }
            SettingRow("数据与缓存", "清除本机观看历史与收藏") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.height(38.dp).tvClickable(RoundedCornerShape(50)) {
                            Prefs.clearHistory(); st.showToast("已清空本机观看历史")
                        }.background(c.chip).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("清空历史", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text) }
                    Box(
                        Modifier.height(38.dp).tvClickable(RoundedCornerShape(50)) {
                            st.showToast("当前已是最新版本")
                        }.background(c.chip).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("检查更新", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text) }
                }
            }
            SettingRow("关于", "非官方客户端 · 与红果官方无关 · 仅个人自用") {
                Text("GitHub", fontSize = 15.sp, color = c.text2, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingRow(k: String, desc: String, control: @Composable () -> Unit) {
    val c = LocalTvColors.current
    Row(
        Modifier.fillMaxWidth().background(c.surface2, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(210.dp)) {
            Text(k, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
        }
        Column(Modifier.weight(1f)) {
            Text(desc, fontSize = 14.sp, color = c.text2)
        }
        control()
    }
}

package com.bobvane.hongguotv.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.CircleBtn
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.atvGlass
import com.bobvane.hongguotv.ui.TvChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 抖音扫码登录页：取抖音开放平台二维码 → 轮询 → 用 code 换红果 session。
 * 流程与桌面客户端一致（见 docs/LOGIN-RESEARCH.md）。
 */
@Composable
fun LoginScreen(st: AppState) {
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()

    var logged by remember { mutableStateOf(Prefs.loggedIn) }
    var userName by remember { mutableStateOf(Prefs.userName) }
    var douyin by remember { mutableStateOf(Prefs.douyinName) }
    var avatar by remember { mutableStateOf(Prefs.userAvatar) }

    var token by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var png by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("正在获取二维码…") }
    var busy by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    // 取二维码
    LaunchedEffect(refreshKey) {
        if (logged) return@LaunchedEffect
        png = null; token = ""; status = "正在获取二维码…"
        runCatching { Repo.loginQrStart() }
            .onSuccess { q ->
                token = q.token; state = q.state; png = q.pngBase64
                status = "请用手机 抖音 App 扫码授权（红果短剧官网）"
            }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; status = "获取二维码失败：${it.message}" }
    }

    // 轮询
    LaunchedEffect(token) {
        if (token.isEmpty() || logged) return@LaunchedEffect
        busy = false
        while (isActive) {
            delay(1500)
            val p = runCatching { Repo.loginPoll(token, state) }.getOrNull() ?: continue
            when (p.status) {
                "scanned" -> status = "已扫码，请在抖音里点「同意授权」"
                "confirmed" -> {
                    status = "已授权，正在登录…"
                    val code = p.code
                    if (code.isNotEmpty()) {
                        val r = runCatching { Repo.loginBind(code, state) }
                        r.onSuccess { res ->
                            Repo.saveSession(res)
                            logged = true; userName = res.userName; douyin = res.douyinName; avatar = res.avatar
                            status = "登录成功"
                            st.showToast("已登录：${res.userName}")
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; status = "登录失败：${it.message}" }
                    } else {
                        status = "授权返回缺少 code"
                    }
                    break
                }
                "expired", "5" -> {
                    status = "二维码已过期，正在换新…"
                    delay(400)
                    refreshKey++
                    break
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 43.dp).padding(top = 16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleBtn("‹", focusKey = "top:back") { st.back() }
            Spacer(Modifier.width(14.dp))
            Text("抖音扫码登录", fontSize = 26.sp, fontWeight = FontWeight.Black, color = c.text)
        }

        if (!logged) {
            Row(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp).atvGlass(RoundedCornerShape(20.dp), 12.dp).padding(18.dp)) {
                Box(
                    Modifier.width(360.dp).height(360.dp).clip(RoundedCornerShape(18.dp)).background(c.bg2),
                    contentAlignment = Alignment.Center
                ) {
                    val b64 = png
                    if (b64 != null) {
                        val bmp = remember(b64) {
                            runCatching {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }.getOrNull()
                        }
                        if (bmp != null) {
                            Image(bmp.asImageBitmap(), contentDescription = "抖音登录二维码", modifier = Modifier.fillMaxSize().padding(10.dp))
                        } else {
                            Text("二维码解码失败", fontSize = 14.sp, color = c.text3)
                        }
                    } else {
                        Text("正在加载二维码…", fontSize = 15.sp, color = c.text3)
                    }
                }
                Spacer(Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text("登录步骤", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "1. 手机打开 抖音 App → 扫一扫，扫左边二维码\n" +
                            "2. 手机上出现「红果短剧官网 申请获得你的抖音头像、昵称」→ 点同意授权\n" +
                            "3. 电视端自动获取红果账号（收藏、追更、消息会同步显示）",
                        fontSize = 15.sp, color = c.text2, lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(status, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("换一张二维码", onClick = { refreshKey++ }, height = 48.dp, fontSize = 16.sp)
                        TvButton("返回", onClick = { st.back() }, height = 48.dp, fontSize = 16.sp)
                    }
                }
            }
        } else {
            Row(Modifier.padding(horizontal = 43.dp).padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(c.bg2)) {
                    AsyncImage(model = avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(userName.ifBlank { "已登录" }, fontSize = 24.sp, fontWeight = FontWeight.Black, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "红果账号已登录" + if (douyin.isNotBlank()) " · 抖音：$douyin" else "",
                        fontSize = 14.sp, color = c.text2
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("收藏 / 追更 / 消息 现在可在「我的」查看", fontSize = 13.sp, color = c.text3)
                }
                TvButton("退出登录", onClick = {
                    Repo.logout()
                    logged = false; userName = ""; douyin = ""; avatar = ""
                    refreshKey++
                    st.showToast("已退出登录")
                }, height = 48.dp, fontSize = 16.sp)
                Spacer(Modifier.width(10.dp))
                TvButton("返回", onClick = { st.back() }, height = 48.dp, fontSize = 16.sp)
            }
        }
    }
}

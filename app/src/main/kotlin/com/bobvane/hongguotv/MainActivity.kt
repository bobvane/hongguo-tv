package com.bobvane.hongguotv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.TvTheme
import com.bobvane.hongguotv.ui.screens.DetailScreen
import com.bobvane.hongguotv.ui.screens.FindScreen
import com.bobvane.hongguotv.ui.screens.HomeScreen
import com.bobvane.hongguotv.ui.screens.LoginScreen
import com.bobvane.hongguotv.ui.screens.MineScreen
import com.bobvane.hongguotv.ui.screens.NewScreen
import com.bobvane.hongguotv.ui.screens.PlayerScreen
import com.bobvane.hongguotv.ui.screens.RankScreen
import com.bobvane.hongguotv.ui.screens.SettingsScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(applicationContext)
        Repo.init(applicationContext)
        setContent { App() }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val st = remember { AppState(ctx) }
    TvTheme(st.theme) {
        val c = LocalTvColors.current
        Box(Modifier.fillMaxSize().background(c.bg)) {
            // 先注册全局返回；各页面内部的 BackHandler（如播放页弹窗/错误框）注册更晚，优先响应
            BackHandler(enabled = st.canGoBack || st.route != Route.Home) { st.back() }
            // 冷启动把焦点放到顶部「首页」标签，遥控器一按就有定位
            LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos { }
                FocusBus.request("tab:home")
            }
            when (val r = st.route) {
                Route.Home -> HomeScreen(st)
                Route.Find -> FindScreen(st)
                Route.Rank -> RankScreen(st)
                Route.New -> NewScreen(st)
                Route.Mine -> MineScreen(st)
                Route.Settings -> SettingsScreen(st)
                Route.Login -> LoginScreen(st)
                is Route.Detail -> DetailScreen(st, r)
                is Route.Play -> PlayerScreen(st, r)
            }
            st.toast?.let { msg ->
                LaunchedEffect(msg) {
                    delay(1700)
                    if (st.toast == msg) st.toast = null
                }
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)
                        .clip(RoundedCornerShape(50)).background(c.inverse)
                        .padding(horizontal = 22.dp, vertical = 11.dp)
                ) {
                    Text(msg, color = c.inverseFg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

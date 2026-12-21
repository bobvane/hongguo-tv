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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import android.view.WindowManager
import com.bobvane.hongguotv.data.Prefs
import com.bobvane.hongguotv.data.Repo
import com.bobvane.hongguotv.data.Updater
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.bobvane.hongguotv.ui.FocusBus
import com.bobvane.hongguotv.ui.TvButton
import com.bobvane.hongguotv.ui.tvFocusOn
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import com.bobvane.hongguotv.ui.AppState
import com.bobvane.hongguotv.ui.LocalTvColors
import com.bobvane.hongguotv.ui.Route
import com.bobvane.hongguotv.ui.TvTheme
import com.bobvane.hongguotv.ui.AtvBackground
import com.bobvane.hongguotv.ui.atvGlass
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
        AtvBackground {
            // 先注册全局返回；各页面内部的 BackHandler（如播放页弹窗/错误框）注册更晚，优先响应
            BackHandler(enabled = st.canGoBack || st.route != Route.Home) { st.back() }
            // 冷启动把焦点放到顶部「首页」标签，遥控器一按就有定位
            LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos { }
                FocusBus.request("tab:home")
                Repo.warmup()
            }
            // 启动/回到前台自动检查更新（10 分钟内不重复请求；有新版立即弹窗）+ 设置页手动「检查更新」
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        if (System.currentTimeMillis() - Prefs.lastUpdateCheck >= 10L * 60 * 1000) {
                            st.requestUpdateCheck(manual = false)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }
            LaunchedEffect(st.updateRequest) {
                if (st.updateRequest == 0) return@LaunchedEffect
                val manual = st.updateCheckManual
                st.updateChecking = true
                st.updateErr = null
                val res = Updater.check()
                Prefs.lastUpdateCheck = System.currentTimeMillis()
                st.updateChecking = false
                res.onSuccess { info ->
                    if (info != null) {
                        st.updateInfo = info
                        st.updatePct = -1
                        st.updateVisible = true
                        FocusBus.request("update:now")
                    } else if (manual) st.showToast("当前已是最新版本")
                }.onFailure {
                    if (manual) { st.updateErr = it.message ?: it.toString(); st.updateVisible = true }
                }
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
            if (st.updateVisible) {
                // 遮罩放在主窗口里：保证全屏压暗，Dialog 窗口只负责弹窗本身和焦点隔离
                Box(Modifier.fillMaxSize().background(Color(0x99000000)))
            }
            UpdateDialog(st)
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


@Composable
private fun UpdateDialog(st: com.bobvane.hongguotv.ui.AppState) {
    val ctx = LocalContext.current
    val c = LocalTvColors.current
    val scope = rememberCoroutineScope()
    if (!st.updateVisible) return
    val info = st.updateInfo
    // 用独立 Dialog 窗口承载：焦点/按键困在弹窗内，不会漏到后面的主界面
    Dialog(
        onDismissRequest = { st.dismissUpdate() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
    // 让 Dialog 窗口真正铺满全屏（默认高度 wrap_content 会导致遮罩只盖住弹窗那一条）
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setDimAmount(0f)
        }
    }
    val prompt = info != null && st.updatePct !in 0..100 && st.updatePct != 101
    var focusNow by remember { mutableStateOf(true) }
    if (prompt) {
        LaunchedEffect(info?.version) {
            focusNow = true
            // Dialog 窗口刚创建/拿到窗口焦点时第一次 requestFocus 可能落空；短时间内重复请求，保证默认停在「立即升级」
            repeat(12) { i ->
                delay(if (i == 0) 80 else 140)
                if (focusNow && st.updatePct !in 0..100 && st.updatePct != 101) FocusBus.request("update:now")
            }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .then(if (prompt) Modifier.onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionLeft, Key.DirectionRight -> {
                        focusNow = !focusNow
                        FocusBus.request(if (focusNow) "update:now" else "update:later")
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> true
                    else -> false
                }
            } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.width(620.dp).atvGlass(RoundedCornerShape(24.dp), 18.dp)
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            if (info == null) {
                // 手动检查失败等
                Text("检查更新失败", fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.text)
                Spacer(Modifier.height(8.dp))
                Text(st.updateErr ?: "网络异常，请稍后重试", fontSize = 14.sp, color = c.text2)
                Spacer(Modifier.height(16.dp))
                Row {
                    TvButton("重试", onClick = {
                        st.updateVisible = false; st.updateErr = null; st.requestUpdateCheck()
                    }, primary = true)
                    Spacer(Modifier.width(10.dp))
                    TvButton("关闭", onClick = { st.dismissUpdate() })
                }
                return@Column
            }
            Text("发现新版本 v${info.version}", fontSize = 22.sp, fontWeight = FontWeight.Black, color = c.text)
            Spacer(Modifier.height(4.dp))
            Text(
                "当前版本 v${com.bobvane.hongguotv.BuildConfig.VERSION_NAME.removePrefix("v")}" +
                    if (info.size > 0) " · 安装包 %.1f MB".format(info.size / 1048576.0) else "",
                fontSize = 13.sp, color = c.text3
            )
            Spacer(Modifier.height(12.dp))
            Text(
                info.notes.ifBlank { "更新内容见 GitHub Release 页面。" },
                fontSize = 13.sp, color = c.text2, lineHeight = 19.sp, maxLines = 10,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().height(180.dp).verticalScroll(rememberScrollState())
            )
            if (st.updateErr != null) {
                Spacer(Modifier.height(8.dp))
                Text("下载失败：${st.updateErr}", fontSize = 13.sp, color = c.accent, maxLines = 2)
            }
            Spacer(Modifier.height(10.dp))
            if (st.updatePct in 0..100) {
                Text(
                    if (st.updatePct < 100) "正在下载更新 ${st.updatePct}%…" else "下载完成，正在打开安装器…",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.chip)) {
                    Box(Modifier.fillMaxWidth(st.updatePct.coerceIn(0, 100) / 100f).height(6.dp).background(c.accent))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "若出现「未知来源应用」提示，请选择允许安装；覆盖安装即可保留数据。",
                    fontSize = 12.sp, color = c.text3
                )
                Spacer(Modifier.height(8.dp))
                TvButton("关闭", onClick = { st.dismissUpdate() })
            } else if (st.updatePct == 101) {
                Text("已下载完成，按提示在系统安装器中确认安装。", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(10.dp))
                Row {
                    TvButton("再次打开安装器", onClick = {
                        scope.launch {
                            runCatching {
                                val f = Updater.download(ctx, info) { }
                                Updater.install(ctx, f)
                            }
                        }
                    }, primary = true)
                    Spacer(Modifier.width(10.dp))
                    TvButton("关闭", onClick = { st.dismissUpdate() })
                }
            } else {
                Row {
                    TvButton("立即升级", onClick = {
                        scope.launch {
                            st.updateErr = null
                            st.updatePct = 0
                            runCatching { Updater.download(ctx, info) { p -> st.updatePct = p } }
                                .onSuccess { f ->
                                    st.updatePct = 101
                                    runCatching { Updater.install(ctx, f) }
                                        .onFailure { st.updateErr = it.message ?: it.toString() }
                                }
                                .onFailure { st.updateErr = it.message ?: it.toString(); st.updatePct = -1 }
                        }
                    }, primary = true, focusKey = "update:now")
                    Spacer(Modifier.width(10.dp))
                    TvButton("取消", onClick = { st.dismissUpdate() }, focusKey = "update:later")
                }
            }
        }
    }
    }
}

package com.bobvane.hongguotv.ui

import android.content.Context
import android.util.Log
import com.bobvane.hongguotv.BuildConfig
import com.bobvane.hongguotv.data.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bobvane.hongguotv.data.Prefs

sealed class Route {
    object Home : Route()
    object Find : Route()
    object Rank : Route()
    object New : Route()
    object Mine : Route()
    object Settings : Route()
    object Login : Route()
    data class Detail(val seriesId: String, val title: String) : Route()
    data class Play(
        val seriesId: String, val title: String, val cover: String,
        val epId: String = "", val epNumber: Int = 1,
        /** >0 表示这是「继续播放」，播放器仅在这一集起播时 seek 到该位置；自动连播/手动选集永远为 0。 */
        val resumeMs: Long = 0L
    ) : Route()
}

class AppState(ctx: Context) {
    var theme by mutableStateOf(Prefs.theme)
        private set
    var tab by mutableStateOf("home")
        private set
    var route: Route by mutableStateOf(Route.Home)
        private set
    var toast: String? by mutableStateOf(null)

    // ---- 应用内更新（设置页「检查更新」/ 启动自动检查） ----
    var updateRequest by mutableStateOf(0)   // 设置页点一次 +1，触发检查
        private set
    var updateInfo by mutableStateOf<com.bobvane.hongguotv.data.Updater.Info?>(null)
    var updateVisible by mutableStateOf(false)
    var updateChecking by mutableStateOf(false)
    var updatePct by mutableStateOf(-1)      // -1 未下载，0..100 下载进度，101 已下载准备安装
    var updateErr by mutableStateOf<String?>(null)
    var updateCheckManual by mutableStateOf(false)   // 手动点「检查更新」才提示"已是最新版本"
        private set
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastUpdateRequestAt = 0L
    fun requestUpdateCheck(manual: Boolean = true) {
        val now = System.currentTimeMillis()
        // 自动检查去重：正在检查或 5 秒内重复触发（冷启动显式检查 + ON_RESUME）只发一次
        if (!manual && (updateChecking || now - lastUpdateRequestAt < 5_000)) return
        lastUpdateRequestAt = now
        updateCheckManual = manual
        updateRequest++
        updateChecking = true
        updateErr = null
        val t0 = System.currentTimeMillis()
        Log.d("ohg", "update check start manual=$manual current=${BuildConfig.VERSION_NAME}")
        updateScope.launch {
            val res = Updater.check()
            updateChecking = false
            val elapsed = System.currentTimeMillis() - t0
            res.onSuccess { info ->
                // 只有成功拿到有效响应才写冷却时间；失败不阻塞下次冷启动/前台重试
                Prefs.lastUpdateCheck = System.currentTimeMillis()
                Log.d("ohg", "update check ok elapsed=${elapsed}ms manual=$manual latest=${info?.version ?: "none"}")
                if (info != null) {
                    updateInfo = info
                    updatePct = -1
                    updateVisible = true
                    FocusBus.pushOrigin(FocusBus.active)
                    FocusBus.request("update:now")
                } else if (manual) showToast("当前已是最新版本")
            }.onFailure {
                Log.d("ohg", "update check failed elapsed=${elapsed}ms manual=$manual err=${it.javaClass.simpleName}:${it.message}")
                if (manual) { updateErr = it.message ?: it.toString(); updateVisible = true }
            }
        }
    }
    fun dismissUpdate() {
        updateVisible = false
        val origin = FocusBus.popOrigin()
        val target = origin ?: "tab:home"
        FocusBus.active = target
        FocusBus.clear()
        FocusBus.request(target)
    }
    private val stack = mutableStateListOf<Route>()

    val canGoBack: Boolean get() = stack.isNotEmpty()

    /** 每个页面默认的焦点落点（页面切换后自动把黄色焦点送回这里，不靠用户再按方向键）。 */
    private fun focusKeyFor(r: Route): String? = when (r) {
        Route.Home -> "tab:home"
        Route.Find -> "tab:find"
        Route.Rank -> "tab:rank"
        Route.New -> "tab:new"
        Route.Mine -> "tab:mine"
        Route.Settings -> "top:settings"
        Route.Login -> "top:back"
        is Route.Detail -> "top:back"
        is Route.Play -> null // 播放页无常规焦点控件，遥控器左右直接操作播放器
    }

    fun tabTo(key: String) {
        stack.clear()
        FocusBus.clearOrigins()
        tab = key
        route = when (key) {
            "find" -> Route.Find
            "rank" -> Route.Rank
            "new" -> Route.New
            "mine" -> Route.Mine
            "settings" -> Route.Settings
            "login" -> Route.Login
            else -> Route.Home
        }
        focusKeyFor(route)?.let { FocusBus.request(it) }
    }

    fun go(r: Route) {
        FocusBus.pushOrigin(FocusBus.active)
        stack.add(route)
        route = r
        FocusBus.clear()
        focusKeyFor(r)?.let { FocusBus.request(it) }
    }

    fun back() {
        if (stack.isNotEmpty()) {
            val r = stack.removeAt(stack.size - 1)
            route = r
            val origin = FocusBus.popOrigin()
            if (origin != null) FocusBus.request(origin) else focusKeyFor(r)?.let { FocusBus.request(it) }
        } else if (route != Route.Home) {
            tabTo("home")
        }
    }

    fun toggleTheme() {
        theme = if (theme == "dark") "gray" else "dark"
        Prefs.theme = theme
        showToast("主题：" + if (theme == "gray") "灰色" else "黑色")
    }

    fun showToast(msg: String) { toast = msg }
}

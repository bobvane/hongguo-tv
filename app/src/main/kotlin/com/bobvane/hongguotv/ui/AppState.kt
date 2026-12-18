package com.bobvane.hongguotv.ui

import android.content.Context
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
        val epId: String = "", val epNumber: Int = 1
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
    private val stack = mutableStateListOf<Route>()

    val canGoBack: Boolean get() = stack.isNotEmpty()

    fun tabTo(key: String) {
        stack.clear()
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
    }

    fun go(r: Route) {
        stack.add(route)
        route = r
    }

    fun back() {
        if (stack.isNotEmpty()) {
            route = stack.removeAt(stack.size - 1)
        } else if (route != Route.Home) {
            tabTo("home")
        }
    }

    fun toggleTheme() {
        theme = if (theme == "light") "gray" else "light"
        Prefs.theme = theme
        showToast("主题：" + if (theme == "light") "白" else "灰")
    }

    fun showToast(msg: String) { toast = msg }
}

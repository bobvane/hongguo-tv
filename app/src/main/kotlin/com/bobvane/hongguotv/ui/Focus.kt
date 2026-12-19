package com.bobvane.hongguotv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 遥控焦点“落点”总线：页面/内容切换后，按 key 把黄色焦点送回目标控件。
 * 规则：用户按下 OK 后如果界面被替换（切 tab、进详情、返回），焦点仍落在原来对应的
 * 那个 tab / 返回键 / 列表项上，不会消失，也不用再按方向键才找回来。
 */
object FocusBus {
    private var _pending by mutableStateOf<String?>(null)
    val pending: String? get() = _pending

    fun request(key: String) {
        _pending = key
    }

    /** 只有匹配的控件消费它（避免别的控件抢走）。 */
    fun consume(key: String): Boolean {
        if (_pending == key) {
            _pending = null
            return true
        }
        return false
    }
}

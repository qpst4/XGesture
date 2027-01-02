package com.slideindex.app.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 无障碍进程内共享的 IME 顶缘；布局层读取，协调器写入。 */
object KeyboardTriggerImeState {
    @Volatile
    var imeVisible: Boolean = false

    @Volatile
    var imeTop: Int? = null

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun imeTopOrNull(): Int? = if (imeVisible) imeTop else null

    fun update(visible: Boolean, top: Int?) {
        val nextTop = if (visible) top else null
        val changed = (imeVisible != visible) || (imeTop != nextTop)
        imeVisible = visible
        imeTop = nextTop
        if (changed) {
            _revision.value = _revision.value + 1L
        }
    }
}

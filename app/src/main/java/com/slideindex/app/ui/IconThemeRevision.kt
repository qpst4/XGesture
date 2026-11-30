package com.slideindex.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 系统主题/图标包变化的代数。Compose 图标缓存和手写 LruCache 都把它放进 key，
 * 主题变化后即使旧 bitmap 仍被 UI 持有，也会因为 key 改变重新取图。
 */
object IconThemeRevision {
    private var revisionState by mutableIntStateOf(0)

    val value: Int
        get() = revisionState

    fun bump() {
        revisionState++
    }
}

/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.circle

/** App 与模块一致使用的 MiCTS 即圈即搜调用协议。 */
object CircleToSearchProtocol {
    const val TRIGGER_MARKER = "slideindex_circle_to_search_trigger"
    const val INVOCATION_TIME_KEY = "invocation_time_ms"
    const val ENTRY_POINT_KEY = "omni.entry_point"
    const val DEFAULT_ENTRY_POINT = 1

    const val GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox"
    const val XIAOMI_HOME_PACKAGE = "com.miui.home"
    const val XIAOMI_GLOBAL_LAUNCHER_PACKAGE = "com.mi.android.globallauncher"
    const val MEIZU_SYSTEM_UI_PACKAGE = "com.android.systemui"
}

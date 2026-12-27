package com.slideindex.app.widget.component.collage

import android.content.Context

/** 「钉图拼图」动作的参数：是否在执行后关闭屏幕上的所有钉图。 */
object PinCollagePrefs {
    const val PREFS_NAME = "pin_collage_prefs"
    private const val KEY_CLOSE_PINS = "close_pins_on_execute"
    private const val KEY_OPEN_PICKER_WHEN_EMPTY = "open_picker_when_no_pins"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 默认 false：保留原有的「钉图还在」行为。 */
    fun closePinsOnExecute(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CLOSE_PINS, false)

    fun setClosePinsOnExecute(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLOSE_PINS, enabled).apply()
    }

    /** 没有钉图时直接打开图片选择器；默认开启。 */
    fun openPickerWhenNoPins(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OPEN_PICKER_WHEN_EMPTY, true)

    fun setOpenPickerWhenNoPins(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_OPEN_PICKER_WHEN_EMPTY, enabled).apply()
    }
}

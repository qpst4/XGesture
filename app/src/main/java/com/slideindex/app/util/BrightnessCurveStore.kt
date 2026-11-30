package com.slideindex.app.util

import android.content.Context

/**
 * 亮度滑杆响应曲线：全局一份，所有「滑动调节亮度」触发共用。
 * 用轻量 SharedPreferences，避免为了一个标量再走整份设置快照。
 */
object BrightnessCurveStore {
    internal const val PREFS = "brightness_curve"
    private const val KEY_GAMMA = "gamma"

    fun isGamma(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_GAMMA, false)

    fun setGamma(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GAMMA, enabled)
            .apply()
    }
}

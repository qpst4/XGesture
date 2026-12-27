package com.slideindex.app.overlay.pickresult

import android.content.Context
import com.slideindex.app.overlay.PickResultTextSource

/**
 * 取词面板「来源锁」的持久化：锁定后关闭面板再取词仍保持锁定，并固定到锁定时选中的来源
 * （无障碍 / OCR）。沿用取词面板已有的 `pick_result_prefs`，不新建存储文件。
 */
object PickResultSourceLockPrefs {
    private const val KEY_LOCKED = "source_lock_locked"
    private const val KEY_SOURCE = "source_lock_source"

    fun read(context: Context): Pair<Boolean, PickResultTextSource?> {
        val prefs = context.applicationContext
            .getSharedPreferences(PickResultImageSharePrefs.PREFS_NAME, Context.MODE_PRIVATE)
        val locked = prefs.getBoolean(KEY_LOCKED, false)
        val source = when (prefs.getString(KEY_SOURCE, null)) {
            PickResultTextSource.A11Y.name -> PickResultTextSource.A11Y
            PickResultTextSource.OCR.name -> PickResultTextSource.OCR
            else -> null
        }
        return locked to source
    }

    fun write(context: Context, locked: Boolean, source: PickResultTextSource?) {
        val prefs = context.applicationContext
            .getSharedPreferences(PickResultImageSharePrefs.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putBoolean(KEY_LOCKED, locked)
            if (locked && source != null) {
                putString(KEY_SOURCE, source.name)
            } else {
                remove(KEY_SOURCE)
            }
        }.apply()
    }
}

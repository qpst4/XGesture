package com.slideindex.app.overlay.pickresult

import android.view.WindowManager

/**
 * 取词面板当前输入模式对应的窗口 flag（保留其余位）。
 *
 * 浏览态也必须是可获焦窗口，否则系统返回不会派发到浮窗；同时设置
 * FLAG_ALT_FOCUSABLE_IM，让它可获焦但不与输入法交互，保持取词前已弹出的键盘。
 * 只有编辑文字时才允许与输入法交互（清掉该 flag）。
 */
fun pickResultPanelInputFlags(baseFlags: Int, editMode: Boolean): Int {
    val focusable = baseFlags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
    return if (editMode) {
        focusable and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()
    } else {
        focusable or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
    }
}

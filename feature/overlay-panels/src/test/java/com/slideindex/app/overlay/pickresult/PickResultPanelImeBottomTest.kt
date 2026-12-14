package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 取词面板的键盘让位量：只有编辑态才认 IME 高度。
 *
 * 回归背景（用户反馈）：先开输入法、再指针取词时，底层 App 的键盘还在，面板打开瞬间采到的
 * IME 高度是「别人的键盘」；面板抢焦点把键盘收掉后这个值并不保证刷新，于是面板被永久顶在
 * 上方、不再回到居中 / 贴底。落位只信面板自己的键盘即可消除这一支。
 */
class PickResultPanelImeBottomTest {

    @Test
    fun nonEditMode_alsoReservesImeSpace() {
        // 点词 / 多选 / 图片模式也要让位：面板已改为不可获焦，键盘不会再被它收掉，
        // 所以读到的高度是真实值，直接拿来上浮；键盘收起时高度回 0，面板自动回落。
        assertEquals(320f, pickResultPanelImeBottom(320.dp, isEditMode = false).value, 0.01f)
        assertEquals(0f, pickResultPanelImeBottom(0.dp, isEditMode = false).value, 0.01f)
    }

    @Test
    fun editMode_reservesFullImeHeight() {
        assertEquals(320f, pickResultPanelImeBottom(320.dp, isEditMode = true).value, 0.01f)
    }

    @Test
    fun editModeWithoutKeyboard_isZero() {
        assertEquals(0f, pickResultPanelImeBottom(0.dp, isEditMode = true).value, 0.01f)
    }
}

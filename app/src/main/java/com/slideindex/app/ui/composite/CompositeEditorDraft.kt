package com.slideindex.app.ui.composite

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.slideindex.app.gesture.GestureAction

data class CompositeEditorStep(
    val id: Long,
    val action: GestureAction,
)

/**
 * 组合动作编辑页的未保存内容。
 *
 * 由编辑器 Nav entry 的 [CompositeEditorDraftViewModel] 持有：进入动作选择 / Shell / 按键
 * 子页时 composable 会离场再重建，但 entry 仍在返回栈里，ViewModel 和这里的草稿都保留；
 * 保存或返回时 entry 出栈，ViewModel 随之清理，不会把已放弃的修改留给下一次打开。
 */
class CompositeEditorDraft(initial: CompositeActionPreset?) {
    var name by mutableStateOf(initial?.name.orEmpty())

    val steps = mutableStateListOf<CompositeEditorStep>().apply {
        addAll(
            initial?.actions.orEmpty().mapIndexed { index, action ->
                CompositeEditorStep(index.toLong(), action)
            },
        )
    }

    private var nextStepId: Long = steps.size.toLong()

    fun addStep(action: GestureAction) {
        steps.add(CompositeEditorStep(nextStepId++, action))
    }

    fun removeStep(id: Long) {
        steps.removeAll { it.id == id }
    }

    fun moveStep(fromId: Long?, toId: Long?) {
        val fromIndex = steps.indexOfFirst { it.id == fromId }
        val toIndex = steps.indexOfFirst { it.id == toId }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return
        val moved = steps.removeAt(fromIndex)
        steps.add(toIndex, moved)
    }
}

/**
 * 作用域绑定到 `CompositePresetEditor` 这个 Nav entry。
 *
 * 不再放进 `MainNavContext`：后者会随 `rootBottomContentPadding` / `bottomNavReselectCount`
 * 重建，草稿会跟着丢；也不能只依赖页面 `onBack` 回调清理，因为系统返回走 `NavDisplay.onBack`，
 * 会直接 `pop()`，绕开顶栏按钮传入的清理逻辑。ViewModel 随 entry 出栈自动清理，两条路径一致。
 */
class CompositeEditorDraftViewModel : ViewModel() {
    private var draft: CompositeEditorDraft? = null

    fun draftFor(initial: CompositeActionPreset?): CompositeEditorDraft =
        draft ?: CompositeEditorDraft(initial).also { draft = it }
}

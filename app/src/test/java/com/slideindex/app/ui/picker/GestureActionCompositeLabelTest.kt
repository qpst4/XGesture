package com.slideindex.app.ui.picker

import android.content.Context
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.composite.CompositeActionPreset
import com.slideindex.app.ui.composite.CompositeActionPresetStore
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 「组合动作」条目的显示名必须带组合库里的名字，且**不拼「组合动作：」前缀**。
 *
 * 回归点：动作里只存 `presetId`（[GestureAction.CompositeRef]），名字只能现查
 * [CompositeActionPresetStore]；两个文案分支以前直接返回类型名「组合动作」，
 * 于是各种启动器添加完组合动作后，条目名永远叫「组合动作」，看不出是哪一个。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "zh-rCN")
class GestureActionCompositeLabelTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun clearStore() {
        CompositeActionPresetStore.save(context, emptyList())
    }

    @Test
    fun namedPreset_usesItsName() {
        CompositeActionPresetStore.save(
            context,
            listOf(
                CompositeActionPreset(
                    id = "preset-1",
                    name = "上班打卡",
                    actions = listOf(GestureAction.Back),
                ),
            ),
        )

        val label = gestureActionLabelText(context, GestureAction.CompositeRef("preset-1"))

        assertEquals("上班打卡", label)
    }

    @Test
    fun blankName_fallsBackToUntitled() {
        CompositeActionPresetStore.save(
            context,
            listOf(CompositeActionPreset(id = "preset-2", name = "", actions = emptyList())),
        )

        val label = gestureActionLabelText(context, GestureAction.CompositeRef("preset-2"))

        assertEquals(context.getString(R.string.composite_library_untitled), label)
    }

    @Test
    fun missingPreset_showsDeletedLabel() {
        val label = gestureActionLabelText(context, GestureAction.CompositeRef("deleted-preset"))

        assertEquals(context.getString(R.string.gesture_action_composite_missing), label)
    }

    @Test
    fun blankPresetId_showsDeletedLabel() {
        val label = gestureActionLabelText(context, GestureAction.CompositeRef(""))

        assertEquals(context.getString(R.string.gesture_action_composite_missing), label)
    }

    @Test
    fun savingPresets_bumpsRevision() {
        val before = CompositeActionPresetStore.revision

        CompositeActionPresetStore.save(
            context,
            listOf(CompositeActionPreset(id = "preset-3", name = "改名后", actions = emptyList())),
        )

        assertTrue(
            "组合库写操作必须让代次自增，否则面板标签缓存不会失效",
            CompositeActionPresetStore.revision > before,
        )
    }
}

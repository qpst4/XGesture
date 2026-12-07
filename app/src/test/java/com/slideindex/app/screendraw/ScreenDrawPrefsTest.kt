package com.slideindex.app.screendraw

import android.content.Context
import android.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ScreenDrawPrefsTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Before
    fun clear() {
        context.getSharedPreferences(ScreenDrawPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences(ScreenDrawPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun defaultOrientationIsHorizontal() {
        assertEquals(
            ScreenDrawOrientation.HORIZONTAL,
            ScreenDrawPrefs.resolveInitialOrientation(context),
        )
    }

    @Test
    fun fixedVerticalWins() {
        ScreenDrawPrefs.writeInitialOrientation(
            context,
            ScreenDrawPrefs.InitialOrientation.VERTICAL,
        )
        ScreenDrawPrefs.writeLastOrientation(context, ScreenDrawOrientation.HORIZONTAL)
        assertEquals(
            ScreenDrawOrientation.VERTICAL,
            ScreenDrawPrefs.resolveInitialOrientation(context),
        )
    }

    @Test
    fun memoryUsesLastOrientation() {
        ScreenDrawPrefs.writeInitialOrientation(
            context,
            ScreenDrawPrefs.InitialOrientation.MEMORY,
        )
        ScreenDrawPrefs.writeLastOrientation(context, ScreenDrawOrientation.VERTICAL)
        assertEquals(
            ScreenDrawOrientation.VERTICAL,
            ScreenDrawPrefs.resolveInitialOrientation(context),
        )
    }

    @Test
    fun shapeDefaultsToRectangle() {
        assertEquals(ScreenDrawShape.RECTANGLE, ScreenDrawPrefs.resolveInitialShape(context))
    }

    @Test
    fun shapeMemoryUsesLastShape() {
        // 默认就是「记忆」：上次用的箭头要能被沿用。
        ScreenDrawPrefs.writeLastShape(context, ScreenDrawShape.ARROW)
        assertEquals(ScreenDrawShape.ARROW, ScreenDrawPrefs.resolveInitialShape(context))
    }

    @Test
    fun fixedShapeWinsOverLastShape() {
        ScreenDrawPrefs.writeDefaultShape(context, ScreenDrawShape.TRIANGLE.name)
        ScreenDrawPrefs.writeLastShape(context, ScreenDrawShape.ARROW)
        assertEquals(ScreenDrawShape.TRIANGLE, ScreenDrawPrefs.resolveInitialShape(context))
    }

    @Test
    fun textBackgroundDefaultsToTransparent() {
        assertEquals(Color.TRANSPARENT, ScreenDrawPrefs.readTextBackgroundColor(context))
    }

    @Test
    fun textBackgroundColorRoundTrips() {
        val color = 0x80FFCC00.toInt()
        ScreenDrawPrefs.writeTextBackgroundColor(context, color)
        assertEquals(color, ScreenDrawPrefs.readTextBackgroundColor(context))
    }
}

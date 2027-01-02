package com.slideindex.app.ui

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class ActionGlyphIconsTest {
    @Test fun replacedActionIconsParseForBothIconVariants() {
        val replaced = listOf(
            GestureActionType.SCREENSHOT,
            GestureActionType.FULLSCREEN_SCREENSHOT_PICK,
            GestureActionType.SCREEN_SEARCH,
            GestureActionType.OPEN_VOLUME_PANEL,
            GestureActionType.OPEN_VOLUME_SLIDER,
            GestureActionType.CURRENT_APP_INFO,
            GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR,
            GestureActionType.SMART_SCREENSHOT,
            GestureActionType.INJECT_TEXT,
            GestureActionType.SELECT_TO_SPEAK,
        )
        for (type in replaced) {
            val outlined = gestureActionTypeOutlinedIcon(type)
            val thin = gestureActionTypeThinIcon(type)
            assertNotNull("outlined $type", outlined)
            assertNotNull("thin $type", thin)
        }
    }

    @Test fun aiServiceIconsResolveWithDedicatedTablerGlyphs() {
        val cloudOcr = AiServiceIcons.TextScanAi
        val todoAi = AiServiceIcons.ListAi
        val injectAi = AiServiceIcons.InputAi
        assertNotNull("cloud OCR icon", cloudOcr)
        assertNotNull("todo AI icon", todoAi)
        assertNotNull("inject AI icon", injectAi)
        assertEquals("AiTextScanAi", cloudOcr.name)
        assertEquals("AiListAi", todoAi.name)
        assertEquals("AiInputAi", injectAi.name)
    }

    @Test fun openLinkUsesThinGlyphForBothVariants() {
        val action = GestureAction.OpenLink("https://example.com")
        assertSame(MaterialSymbolThinIcons.Link, gestureActionImageVector(action))
        assertSame(MaterialSymbolThinIcons.Link, gestureActionImageVector(action, outlined = true))
    }

    @Test fun selectToSpeakUsesThinMaterialSymbolInBothVariants() {
        val expected = MaterialSymbolThinIcons.SelectToSpeak
        assertSame(expected, ThinActionIcons.SelectToSpeak)
        assertSame(expected, gestureActionTypeOutlinedIcon(GestureActionType.SELECT_TO_SPEAK))
        assertSame(expected, gestureActionTypeThinIcon(GestureActionType.SELECT_TO_SPEAK))
        assertSame(expected, gestureActionImageVector(GestureAction.SelectToSpeak))
        assertSame(expected, gestureActionImageVector(GestureAction.SelectToSpeak, outlined = true))
    }

    @Test fun compositeActionsUseDedicatedFlowGlyph() {
        assertSame(
            ThinActionIcons.Composite,
            gestureActionTypeOutlinedIcon(GestureActionType.COMPOSITE),
        )
        assertSame(
            ThinActionIcons.Composite,
            gestureActionTypeThinIcon(GestureActionType.COMPOSITE_REF),
        )
    }

    @Test fun launchersUseTheirDedicatedGlyphs() {
        val quickLauncher = GestureAction.QuickLauncher()
        assertSame(ThinActionIcons.QuickLauncher, gestureActionImageVector(quickLauncher))
        assertSame(
            ThinActionIcons.QuickLauncher,
            gestureActionImageVector(quickLauncher, outlined = true),
        )
        assertSame(
            ThinActionIcons.Hive,
            gestureActionTypeOutlinedIcon(GestureActionType.HONEYCOMB_LAUNCHER),
        )
        assertSame(
            ThinActionIcons.Hive,
            gestureActionTypeThinIcon(GestureActionType.HONEYCOMB_LAUNCHER),
        )
        assertSame(
            ThinActionIcons.RingLauncher,
            gestureActionTypeOutlinedIcon(GestureActionType.APP_RING_LAUNCHER),
        )
        assertSame(
            ThinActionIcons.RingLauncher,
            gestureActionTypeThinIcon(GestureActionType.APP_RING_LAUNCHER),
        )
    }

    @Test fun widgetPanelAndComponentsUseDifferentGlyphs() {
        assertSame(
            MiuixWidgetIcon,
            gestureActionTypeOutlinedIcon(GestureActionType.WIDGET_POPUP_OVERLAY),
        )
        assertSame(
            MiuixWidgetIcon,
            gestureActionTypeThinIcon(GestureActionType.WIDGET_POPUP_OVERLAY),
        )
        assertNotSame(ThinActionIcons.Widgets, MiuixWidgetIcon)
        assertNotSame(ThinActionIcons.QuickLauncher, ThinActionIcons.Apps)
    }

    @Test fun collageActionsUseTheirDedicatedGlyphs() {
        val photoCollage = GestureAction.FloatComponent("photo_collage")
        assertSame(ThinActionIcons.Collage, gestureActionImageVector(photoCollage))
        assertSame(ThinActionIcons.Collage, gestureActionImageVector(photoCollage, outlined = true))
        assertSame(
            ThinActionIcons.PinCollage,
            gestureActionTypeOutlinedIcon(GestureActionType.PIN_COLLAGE),
        )
        assertSame(
            ThinActionIcons.PinCollage,
            gestureActionTypeThinIcon(GestureActionType.PIN_COLLAGE),
        )
        assertSame(
            ThinActionIcons.PinCollage,
            gestureActionImageVector(GestureAction.PinCollage),
        )
        assertNotSame(ThinActionIcons.Inventory, ThinActionIcons.Collage)
        assertNotSame(ThinActionIcons.Pin, ThinActionIcons.PinCollage)
    }
}

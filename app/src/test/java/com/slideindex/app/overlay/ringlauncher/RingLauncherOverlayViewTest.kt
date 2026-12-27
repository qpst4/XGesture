package com.slideindex.app.overlay.ringlauncher

import android.app.Application
import com.slideindex.app.data.AppInfo
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.overlay.HoneycombRuntimeTarget
import com.slideindex.app.overlay.layout.FvRingLauncherSide
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FvRingLauncherSettings
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class RingLauncherOverlayViewTest {
    @Test
    fun longPressWithoutSavedSlots_releasesAutoSelectedApp() {
        val ring = FvRingLauncherSettings()
        val app = AppInfo("com.example.notes", "Notes", 'N', "notes")
        val target = HoneycombRuntimeTarget(
            QuickLauncherItem(QuickLauncherItemType.APP, app.packageName), app.label, null,
        )
        var launched: HoneycombRuntimeTarget? = null
        val view = RingLauncherOverlayView(
            context = RuntimeEnvironment.getApplication(),
            onLaunch = { item, _ -> launched = item },
            onClosed = {},
            onCircleCountChange = {},
        )
        val x = 20f
        val y = 500f
        view.configure(
            settings = AppSettings(),
            fvSettings = ring,
            fvLinkAppearanceAxes = false,
            fvLinkSlotAxes = true,
            targets = listOf(target),
            appsByPackage = mapOf(app.packageName to app),
            appRepository = null,
            side = FvRingLauncherSide.LEFT,
            anchorX = x,
            anchorY = y,
            externalTracking = true,
            layoutDensity = 1f,
            screenWidth = 1080f,
            initialHighlightSlot = 0,
        )

        // 模拟长按悬浮球后原地松手。编辑态会吞掉自动选中的首槽。
        view.beginSession(
            startingInEdit = shouldStartRingLauncherInEditMode(ring.configuredCount(), autoFillCandidateCount = 1),
            triggerHapticked = true,
        )
        view.onExternalMove(x, y)
        view.onExternalUp(x, y, cancelled = false)

        assertSame(target, launched)
    }
}

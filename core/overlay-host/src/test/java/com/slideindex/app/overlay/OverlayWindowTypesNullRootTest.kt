package com.slideindex.app.overlay

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageInfo
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class OverlayWindowTypesNullRootTest {

    class FakeService : AccessibilityService() {
        override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
        override fun onInterrupt() = Unit
    }

    private lateinit var service: FakeService

    @Before
    fun setUp() {
        OverlayWindowTypes.clearHideOverlayCacheForTest()
        service = Robolectric.buildService(FakeService::class.java).create().get()
        OverlayHostRuntime.accessibilityHostContext = { service }
    }

    @After
    fun tearDown() {
        OverlayHostRuntime.accessibilityHostContext = null
    }

    private fun window(
        packageName: String?,
        type: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
        focused: Boolean = false,
    ): AccessibilityWindowInfo {
        val info = AccessibilityWindowInfo.obtain()
        shadowOf(info).setType(type)
        shadowOf(info).setFocused(focused)
        if (packageName != null) {
            @Suppress("DEPRECATION")
            val root = AccessibilityNodeInfo.obtain()
            root.packageName = packageName
            shadowOf(info).setRoot(root)
        }
        return info
    }

    private fun hidesOverlays(vararg windows: AccessibilityWindowInfo): Boolean {
        shadowOf(service).setWindows(windows.toList())
        return OverlayWindowTypes.foregroundHidesApplicationOverlays(service)
    }

    @Test
    fun frontAppWindowWithoutRootIsProtected() {
        assertTrue(hidesOverlays(window(null, focused = true)))
    }

    @Test
    fun rootlessWindowBehindOwnWindowIsProtected() {
        assertTrue(hidesOverlays(window(service.packageName, focused = true), window(null)))
    }

    @Test
    fun rootlessNonApplicationWindowsAreIgnored() {
        assertFalse(
            hidesOverlays(
                window(null, type = AccessibilityWindowInfo.TYPE_INPUT_METHOD, focused = true),
                window(null, type = AccessibilityWindowInfo.TYPE_SYSTEM),
                window(null, type = AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY),
                window("com.example.normal"),
            ),
        )
    }

    @Test
    fun rootlessWindowBehindReadableAppIsIgnored() {
        assertFalse(hidesOverlays(window("com.example.normal", focused = true), window(null)))
    }

    @Test
    fun transientNullRootIsNotRemembered() {
        assertTrue(hidesOverlays(window(null, focused = true)))
        assertFalse(hidesOverlays(window("com.example.normal", focused = true)))
    }

    @Test
    fun protectedPictureInPictureWindowDoesNotOverrideForegroundApp() {
        val protectedPackage = "com.example.protected"
        shadowOf(service.packageManager).installPackage(PackageInfo().apply {
            packageName = protectedPackage
            requestedPermissions = arrayOf("android.permission.HIDE_OVERLAY_WINDOWS")
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        })
        assertTrue(hidesOverlays(window(protectedPackage, focused = true)))
        val pip = window(protectedPackage, focused = true)
        shadowOf(pip).setPictureInPicture(true)
        assertFalse(hidesOverlays(pip, window("com.example.normal")))
    }
}

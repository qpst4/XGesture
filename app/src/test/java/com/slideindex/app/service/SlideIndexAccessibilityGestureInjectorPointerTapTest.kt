package com.slideindex.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAccessibilityService

/**
 * dispatchPointerTap 的返回回调必须代表手势最终结果，不能再把 dispatchGesture() 的 accepted
 * 提前当成点击完成；否则松手单击并关闭会在系统丢弃注入事件时静默关窗。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SlideIndexAccessibilityGestureInjectorPointerTapTest {
    private lateinit var service: TestAccessibilityService
    private lateinit var shadow: ShadowAccessibilityService

    @Before
    fun setUp() {
        service = Robolectric.setupService(TestAccessibilityService::class.java)
        shadow = Shadows.shadowOf(service)
        shadow.setWindows(emptyList())
    }

    @Test
    fun accepted_isNotCompletedUntilSystemReportsCompletion() {
        val results = mutableListOf<Boolean>()

        SlideIndexAccessibilityGestureInjector.dispatchPointerTap(
            service = service,
            rawX = 100f,
            rawY = 200f,
            onFinished = { results += it },
        )

        assertTrue("dispatchGesture 返回 accepted 时还不能报告完成", results.isEmpty())
        val gesture = shadow.gesturesDispatched.single()
        val callback = requireNotNull(gesture.callback())

        callback.onCompleted(gesture.description())

        assertEquals(listOf(true), results)
    }

    @Test
    fun cancelled_isReportedAsFailure() {
        val results = mutableListOf<Boolean>()

        SlideIndexAccessibilityGestureInjector.dispatchPointerTap(
            service = service,
            rawX = 100f,
            rawY = 200f,
            onFinished = { results += it },
        )

        val gesture = shadow.gesturesDispatched.single()
        requireNotNull(gesture.callback()).onCancelled(gesture.description())

        assertEquals(listOf(false), results)
    }

    @Test
    fun rejected_isReportedAsFailureWithoutWaitingForTimeout() {
        shadow.setCanDispatchGestures(false)
        val results = mutableListOf<Boolean>()

        SlideIndexAccessibilityGestureInjector.dispatchPointerTap(
            service = service,
            rawX = 100f,
            rawY = 200f,
            onFinished = { results += it },
        )

        assertEquals(listOf(false), results)
        assertTrue(shadow.gesturesDispatched.isEmpty())
    }

    private class TestAccessibilityService : AccessibilityService() {
        override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

        override fun onInterrupt() = Unit
    }
}

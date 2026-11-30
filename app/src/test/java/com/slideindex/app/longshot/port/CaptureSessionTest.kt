package com.slideindex.app.longshot.port

/**
 * Portions derived from ScreenShot Dachshund
 * (https://github.com/aiya000/Android-ScreenShot-Dachshund), MIT License,
 * Copyright (c) 2026 aiya000. Trimmed and adapted for com.slideindex.app.
 */

import com.slideindex.app.longshot.port.capture.CaptureSession
import com.slideindex.app.longshot.port.capture.Command
import com.slideindex.app.longshot.port.capture.FinishReason
import com.slideindex.app.longshot.port.image.ArrayPixelRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSessionTest {

    private fun page(tone: Int): ArrayPixelRows =
        ArrayPixelRows(2, 20, IntArray(40) { index -> tone + index })

    @Test
    fun swipeMustFinishBeforeTheNextScreenshot() {
        val session = CaptureSession(maxPages = 4)
        assertEquals(Command.TakeScreenshot, session.start())

        val first = page(0)
        assertEquals(Command.Swipe, session.onScreenshot(first))
        assertEquals(Command.TakeScreenshot, session.onSwipeFinished(scrolled = true))

        val second = page(100)
        assertEquals(Command.Swipe, session.onScreenshot(second))
        assertEquals(2, session.pages.size)
    }

    @Test
    fun duplicatePageFinishesTheCapture() {
        val session = CaptureSession(maxPages = 4)
        session.start()
        val first = page(0)
        session.onScreenshot(first)
        session.onSwipeFinished(scrolled = true)

        val finish = session.onScreenshot(page(0)) as Command.Finish
        assertEquals(FinishReason.EndOfContent, finish.reason)
        assertEquals(1, finish.pages.size)
    }

    @Test
    fun stopIsDeferredUntilTheNextScreenshot() {
        val session = CaptureSession(maxPages = 4)
        session.start()
        session.onScreenshot(page(0))
        session.onSwipeFinished(scrolled = true)
        session.onStopRequested()

        val finish = session.onScreenshot(page(100)) as Command.Finish
        assertEquals(FinishReason.Stopped, finish.reason)
        assertEquals(2, finish.pages.size)
    }
}

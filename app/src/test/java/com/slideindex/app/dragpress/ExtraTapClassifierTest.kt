package com.slideindex.app.dragpress

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraTapClassifierTest {

    private fun classifier() = ExtraTapClassifier(maxDurationMs = 300L, maxDistancePx = 32f)

    @Test
    fun tapWithinLimitsFires() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertTrue(c.onUp(110f, 105f, 1_150L, pointerCount = 1))
    }

    @Test
    fun boundaryDurationAndDistanceStillFire() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertTrue(c.onUp(132f, 100f, 1_300L, pointerCount = 1))
    }

    @Test
    fun holdTooLongDoesNotFire() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertFalse(c.onUp(100f, 100f, 1_301L, pointerCount = 1))
    }

    @Test
    fun moveTooFarDoesNotFire() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertFalse(c.onUp(133f, 100f, 1_100L, pointerCount = 1))
    }

    @Test
    fun secondFingerCancelsTap() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        c.onPointerDown()
        assertFalse(c.onUp(100f, 100f, 1_100L, pointerCount = 1))
    }

    @Test
    fun primaryFingerLiftingFirstCancelsTap() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        c.onPointerUp()
        assertFalse(c.onUp(100f, 100f, 1_100L, pointerCount = 1))
    }

    @Test
    fun cancelDiscardsTap() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        c.cancel()
        assertFalse(c.onUp(100f, 100f, 1_100L, pointerCount = 1))
    }

    @Test
    fun oneTapFiresAtMostOnce() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertTrue(c.onUp(100f, 100f, 1_100L, pointerCount = 1))
        assertFalse(c.onUp(100f, 100f, 1_150L, pointerCount = 1))
    }

    @Test
    fun nextDownRearms() {
        val c = classifier()
        c.onDown(100f, 100f, 1_000L)
        assertTrue(c.onUp(100f, 100f, 1_100L, pointerCount = 1))
        c.onDown(200f, 200f, 2_000L)
        assertTrue(c.onUp(205f, 205f, 2_100L, pointerCount = 1))
    }
}

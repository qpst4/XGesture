package com.slideindex.app.clipboard.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardMonitorLogTriggerTest {

    @Test
    fun hiddenApiCallback_alwaysTriggers() {
        assertTrue(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(null, "com.slideindex.app"),
        )
    }

    @Test
    fun meizuCheckRulesMatch_triggers() {
        assertTrue(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "E ClipboardService: checkRulesMatch  match",
                "com.slideindex.app",
            ),
        )
    }

    @Test
    fun otherAppClipboardLog_triggers() {
        assertTrue(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "E ClipboardService: setPrimaryClip from com.tencent.mm",
                "com.slideindex.app",
            ),
        )
    }

    @Test
    fun otherAppDenial_doesNotTrigger() {
        // 拒绝访问不会改动剪贴板：把它当复制信号，抖音每进一个页面就会重弹一次旧预览。
        assertFalse(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "Denying clipboard access to top.coclyun.clipshare, application is not in focus",
                "com.slideindex.app",
            ),
        )
        assertFalse(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "E ClipboardService: Denying clipboard access to com.ss.android.ugc.aweme, " +
                    "application is not in focus nor is it a system service for user 0",
                "com.slideindex.app",
            ),
        )
    }

    @Test
    fun ownAppEcho_doesNotTrigger() {
        assertFalse(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "E ClipboardService: setPrimaryClip from com.slideindex.app",
                "com.slideindex.app",
            ),
        )
        assertFalse(
            ClipboardMonitorForegroundService.shouldTriggerClipboardRead(
                "Denying clipboard access to com.slideindex.app, application is not in focus",
                "com.slideindex.app",
            ),
        )
    }
}


package com.slideindex.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.service.SlideIndexAccessibilityService

/** Debug-only trigger for the long-screenshot flow; not part of the release build. */
class LongScreenshotDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val started = SlideIndexAccessibilityService.startLongScreenshot()
        Log.i("LongScreenshotDebug", "startLongScreenshot=$started")
    }
}

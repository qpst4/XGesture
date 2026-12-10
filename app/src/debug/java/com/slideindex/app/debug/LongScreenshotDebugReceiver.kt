package com.slideindex.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.slideindex.app.longshot.fv.FvLongShotEngine
import com.slideindex.app.service.SlideIndexAccessibilityService

/**
 * Debug-only trigger for the long-screenshot flow; not part of the release build.
 *
 * `DEBUG_LONG_SCREENSHOT` starts a capture, `DEBUG_LONG_SCREENSHOT_FINISH` is the same as
 * tapping 完成 on the capture bar and `DEBUG_LONG_SCREENSHOT_SAVE` saves the preview and
 * closes it. The extra actions exist because `adb shell input tap` cannot reliably hit a bar
 * that hides itself for every captured frame.
 */
class LongScreenshotDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FINISH -> {
                val handled = FvLongShotEngine.requestFinish()
                Log.i(TAG, "requestFinish=$handled")
            }

            ACTION_SAVE -> {
                val saved = FvLongShotEngine.requestSave()
                Log.i(TAG, "requestSave=$saved")
            }

            else -> {
                val started = SlideIndexAccessibilityService.startLongScreenshot()
                Log.i(TAG, "startLongScreenshot=$started")
            }
        }
    }

    private companion object {
        const val TAG = "LongScreenshotDebug"
        const val ACTION_FINISH = "com.slideindex.app.DEBUG_LONG_SCREENSHOT_FINISH"
        const val ACTION_SAVE = "com.slideindex.app.DEBUG_LONG_SCREENSHOT_SAVE"
    }
}

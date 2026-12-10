package com.slideindex.app.longshot.fv

/**
 * FV's three capture rhythms, ported from `MultiCapturePanel#J1()` / `#I1()` and the
 * "long screenshot" settings dialog.
 *
 * - [MANUAL]: one page per tap; the user scrolls the app themselves.
 * - [SEMI_AUTO]: a tap captures one page and then scrolls the app once, so the next tap
 *   captures the next screen.
 * - [FULL_AUTO]: capture, scroll, wait, capture again in a loop until the user taps stop
 *   (or taps anywhere outside the finish button), the page stops scrolling, or the total
 *   limit is reached. Requires accessibility; FV also disables it for a horizontal stitch.
 *
 * FV stores the two automatic modes in two independent preferences and treats a missing
 * "smart stitching" preference as "on while either automatic mode is on".
 */
enum class FvLongShotMode {
    MANUAL,
    SEMI_AUTO,
    FULL_AUTO,
    ;

    val isAutomatic: Boolean get() = this != MANUAL

    companion object {
        /**
         * Resolves the effective settings the way FV does:
         * - [FvLongShotPrefs.autoScroll] only counts when accessibility is available;
         * - [FvLongShotPrefs.autoCapture] is taken as stored (FV does not gate it here);
         * - smart stitching falls back to "on" when either automatic mode is on;
         * - a horizontal stitch forces every automatic behaviour off.
         */
        fun resolve(
            prefs: FvLongShotPrefs,
            accessibilityAvailable: Boolean,
            vertical: Boolean,
            smartStitchStored: Boolean?,
        ): Resolved {
            val semiAuto = prefs.autoScroll && accessibilityAvailable
            val fullAuto = prefs.autoCapture
            val smartStitch = smartStitchStored ?: (semiAuto || fullAuto)
            if (!vertical) {
                return Resolved(
                    mode = MANUAL,
                    semiAuto = false,
                    fullAuto = false,
                    smartStitch = false,
                    autoScrollIntervalMs = prefs.autoScrollIntervalMs,
                )
            }
            val mode = when {
                fullAuto -> FULL_AUTO
                semiAuto -> SEMI_AUTO
                else -> MANUAL
            }
            return Resolved(
                mode = mode,
                semiAuto = semiAuto,
                fullAuto = fullAuto,
                smartStitch = smartStitch,
                autoScrollIntervalMs = prefs.autoScrollIntervalMs,
            )
        }
    }

    /** What a capture session actually runs with, after [resolve]. */
    data class Resolved(
        val mode: FvLongShotMode,
        val semiAuto: Boolean,
        val fullAuto: Boolean,
        val smartStitch: Boolean,
        val autoScrollIntervalMs: Int,
    )
}

/**
 * The stored long-shot preferences, as FV names them. Keys are kept identical so a future
 * import of FV settings can be mapped one to one; this type only carries values.
 */
data class FvLongShotPrefs(
    val vertical: Boolean = true,
    val autoScroll: Boolean = false,
    val autoCapture: Boolean = false,
    val autoScrollIntervalMs: Int = 0,
    val highResolution: Boolean = true,
    val keepNotificationBar: Boolean = false,
) {
    companion object {
        /** FV preference keys; do not rename without a migration. */
        const val KEY_VERTICAL = "screenshot_splice_type"
        const val KEY_AUTO_SCROLL = "screenshot_auto_scroll"
        const val KEY_AUTO_CAPTURE = "screenshot_auto"
        const val KEY_AUTO_INTERVAL = "auto_scroll_interval"
        const val KEY_SMART_STITCH = "auto_stitch_screen_capture"
        const val KEY_MAX_RESOLUTION = "long_screen_capture_max_reso"
        const val KEY_KEEP_NOTIFICATION_BAR = "screen_capture_keep_noti_bar"

        /** The interval choices FV offers, in milliseconds; 0 means "default". */
        val INTERVAL_CHOICES_MS = intArrayOf(0, 200, 500, 1000, 2000, 3000, 5000)
    }
}

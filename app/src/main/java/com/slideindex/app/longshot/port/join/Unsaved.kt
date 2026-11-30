package com.slideindex.app.longshot.port.join

/**
 * Portions derived from ScreenShot Dachshund
 * (https://github.com/aiya000/Android-ScreenShot-Dachshund), MIT License,
 * Copyright (c) 2026 aiya000. Modified for com.slideindex.app.
 */

/**
 * Whether leaving the edit screen now would lose work: nothing has been saved yet
 * ([saved] is null), or the cuts changed since the last save. Moving an edge and moving
 * it back is no change.
 */
fun unsavedWork(saved: CutModel?, current: CutModel): Boolean = saved != current

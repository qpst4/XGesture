package com.slideindex.app.ui.viewmodel

import com.slideindex.app.nativeengine.NativeEnginePackEntry

data class NativeEnginePackRowState(
    val entry: NativeEnginePackEntry,
    val downloadBytes: Long,
    val installed: Boolean,
    val installedRevision: Int?,
    val installedDisplayVersion: String?,
    val updateAvailable: Boolean,
    val isSttModel: Boolean = false,
    val isActiveSttModel: Boolean = false,
)

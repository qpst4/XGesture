package com.slideindex.app.overlay

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.service.OverlayService
import com.slideindex.app.util.OverlaySuppression
import com.slideindex.app.util.OverlaySuppressionScope
import com.slideindex.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Syncs FV-style float ball visibility with accessibility service lifecycle and settings. */
class FloatBallController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settingsRepository: SettingsRepository
) {
    private var styleAssetMigrationDone = false

    companion object {
        private const val TAG = "FloatBallController"
    }

    fun apply(settings: AppSettings) {
        if (!PermissionHelper.isAccessibilityServiceEnabled(context)) {
            FloatBallOverlay.dismiss(destroyPickPanelShell = true)
            return
        }
        if (!styleAssetMigrationDone) {
            styleAssetMigrationDone = true
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                migrateReadableStyleAssets(settings)
            }
        }
        if (settings.serviceEnabled && settings.floatBallEnabled && !isFloatBallSuppressed(settings)) {
            FloatBallOverlay.showOrUpdate(
                context = context,
                settings = settings,
                onPositionPersisted = { xFraction, yFraction ->
                    scope.launch {
                        settingsRepository.setFloatBallPosition(xFraction, yFraction)
                    }
                },
                onActiveSidePersisted = { side ->
                    scope.launch(Dispatchers.IO) {
                        settingsRepository.setFloatBallActiveSide(side)
                    }
                }
            )
        } else {
            if (!FloatBallOverlay.isShowing) {
                return
            }
            if (FloatBallPickResultPanel.isShowing) {
                Log.i(TAG, "apply: suppress float ball without tearing down pick panel")
                FloatBallOverlay.hideChromeForEdgeRegionalPick()
            } else {
                FloatBallOverlay.dismiss()
            }
        }
    }

    fun onConfigurationChanged() {
        if (FloatBallOverlay.isShowing) {
            FloatBallLifecycle.relayoutForConfigurationChange()
        }
    }

    fun stop() {
        FloatBallOverlay.dismiss(destroyPickPanelShell = true)
    }

    private fun isFloatBallSuppressed(settings: AppSettings): Boolean =
        OverlaySuppression.shouldSuppress(
            settings = settings,
            context = context,
            foregroundPackage = OverlayService.foregroundPackage,
            scope = OverlaySuppressionScope.FLOAT_BALL
        )

    private suspend fun migrateReadableStyleAssets(settings: AppSettings) {
        when (settings.floatBallStyleType) {
            com.slideindex.app.settings.FloatBallStyleType.GIF -> {
                val uri = settings.floatBallGifUri
                if (uri.startsWith("content://") && FloatBallStyleAssetStore.canRead(context, uri)) {
                    FloatBallStyleAssetStore.importGif(context, uri.toUri())?.let {
                        settingsRepository.setFloatBallGifUri(it)
                    }
                }
            }
            com.slideindex.app.settings.FloatBallStyleType.CUSTOM_IMAGE -> {
                val uri = settings.floatBallCustomImageUri
                if (uri.isNotBlank() && FloatBallStyleAssetStore.canRead(context, uri)) {
                    var stored = uri
                    if (uri.startsWith("content://")) {
                        FloatBallStyleAssetStore.importCustomImage(context, uri.toUri())?.let {
                            stored = it
                            settingsRepository.setFloatBallCustomImageUri(it)
                        }
                    }
                    // 宽高比缺失就补：老版本只存 URI（而且多半已经是本地 file://，不会再走上面的导入），
                    // 没有比例时「不处理」只能退化成正方形 + 留透明边，等于没开。
                    if (settings.floatBallCustomImageAspect <= 0f) {
                        FloatBallStyleAssetStore.readAspect(context, stored.toUri())?.let {
                            settingsRepository.setFloatBallCustomImageAspect(it)
                        }
                    }
                }
            }
            com.slideindex.app.settings.FloatBallStyleType.SLIDESHOW -> {
                val uris = settings.floatBallSlideshowUris
                if (uris.isNotEmpty() && uris.all { it.startsWith("content://") }) {
                    val imported = FloatBallStyleAssetStore.importSlideshow(
                        context,
                        uris.map { it.toUri() }
                    )
                    if (imported.isNotEmpty()) {
                        settingsRepository.setFloatBallSlideshowUris(imported)
                    }
                }
            }
            else -> Unit
        }
    }
}

package com.slideindex.app.di

import com.slideindex.app.ocr.OcrInstalledModelIntegrity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Singleton
class OcrInstalledModelStartupVerifier @Inject constructor(
    private val installIntegrity: OcrInstalledModelIntegrity,
    private val ocrStartupSmokeVerifier: OcrStartupSmokeVerifier,
    private val applicationScope: CoroutineScope
) {
    fun start(onComplete: (() -> Unit)? = null) {
        applicationScope.launch {
            try {
                runCatching { installIntegrity.repairInstalledModels() }
                ocrStartupSmokeVerifier.runAndAwait()
            } finally {
                onComplete?.invoke()
            }
        }
    }
}

package com.slideindex.app.nativeengine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

@Singleton
class NativeEnginePackDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalogProvider: NativeEnginePackCatalogProvider,
    private val coordinator: NativeEnginePackCoordinator,
    private val migrationNoticeStore: NativeEnginePackMigrationNoticeStore,
) {
    private val httpDownloader = NativeEnginePackHttpDownloader()
    private val _migrationGeneration = MutableStateFlow(0L)
    val migrationGeneration = _migrationGeneration.asStateFlow()

    fun isDownloading(packId: String): Boolean =
        NativeEnginePackDownloadController.activePackId == packId

    /**
     * 若引擎包未安装则下载并加载；已安装则仅确保 native 库可用。
     * [onState] 用于串联下载（不写入 [NativeEnginePackDownloadController]）。
     */
    suspend fun ensurePackDownloaded(
        packId: String,
        wifiOnly: Boolean,
        onState: (NativeEnginePackDownloadState) -> Unit = ::emitState,
    ): Boolean = withContext(Dispatchers.IO) {
        if (coordinator.isPackInstalled(packId)) {
            return@withContext coordinator.ensurePackReady(packId)
        }
        when (val result = runDownload(packId, wifiOnly, onState)) {
            is DownloadRunResult.Success -> coordinator.ensurePackReady(packId)
            is DownloadRunResult.Failed -> false
        }
    }

    suspend fun executeDownload(packId: String, wifiOnly: Boolean) = withContext(Dispatchers.IO) {
        try {
            when (val result = runDownload(packId, wifiOnly, ::emitState)) {
                is DownloadRunResult.Success -> emitState(result.state)
                is DownloadRunResult.Failed -> emitState(
                    NativeEnginePackDownloadState(
                        packId = packId,
                        phase = NativeEnginePackDownloadPhase.FAILED,
                        errorMessage = result.message,
                    ),
                )
            }
        } catch (cancelled: CancellationException) {
            emitState(
                NativeEnginePackDownloadState(
                    packId = packId,
                    phase = NativeEnginePackDownloadPhase.CANCELLED,
                ),
            )
            throw cancelled
        } catch (error: Throwable) {
            emitState(
                NativeEnginePackDownloadState(
                    packId = packId,
                    phase = NativeEnginePackDownloadPhase.FAILED,
                    errorMessage = error.message ?: error.javaClass.simpleName,
                ),
            )
        }
    }

    suspend fun deletePack(packId: String) = coordinator.deletePack(packId)

    /** 只修补已有安装，遵循用户的网络设置。失败时保留原包，允许手动重试。 */
    internal suspend fun upgradeInstalled(packId: String, wifiOnly: Boolean) = withContext(Dispatchers.IO) {
        if (!coordinator.isPackUpdateAvailable(packId)) return@withContext
        try {
            runDownload(packId, wifiOnly, {}, automatic = true)
            _migrationGeneration.value++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("NativeEnginePack", "Upgrade deferred: $packId", error)
        }
    }

    private sealed interface DownloadRunResult {
        data class Success(val state: NativeEnginePackDownloadState) : DownloadRunResult
        data class Failed(val message: String) : DownloadRunResult
    }

    private suspend fun runDownload(
        packId: String,
        wifiOnly: Boolean,
        onState: (NativeEnginePackDownloadState) -> Unit,
        automatic: Boolean = false,
    ): DownloadRunResult {
        if (catalogProvider.allPacks().none { it.id == packId }) return DownloadRunResult.Failed("pack_not_found")
        fun state(phase: NativeEnginePackDownloadPhase, done: Long, total: Long) =
            NativeEnginePackDownloadState(packId, phase, done, total.takeIf { it > 0 })
        val bytes = coordinator.installer.installMissing(
            packId, automatic,
            fetch = { part, file, offset, total ->
                check(!wifiOnly || isOnWifi()) { "wifi_required" }
                onState(state(NativeEnginePackDownloadPhase.DOWNLOADING, offset, total))
                httpDownloader.downloadFileWithFallback(
                    (listOf(part.url) + part.mirrorUrls).distinct(), file,
                ) { downloaded ->
                    onState(state(NativeEnginePackDownloadPhase.DOWNLOADING, offset + downloaded, total))
                }
                onState(state(NativeEnginePackDownloadPhase.VERIFYING, offset + file.length(), total))
            },
            extracting = { total -> onState(state(NativeEnginePackDownloadPhase.EXTRACTING, total, total)) },
        )
        if (packId == NativeEnginePackIds.OCR && coordinator.isPackInstalled(packId)) {
            migrationNoticeStore.clearMigrationState(packId)
        }
        return DownloadRunResult.Success(state(NativeEnginePackDownloadPhase.READY, bytes, bytes))
    }

    private fun emitState(state: NativeEnginePackDownloadState) {
        NativeEnginePackDownloadController.update(state)
    }

    private fun isOnWifi(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}

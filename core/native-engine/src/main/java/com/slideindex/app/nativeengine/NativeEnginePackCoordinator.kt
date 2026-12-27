package com.slideindex.app.nativeengine

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class NativeEnginePackCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalogProvider: NativeEnginePackCatalogProvider,
    private val repository: NativeEnginePackRepository,
    private val migrationNoticeStore: NativeEnginePackMigrationNoticeStore,
) {
    private companion object {
        private const val TAG = "NativeEnginePack"
    }

    internal val installer by lazy {
        val assets = NativeEngineBundledAssetProvisioner(context)
        NativeEnginePackInstaller(catalogProvider.catalog, repository, assets::contains, assets::copyTo)
    }

    fun isPackInstalled(packId: String): Boolean =
        catalogProvider.findPack(packId) != null && installer.ready(packId)

    fun requiredDownloadBytes(packId: String): Long = installer.downloadBytes(packId)

    /** 已安装展示整组压缩大小，待安装只计算仍需联网的部分。 */
    fun packSizeBytes(packId: String): Long = if (isPackInstalled(packId)) {
        installer.parts(packId).sumOf { it.sizeBytes }
    } else {
        installer.downloadBytes(packId)
    }

    fun assetFile(packId: String, relativePath: String): File? {
        if (!isPackInstalled(packId)) return null
        val file = repository.assetFile(packId, relativePath)
        return file.takeIf { it.exists() }
    }

    fun assetDirectory(packId: String, relativeDir: String): File? {
        if (!isPackInstalled(packId)) return null
        val dir = repository.assetFile(packId, relativeDir)
        return dir.takeIf { it.isDirectory }
    }

    suspend fun ensurePackReady(packId: String): Boolean = withContext(Dispatchers.IO) {
        if (catalogProvider.findPack(packId) == null) return@withContext false
        repository.withStorageLock {
            runCatching {
                installer.provision(packId, explicit = false)
                if (!installer.ready(packId)) return@withStorageLock false
                for (part in installer.parts(packId)) {
                    if (part.libraries.isEmpty()) continue
                    NativeEnginePackLoader.loadLibraries(
                        repository.nativeLibDir(part.id), part.libraries, part.packRevision,
                    )
                }
                true
            }.onFailure { error ->
                Log.e(TAG, "loadLibraries failed packId=$packId", error)
            }.getOrDefault(false)
        }
    }

    suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        repository.withDownloadLock {
            repository.withStorageLock { installer.delete(packId) }
            migrationNoticeStore.clearMigrationState(packId)
        }
        if (packId == NativeEnginePackIds.OCR) NativeEngineRuntime.onOcrEnginePackInvalidated?.invoke()
    }

    /** 用户是否主动删过这个包；为 true 时自动 provision 会跳过。 */
    fun isUserRemoved(packId: String): Boolean = repository.isUserRemoved(packId)

    fun installedAt(packId: String): Long? = repository.readManifest(packId)?.installedAtEpochMs

    fun installedPackRevision(packId: String): Int? =
        repository.readManifest(packId)?.packRevision

    fun installedDisplayVersion(packId: String): String? =
        repository.readManifest(packId)?.displayVersion

    fun isPackUpdateAvailable(packId: String): Boolean =
        repository.isInstalled(packId) && !isUserRemoved(packId) && !isPackInstalled(packId)

    fun packVersionState(packId: String): NativeEnginePackVersionState? {
        val entry = catalogProvider.findPack(packId) ?: return null
        return NativeEnginePackVersionState(
            installedRevision = installedPackRevision(packId),
            installedDisplayVersion = installedDisplayVersion(packId),
            latestRevision = entry.packRevision,
            latestDisplayVersion = entry.displayVersion,
            updateAvailable = isPackUpdateAvailable(packId),
        )
    }

    /** Full 优先从 APK 补齐依赖。Lite 保留原包直到新包校验通过。 */
    suspend fun upgradePackIfOutdated(packId: String): NativeEnginePackUpgradeResult =
        withContext(Dispatchers.IO) {
            val entry = catalogProvider.findPack(packId) ?: return@withContext NativeEnginePackUpgradeResult.UpToDate
            if (isUserRemoved(packId)) return@withContext NativeEnginePackUpgradeResult.UpToDate
            val previous = installedPackRevision(packId)
            val outdated = isPackUpdateAvailable(packId)
            val pending = migrationNoticeStore.hasPendingUpgrade(packId, entry.packRevision)
            if (outdated) migrationNoticeStore.setPendingUpgrade(packId, entry.packRevision)
            repository.withStorageLock { installer.provision(packId, explicit = false) }
            val ready = isPackInstalled(packId)
            if (ready) migrationNoticeStore.clearPendingUpgrade(packId)
            when {
                ready && (outdated || pending) ->
                    NativeEnginePackUpgradeResult.Upgraded(entry.displayVersion, previous)
                !ready && (outdated || pending) ->
                    NativeEnginePackUpgradeResult.UpgradeFailed(entry.displayVersion, entry.packRevision)
                ready && previous == null -> NativeEnginePackUpgradeResult.FreshlyProvisioned
                else -> NativeEnginePackUpgradeResult.UpToDate
            }
        }
}

internal object NativeEnginePackExtractor {
    /** 纯文件实现（便于单测）：按 ABI 分流解压，最后把 native 库置为只读。 */
    internal fun extractZip(
        zipFile: File,
        libTarget: File,
        assetsTarget: File,
        packId: String? = null,
    ) {
        libTarget.mkdirs()
        assetsTarget.mkdirs()
        if (isBzip2Tar(zipFile)) {
            extractTarBzip2(zipFile, libTarget, assetsTarget, packId)
            libTarget.listFiles()?.forEach { file ->
                if (file.isFile) NativeEnginePackLoader.sealReadOnly(file)
            }
            return
        }

        ZipFile(zipFile).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                if (entry.isDirectory) return@forEach
                val normalized = entry.name.replace('\\', '/').trimStart('/')
                val target = when {
                    normalized.startsWith("lib/$ABI/") ->
                        File(libTarget, normalized.removePrefix("lib/$ABI/"))
                    normalized.startsWith("$ABI/") ->
                        File(libTarget, normalized.removePrefix("$ABI/"))
                    normalized.startsWith("assets/") ->
                        File(assetsTarget, normalized.removePrefix("assets/"))
                    normalized.endsWith(".so") ->
                        File(libTarget, File(normalized).name)
                    else ->
                        File(assetsTarget, normalized)
                }
                target.parentFile?.mkdirs()
                // 老版本解压出来的库已被置为只读，覆盖之前先放开写权限。
                if (target.isFile && !target.canWrite()) target.setWritable(true)
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }

        // 解压即置只读：Android 17 起 System.load() 会拒绝加载可写文件
        // （判据见 NativeEnginePackLoader.sealReadOnly）。
        libTarget.listFiles()?.forEach { file ->
            if (file.isFile) NativeEnginePackLoader.sealReadOnly(file)
        }
    }

    private fun isBzip2Tar(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val magic = ByteArray(3)
            input.read(magic) == 3 && magic[0] == 'B'.code.toByte() &&
                magic[1] == 'Z'.code.toByte() && magic[2] == 'h'.code.toByte()
        }
    }.getOrDefault(false)

    private fun extractTarBzip2(
        archive: File,
        libTarget: File,
        assetsTarget: File,
        packId: String?,
    ) {
        BZip2CompressorInputStream(archive.inputStream().buffered()).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val normalized = entry.name.replace('\\', '/').trimStart('/')
                    val baseName = normalized.substringAfterLast('/')
                    val target: File? = when (packId) {
                        NativeEnginePackIds.STT_MODEL -> when (baseName) {
                            "model.int8.onnx" -> File(assetsTarget, "stt/model.int8.onnx")
                            "tokens.txt" -> File(assetsTarget, "stt/tokens.txt")
                            else -> null
                        }
                        NativeEnginePackIds.STT_MODEL_SENSEVOICE -> when (baseName) {
                            "model.int8.onnx" -> File(assetsTarget, "stt-sensevoice/model.int8.onnx")
                            "tokens.txt" -> File(assetsTarget, "stt-sensevoice/tokens.txt")
                            else -> null
                        }
                        else -> when {
                            normalized.startsWith("lib/$ABI/") ->
                                File(libTarget, normalized.removePrefix("lib/$ABI/"))
                            normalized.startsWith("$ABI/") ->
                                File(libTarget, normalized.removePrefix("$ABI/"))
                            normalized.startsWith("assets/") ->
                                File(assetsTarget, normalized.removePrefix("assets/"))
                            normalized.endsWith(".so") ->
                                File(libTarget, baseName)
                            else -> File(assetsTarget, normalized)
                        }
                    }
                    if (target == null) continue
                    target.parentFile?.mkdirs()
                    if (target.isFile && !target.canWrite()) target.setWritable(true)
                    target.outputStream().use { output -> tar.copyTo(output) }
                }
            }
        }
    }

    private const val ABI = "arm64-v8a"
}

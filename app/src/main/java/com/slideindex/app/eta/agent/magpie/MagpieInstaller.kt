package com.slideindex.app.eta.agent.magpie

import android.content.Context
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

internal enum class MagpieInstallStage {
    CHECKING,
    RESOLVING,
    DOWNLOADING,
    ACTIVATING,
    VERIFYING,
    COMPLETE,
}

internal data class MagpieInstallProgress(
    val stage: MagpieInstallStage,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val version: String? = null,
)

internal sealed interface MagpieInstallResult {
    data object EnvironmentNotReady : MagpieInstallResult
    data class UnsupportedAbi(val abi: String) : MagpieInstallResult
    data class InsufficientSpace(val requiredBytes: Long, val availableBytes: Long) : MagpieInstallResult
    data class Installed(val version: String) : MagpieInstallResult
    data class Failed(val stage: MagpieInstallStage) : MagpieInstallResult
}

internal data class MagpieInstallStatus(
    val installed: Boolean,
    val version: String? = null,
)

/** 下载、校验并原子安装 Magpie 官方 Android ARM64 二进制。 */
internal class MagpieInstaller(
    private val context: Context,
    private val artifactDownloader: MagpieArtifactDownloader = MagpieArtifactDownloader(),
    private val releaseFetcher: suspend () -> Result<MagpieReleaseInfo> = { MagpieReleaseResolver.fetchLatest() },
) {
    fun status(): MagpieInstallStatus = readInstallStatus(context)

    suspend fun installOrUpdate(
        onProgress: suspend (MagpieInstallProgress) -> Unit = {},
    ): MagpieInstallResult {
        installMutex.lock()
        return try {
            installLocked(onProgress)
        } finally {
            installMutex.unlock()
        }
    }

    suspend fun uninstall(): Boolean {
        installMutex.lock()
        return try {
            withContext(Dispatchers.IO) {
                MagpieStorage.clearPid(context)
                val runtimeRemoved = MagpieStorage.runtimeDir(context).deleteRecursively()
                MagpieStorage.markerFile(context).delete()
                MagpieStorage.logFile(context).delete()
                runtimeRemoved
            }
        } finally {
            installMutex.unlock()
        }
    }

    private suspend fun installLocked(
        onProgress: suspend (MagpieInstallProgress) -> Unit,
    ): MagpieInstallResult = withContext(Dispatchers.IO) {
        onProgress(MagpieInstallProgress(MagpieInstallStage.CHECKING))
        val abis = Build.SUPPORTED_ABIS.toList()
        if (REQUIRED_ABI !in abis) {
            return@withContext MagpieInstallResult.UnsupportedAbi(abis.firstOrNull().orEmpty())
        }
        val availableBytes = context.filesDir.usableSpace
        if (availableBytes < MIN_AVAILABLE_BYTES) {
            return@withContext MagpieInstallResult.InsufficientSpace(
                requiredBytes = MIN_AVAILABLE_BYTES,
                availableBytes = availableBytes,
            )
        }

        coroutineContext.ensureActive()
        onProgress(MagpieInstallProgress(MagpieInstallStage.RESOLVING))
        val release = releaseFetcher().getOrElse {
            return@withContext MagpieInstallResult.Failed(MagpieInstallStage.RESOLVING)
        }

        coroutineContext.ensureActive()
        val downloadTarget = File(MagpieStorage.artifactDir(context), release.artifact.fileName)
        onProgress(
            MagpieInstallProgress(
                stage = MagpieInstallStage.DOWNLOADING,
                totalBytes = release.artifact.sizeBytes,
                version = release.version,
            ),
        )
        val downloaded = try {
            artifactDownloader.download(release.artifact, downloadTarget) { downloadedBytes, totalBytes ->
                onProgress(
                    MagpieInstallProgress(
                        stage = MagpieInstallStage.DOWNLOADING,
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        version = release.version,
                    ),
                )
            }
        } catch (cancelled: CancellationException) {
            downloadTarget.delete()
            throw cancelled
        }
        if (!downloaded) {
            downloadTarget.delete()
            return@withContext MagpieInstallResult.Failed(MagpieInstallStage.DOWNLOADING)
        }

        try {
            coroutineContext.ensureActive()
            onProgress(MagpieInstallProgress(MagpieInstallStage.ACTIVATING, version = release.version))
            if (!activateBinary(downloadTarget)) {
                return@withContext MagpieInstallResult.Failed(MagpieInstallStage.ACTIVATING)
            }

            coroutineContext.ensureActive()
            onProgress(MagpieInstallProgress(MagpieInstallStage.VERIFYING, version = release.version))
            if (!verifyAndMark(release.version)) {
                rollbackBinary()
                return@withContext MagpieInstallResult.Failed(MagpieInstallStage.VERIFYING)
            }

            MagpieStorage.previousDir(context).deleteRecursively()
            onProgress(MagpieInstallProgress(MagpieInstallStage.COMPLETE, version = release.version))
            MagpieInstallResult.Installed(release.version)
        } finally {
            downloadTarget.delete()
        }
    }

    private fun activateBinary(downloadedFile: File): Boolean = try {
        val currentDir = MagpieStorage.currentDir(context)
        val installingDir = MagpieStorage.installingDir(context)
        val previousDir = MagpieStorage.previousDir(context)
        installingDir.deleteRecursively()
        previousDir.deleteRecursively()
        check(installingDir.mkdirs())
        val targetBin = File(installingDir, "magpie")
        downloadedFile.copyTo(targetBin, overwrite = true)
        check(targetBin.setExecutable(true, false))
        if (currentDir.exists()) {
            check(currentDir.renameTo(previousDir))
        }
        if (!installingDir.renameTo(currentDir)) {
            if (previousDir.exists()) previousDir.renameTo(currentDir)
            error("rename_failed")
        }
        true
    } catch (_: Throwable) {
        false
    }

    private suspend fun verifyAndMark(version: String): Boolean {
        val binary = MagpieStorage.binaryFile(context)
        if (!binary.isFile) return false
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val builder = MagpieStorage.processBuilder(
                    context = context,
                    binary = binary,
                    arguments = listOf("--version"),
                    webKey = null,
                )
                    .redirectErrorStream(true)
                val process = builder.start()
                val finished = process.waitFor(20, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    return@runCatching false
                }
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.exitValue() == 0 && output.contains("magpie")
            }.getOrDefault(false)
        }
        if (!result) return false
        return runCatching {
            val marker = MagpieStorage.markerFile(context).apply { parentFile?.mkdirs() }
            marker.writeText("profile=$MAGPIE_PROFILE\nversion=${version.trim()}\n")
            true
        }.getOrDefault(false)
    }

    private fun rollbackBinary() {
        runCatching {
            val currentDir = MagpieStorage.currentDir(context)
            val previousDir = MagpieStorage.previousDir(context)
            currentDir.deleteRecursively()
            if (previousDir.exists()) previousDir.renameTo(currentDir)
        }
    }

    companion object {
        const val REQUIRED_ABI = "arm64-v8a"
        const val MAGPIE_PROFILE = "android-native-v1"
        const val GATEWAY_HOST = "127.0.0.1"
        const val GATEWAY_PORT = 3425
        const val WEB_PORT = 3430
        private const val MIN_AVAILABLE_BYTES = 250L * 1024L * 1024L
        private val installMutex = Mutex()

        internal fun readInstallStatus(context: Context): MagpieInstallStatus {
            val marker = MagpieStorage.markerFile(context)
            val binary = MagpieStorage.binaryFile(context)
            if (!marker.isFile || !binary.isFile) {
                return MagpieInstallStatus(installed = false)
            }
            return runCatching {
                var revisionOk = false
                var version: String? = null
                marker.useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.trim()
                        if (line == "profile=$MAGPIE_PROFILE") {
                            revisionOk = true
                        } else if (line.startsWith("version=")) {
                            version = line.removePrefix("version=").trim().takeIf { it.isNotBlank() }
                        }
                    }
                }
                MagpieInstallStatus(installed = revisionOk, version = if (revisionOk) version else null)
            }.getOrDefault(MagpieInstallStatus(installed = false))
        }
    }
}

internal class MagpieArtifactDownloader(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    suspend fun download(
        artifact: MagpieArtifact,
        target: File,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Boolean {
        target.parentFile?.mkdirs()
        if (verify(artifact, target)) return true
        val candidates = (listOf(artifact.url) + artifact.fallbackUrls).distinct()
        for (url in candidates) {
            target.delete()
            if (downloadOnce(artifact, target, url, onProgress)) return true
        }
        target.delete()
        return false
    }

    private suspend fun downloadOnce(
        artifact: MagpieArtifact,
        target: File,
        url: String,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Boolean {
        val request = Request.Builder().url(url).get().build()
        val valid = try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val declaredLength = response.body.contentLength().takeIf { it > 0 }
                val expected = artifact.sizeBytes.takeIf { it > 0 } ?: declaredLength
                if (expected != null && (expected < MIN_ARTIFACT_BYTES || expected > MAX_ARTIFACT_BYTES)) {
                    return@use false
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var bytesRead = 0L
                var lastReported = 0L
                var tooLarge = false
                onProgress(0L, expected ?: 0L)
                target.outputStream().buffered().use { output ->
                    response.body.byteStream().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytesRead += count.toLong()
                            if (bytesRead > MAX_ARTIFACT_BYTES) {
                                tooLarge = true
                                break
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            if (bytesRead - lastReported >= PROGRESS_INTERVAL_BYTES) {
                                lastReported = bytesRead
                                onProgress(bytesRead, expected ?: 0L)
                            }
                        }
                    }
                }
                if (tooLarge) return@use false
                if (bytesRead < MIN_ARTIFACT_BYTES) return@use false
                if (expected != null && bytesRead != expected) return@use false
                val actualSha256 = digest.digest().toHexString()
                if (actualSha256 != artifact.sha256) return@use false
                onProgress(bytesRead, expected ?: bytesRead)
                true
            }
        } catch (cancelled: CancellationException) {
            target.delete()
            throw cancelled
        } catch (_: Throwable) {
            false
        }
        if (!valid) target.delete()
        return valid
    }

    fun verify(artifact: MagpieArtifact, file: File): Boolean {
        if (!file.isFile) return false
        if (artifact.sizeBytes > 0L && file.length() != artifact.sizeBytes) return false
        if (file.length() < MIN_ARTIFACT_BYTES) return false
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            digest.digest().toHexString() == artifact.sha256
        }.getOrDefault(false)
    }

    companion object {
        private const val PROGRESS_INTERVAL_BYTES = 256L * 1024L
        private const val MIN_ARTIFACT_BYTES = 10L * 1024L * 1024L
        private const val MAX_ARTIFACT_BYTES = 300L * 1024L * 1024L

        fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.MINUTES)
                .build()
    }
}

private fun ByteArray.toHexString(): String =
    joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

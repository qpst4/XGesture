package com.slideindex.app.nativeengine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.OverlappingFileLockException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NativeEnginePackInstallManifest(
    val packId: String,
    val catalogVersion: Int,
    val packRevision: Int = 1,
    val displayVersion: String? = null,
    val installedAtEpochMs: Long,
    val sizeBytes: Long,
)

@Singleton
class NativeEnginePackRepository internal constructor(private val root: File) {
    @Inject constructor(@ApplicationContext context: Context) : this(File(context.filesDir, "native-engine-packs"))

    private val storageMutex = Mutex()
    private val downloadMutex = Mutex()

    // 下载服务与 UI/推理不在同一个进程。下载串行去重，传输期间不持有安装锁。
    internal suspend fun <T> withStorageLock(block: () -> T): T =
        storageMutex.withLock {
            withFileLock(".install.lock") {
                // 上一次若在两次重命名之间退出，先取回旧安装，再决定是否升级。
                root.listFiles { file -> file.isDirectory && file.name.endsWith(".previous") }?.forEach { old ->
                    val id = old.name.removeSuffix(".previous")
                    val dest = packRoot(id)
                    if (dest.exists() || isUserRemoved(id)) removeDirectory(old)
                    else check(old.renameTo(dest)) { "pack_recovery_failed:$id" }
                }
                block()
            }
        }

    internal suspend fun <T> withDownloadLock(block: suspend () -> T): T =
        downloadMutex.withLock { withFileLock(".download.lock", block) }

    private suspend fun <T> withFileLock(name: String, block: suspend () -> T): T {
        root.mkdirs()
        RandomAccessFile(File(root, name), "rw").use { file ->
            while (true) {
                val lock = try {
                    file.channel.tryLock()
                } catch (_: OverlappingFileLockException) {
                    null
                }
                if (lock != null) return lock.use { block() }
                delay(40)
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun packsRoot(): File = root

    fun packRoot(packId: String): File = File(packsRoot(), packId)

    fun manifestFile(packId: String): File = File(packRoot(packId), "manifest.json")

    fun nativeLibDir(packId: String): File = File(packRoot(packId), "lib/$ABI")

    fun assetsRoot(packId: String): File = File(packRoot(packId), "assets")

    fun assetFile(packId: String, relativePath: String): File = File(assetsRoot(packId), relativePath)

    fun downloadZipFile(packId: String): File = File(packsRoot(), "$packId.download.zip")

    /**
     * 「用户主动删除过这个引擎包」标记。
     *
     * 用户删包 = 明确要省掉它，所以 bundled 资产（full 包内置）**不能**下次用到功能时又
     * 自动解压装回来。标记放在 packsRoot 下（不在 packRoot 里），删包不会连带删掉它；
     * 只有用户在设置里显式安装（走下载器）才会清除。跨进程也一致（纯文件判断）。
     */
    fun userRemovedMarkerFile(packId: String): File = File(packsRoot(), "$packId.user-removed")

    fun isUserRemoved(packId: String): Boolean = userRemovedMarkerFile(packId).isFile

    fun markUserRemoved(packId: String) {
        packsRoot().mkdirs()
        runCatching { userRemovedMarkerFile(packId).writeText("1") }
    }

    fun clearUserRemoved(packId: String) {
        runCatching { userRemovedMarkerFile(packId).delete() }
    }

    fun isInstalled(packId: String): Boolean {
        val manifest = readManifest(packId) ?: return false
        val libDir = nativeLibDir(packId)
        val hasLibrary = libDir.isDirectory &&
            libDir.listFiles()?.any { it.isFile && it.name.endsWith(".so") } == true
        val hasAssetFiles = assetsRoot(packId)
            .listFiles()
            ?.any { it.isFile || it.isDirectory } == true
        return (hasLibrary || hasAssetFiles) && manifest.packId == packId
    }

    fun readManifest(packId: String): NativeEnginePackInstallManifest? {
        val file = manifestFile(packId)
        if (!file.isFile) return null
        return runCatching {
            json.decodeFromString<NativeEnginePackInstallManifest>(file.readText())
        }.getOrNull()
    }

    fun writeManifest(manifest: NativeEnginePackInstallManifest, file: File = manifestFile(manifest.packId)) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(NativeEnginePackInstallManifest.serializer(), manifest))
    }

    fun deletePack(packId: String) {
        removeDirectory(packRoot(packId))
        removeDirectory(packRoot("$packId.previous"))
        removeDirectory(packRoot("$packId.installing"))
        downloadZipFile(packId).delete()
    }

    // Windows 单测环境下只读文件须先解除只读；Android 不修改已加载库的权限。
    internal fun removeDirectory(dir: File) {
        if (!dir.exists()) return
        if (File.separatorChar == '\\') dir.walkBottomUp().filter { it.isFile }.forEach { it.setWritable(true) }
        check(dir.deleteRecursively()) { "pack_cleanup_failed:" + dir.name }
    }

    private companion object {
        private const val ABI = "arm64-v8a"
    }
}

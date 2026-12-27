package com.slideindex.app.nativeengine

import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 按物理包记录版本。只有依赖和自身全部就绪，上层才把该引擎视为可用。 */
internal class NativeEnginePackInstaller(
    private val catalog: NativeEnginePackCatalog,
    private val repository: NativeEnginePackRepository,
    private val bundled: (String) -> Boolean,
    private val copyBundled: (String, File) -> Unit,
) {
    fun parts(id: String) = catalog.components(id)

    fun current(entry: NativeEnginePackEntry): Boolean {
        val manifest = repository.readManifest(entry.id) ?: return false
        return manifest.packId == entry.id && manifest.catalogVersion == catalog.version &&
            manifest.packRevision == entry.packRevision && validFiles(repository.packRoot(entry.id), entry)
    }

    private fun validFiles(root: File, entry: NativeEnginePackEntry): Boolean {
        fun valid(path: String) = File(root, path).let { it.isFile && it.length() > 0 }
        return entry.libraries.all { valid("lib/arm64-v8a/$it") } &&
            entry.assetPaths.all { valid("assets/$it") }
    }

    fun ready(id: String) = !repository.isUserRemoved(id) && parts(id).all(::current)

    fun missing(id: String) = parts(id).filterNot(::current)

    fun downloadBytes(id: String) = missing(id).filterNot { bundled(it.id) }.sumOf { it.sizeBytes }

    /** 调用方持有安装锁。不为从未安装的语音功能单独解压公共包。 */
    fun provision(id: String, explicit: Boolean) {
        if (!explicit && repository.isUserRemoved(id)) return
        if (!explicit && !bundled(id) && !repository.isInstalled(id)) return
        for (entry in missing(id)) {
            if (!bundled(entry.id)) continue
            val archive = File(repository.packsRoot(), "${entry.id}.bundled.zip")
            try {
                copyBundled(entry.id, archive)
                install(entry, archive)
            } finally {
                archive.delete()
            }
        }
    }

    /** 前台下载和启动迁移共用这条路径，锁内重新检查，避免并发重复下载公共包。 */
    suspend fun installMissing(
        id: String,
        automatic: Boolean,
        fetch: suspend (NativeEnginePackEntry, File, Long, Long) -> Unit,
        extracting: (Long) -> Unit,
    ): Long = repository.withDownloadLock {
        if (automatic && (repository.isUserRemoved(id) || !repository.isInstalled(id))) {
            return@withDownloadLock 0L
        }
        val plan = repository.withStorageLock {
            provision(id, explicit = !automatic)
            missing(id)
        }
        val total = plan.sumOf { it.sizeBytes }
        var completed = 0L
        try {
            // 先校验所有下载，再替换旧文件。失败/取消不能破坏已安装的模型。
            for (part in plan) {
                val file = repository.downloadZipFile(part.id)
                file.delete()
                fetch(part, file, completed, total)
                check(file.length() == part.sizeBytes && NativeEnginePackChecksum.matches(file, part.sha256)) {
                    "checksum_mismatch"
                }
                completed += part.sizeBytes
            }
            currentCoroutineContext().ensureActive()
            if (plan.isNotEmpty()) extracting(total)
            repository.withStorageLock {
                for (part in plan) {
                    if (!current(part)) install(part, repository.downloadZipFile(part.id))
                }
                check(parts(id).all(::current)) { "pack_install_incomplete:$id" }
                repository.clearUserRemoved(id)
            }
            total
        } finally {
            plan.forEach { repository.downloadZipFile(it.id).delete() }
        }
    }

    /** 先在同一文件系统解压、检查、写清单，最后切换目录，避免写入已被进程映射的库。 */
    fun install(entry: NativeEnginePackEntry, archive: File) {
        val id = entry.id
        val dest = repository.packRoot(id)
        val staging = repository.packRoot("$id.installing")
        val previous = repository.packRoot("$id.previous")
        repository.removeDirectory(staging)
        try {
            NativeEnginePackExtractor.extractZip(
                archive, File(staging, "lib/arm64-v8a"), File(staging, "assets"), id,
            )
            check(validFiles(staging, entry)) { "invalid_pack:$id" }
            repository.writeManifest(
                NativeEnginePackInstallManifest(
                    packId = id,
                    catalogVersion = catalog.version,
                    packRevision = entry.packRevision,
                    displayVersion = entry.displayVersion,
                    installedAtEpochMs = System.currentTimeMillis(),
                    sizeBytes = entry.sizeBytes,
                ),
                File(staging, "manifest.json"),
            )
            if (dest.exists()) {
                repository.removeDirectory(previous)
                check(dest.renameTo(previous)) { "pack_backup_failed:$id" }
            }
            if (!staging.renameTo(dest)) {
                previous.renameTo(dest)
                error("pack_install_failed:$id")
            }
            repository.removeDirectory(previous)
        } finally {
            repository.removeDirectory(staging)
        }
    }

    /** 从仍存在的安装记录推导所有权，避免持久化引用计数与真实文件脱节。 */
    fun delete(id: String) {
        require(catalog.roots().any { it.id == id })
        repository.markUserRemoved(id)
        val keep = catalog.roots()
            .filter { it.id != id && !repository.isUserRemoved(it.id) && repository.readManifest(it.id) != null }
            .flatMap { parts(it.id) }.map { it.id }.toSet()
        parts(id).asReversed().filterNot { it.id in keep }.forEach { repository.deletePack(it.id) }
    }
}

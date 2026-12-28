package com.slideindex.app.nativeengine

import com.slideindex.app.nativeengine.NativeEnginePackIds.OCR
import com.slideindex.app.nativeengine.NativeEnginePackIds.ONNX
import com.slideindex.app.nativeengine.NativeEnginePackIds.SHERPA
import com.slideindex.app.nativeengine.NativeEnginePackIds.STT_MODEL
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class NativeEnginePackInstallerTest {
    private val dir = Files.createTempDirectory("engine-install").toFile()
    private val repo = NativeEnginePackRepository(File(dir, "files"))
    private val originals = Json.decodeFromString<NativeEnginePackCatalog>(
        File("src/main/assets/native_engine_packs.json").readText(),
    )
    private val catalog = originals.copy(packs = originals.packs.map { part ->
        val fixture = archive(part.id)
        ZipOutputStream(fixture.outputStream()).use { zip ->
            val paths = part.libraries.map { "lib/arm64-v8a/$it" } + part.assetPaths.map { "assets/$it" }
            paths.forEach { path ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(path.toByteArray())
                zip.closeEntry()
            }
        }
        part.copy(sizeBytes = fixture.length(), sha256 = NativeEnginePackChecksum.sha256Hex(fixture))
    })
    private val downloads = mutableListOf<String>()
    private val bundled = mutableSetOf<String>()
    private val installer = manager(repo)
    private fun archive(id: String) = File(dir, "$id.zip")

    private fun manager(storage: NativeEnginePackRepository) = NativeEnginePackInstaller(
        catalog, storage, bundled::contains, { id, file -> archive(id).copyTo(file, overwrite = true) },
    )

    private suspend fun download(id: String, automatic: Boolean = false, target: NativeEnginePackInstaller = installer) {
        target.installMissing(id, automatic, { part, file, offset, total ->
            assertTrue(offset + part.sizeBytes <= total)
            downloads.add(part.id)
            delay(5)
            archive(part.id).copyTo(file)
        }, {})
    }

    @After fun cleanup() {
        dir.walkBottomUp().forEach { it.setWritable(true); it.delete() }
    }

    @Test fun catalogUsesOneRuntimeAndHidesComponents() {
        assertEquals(listOf(ONNX, OCR), installer.parts(OCR).map { it.id })
        assertEquals(listOf(ONNX, SHERPA), installer.parts(SHERPA).map { it.id })
        assertEquals(
            listOf(
                OCR,
                NativeEnginePackIds.TRANSLATE,
                SHERPA,
                STT_MODEL,
                NativeEnginePackIds.STT_MODEL_SENSEVOICE,
            ),
            catalog.roots().map { it.id },
        )
        assertEquals(ONNX, catalog.packs.single { "libonnxruntime.so" in it.libraries }.id)
        assertEquals(8, installer.parts(OCR).last().packRevision)
    }

    @Test fun ocrThenSpeechSharesRuntimeUntilLastDelete() = runBlocking {
        download(OCR)
        assertEquals(archive(SHERPA).length(), installer.downloadBytes(SHERPA))
        download(SHERPA)
        assertEquals(listOf(ONNX, OCR, SHERPA), downloads)
        installer.delete(OCR)
        assertTrue(installer.ready(SHERPA))
        assertFalse(installer.ready(OCR))
        installer.delete(SHERPA)
        assertFalse(repo.packRoot(ONNX).exists())
        assertFalse(repo.packRoot(SHERPA).exists())
    }

    @Test fun speechThenOcrAndReinstall() = runBlocking {
        download(SHERPA)
        assertEquals(archive(OCR).length(), installer.downloadBytes(OCR))
        download(OCR)
        installer.delete(SHERPA)
        assertTrue(installer.ready(OCR))
        assertFalse(repo.packRoot(SHERPA).exists())
        installer.delete(OCR)
        assertFalse(repo.packRoot(ONNX).exists())
        download(OCR)
        assertTrue(installer.ready(OCR))
        assertFalse(repo.isUserRemoved(OCR))
    }

    @Test fun bundledPacksWorkOfflineAndRespectExplicitRemoval() = runBlocking {
        bundled.addAll(listOf(ONNX, OCR))
        repo.withStorageLock { installer.provision(OCR, explicit = false) }
        assertTrue(installer.ready(OCR))
        installer.delete(OCR)
        repo.withStorageLock { installer.provision(OCR, explicit = false) }
        assertFalse(installer.ready(OCR))
        download(SHERPA)
        assertEquals(listOf(SHERPA), downloads)
        assertFalse(installer.ready(OCR))
        download(OCR)
        assertTrue(installer.ready(OCR))
        assertEquals(listOf(SHERPA), downloads)
    }

    @Test fun removingEngineKeepsModelAndDoesNotReinstallEngineAtStartup() = runBlocking {
        download(SHERPA)
        download(STT_MODEL)
        val before = repo.readManifest(STT_MODEL)
        installer.delete(SHERPA)
        download(SHERPA, automatic = true)
        assertFalse(installer.ready(SHERPA))
        assertTrue(installer.ready(STT_MODEL))
        assertEquals(before, repo.readManifest(STT_MODEL))
        assertFalse(repo.packRoot(ONNX).exists())
    }

    @Test fun modelAndEngineCanBeManagedIndependently() = runBlocking {
        download(STT_MODEL)
        download(SHERPA, automatic = true)
        assertEquals(listOf(STT_MODEL), downloads)
        assertFalse(repo.packRoot(ONNX).exists())
        download(SHERPA)
        assertTrue(installer.ready(STT_MODEL))
        installer.delete(STT_MODEL)
        assertTrue(installer.ready(SHERPA))
        assertFalse(installer.ready(STT_MODEL))
        assertEquals(archive(STT_MODEL).length(), installer.downloadBytes(STT_MODEL))
        installer.delete(SHERPA)
        assertFalse(repo.packRoot(ONNX).exists())
    }

    @Test fun failedUpgradeKeepsOldOcrAndRetryReplacesIt() = runBlocking {
        val old = catalog.packs.single { it.id == OCR }.copy(packRevision = 7)
        installer.install(old, archive(OCR))
        val legacy = File(repo.nativeLibDir(OCR), "libonnxruntime.so").apply { writeText("1.30") }
        assertFalse(installer.ready(OCR))
        val result = runCatching {
            installer.installMissing(OCR, true, { part, file, _, _ ->
                archive(part.id).copyTo(file)
                if (part.id == OCR) file.writeBytes(ByteArray(file.length().toInt()))
            }, {})
        }
        assertEquals("checksum_mismatch", result.exceptionOrNull()?.message)
        assertEquals("1.30", legacy.readText())
        assertFalse(repo.downloadZipFile(ONNX).exists())
        download(OCR, automatic = true)
        assertFalse(legacy.exists())
        assertTrue(installer.ready(OCR))
        assertTrue(File(repo.nativeLibDir(ONNX), "libonnxruntime.so").isFile)
    }

    @Test fun simultaneousClientsDownloadCommonLibraryOnce() = runBlocking {
        val other = manager(NativeEnginePackRepository(repo.packsRoot()))
        val first = async { download(SHERPA) }
        val second = async { download(OCR, target = other) }
        first.await()
        second.await()
        assertEquals(1, downloads.count { it == ONNX })
        assertTrue(other.ready(SHERPA))
        assertTrue(installer.ready(OCR))
    }

    @Test fun interruptedSwapRecoversPreviousDirectory() = runBlocking {
        download(OCR)
        assertTrue(repo.packRoot(OCR).renameTo(repo.packRoot("$OCR.previous")))
        repo.withStorageLock { assertTrue(installer.ready(OCR)) }
    }

    @Test fun automaticUpgradeDoesNotInstallUnusedPacks() = runBlocking {
        download(OCR, automatic = true)
        download(SHERPA, automatic = true)
        assertTrue(downloads.isEmpty())
        assertFalse(repo.packRoot(ONNX).exists())
    }

    @Test fun missingCommonFileRepairsBothWithoutDownloadingOtherParts() = runBlocking {
        download(OCR)
        download(SHERPA)
        val file = File(repo.nativeLibDir(ONNX), "libonnxruntime.so")
        file.setWritable(true)
        assertTrue(file.delete())
        downloads.clear()
        assertFalse(installer.ready(OCR))
        assertFalse(installer.ready(SHERPA))
        download(SHERPA, automatic = true)
        assertEquals(listOf(ONNX), downloads)
        assertTrue(installer.ready(OCR))
        assertTrue(installer.ready(SHERPA))
    }
}

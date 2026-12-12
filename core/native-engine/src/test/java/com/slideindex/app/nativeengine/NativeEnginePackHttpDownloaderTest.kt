package com.slideindex.app.nativeengine

import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NativeEnginePackHttpDownloaderTest {

    private lateinit var server: MockWebServer
    private lateinit var downloader: NativeEnginePackHttpDownloader
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        downloader = NativeEnginePackHttpDownloader(OkHttpClient())
        outputDir = Files.createTempDirectory("native-engine-http").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        outputDir.deleteRecursively()
    }

    @Test
    fun downloadFileWithFallback_usesMirrorBeforePrimary() = runBlocking {
        val output = File(outputDir, "pack.zip")
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setBody("zip-bytes"))

        downloader.downloadFileWithFallback(
            urls = listOf(server.url("/mirror").toString(), server.url("/primary").toString()),
            output = output,
            onProgress = {},
        )

        assertEquals("zip-bytes", output.readText())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun downloadFileWithFallback_reportsLastFailedUrl() = runBlocking {
        val output = File(outputDir, "pack.zip")
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(403))
        val lastUrl = server.url("/primary").toString()

        val error = runCatching {
            downloader.downloadFileWithFallback(
                urls = listOf(server.url("/mirror").toString(), lastUrl),
                output = output,
                onProgress = {},
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertTrue(error?.message?.contains("download_failed") == true)
        assertTrue(
            "message should carry the last tried url, was ${error?.message}",
            error?.message?.contains(lastUrl) == true,
        )
    }

    @Test
    fun downloadFileWithFallback_appendsUrlWhenCauseHasNone() = runBlocking {
        // OkHttp 的传输层失败（如 "Required SETTINGS preface not received"）不带 URL，
        // 这里用必然被拒绝的端口复现同类失败，确认失败信息补上了地址。
        val output = File(outputDir, "pack.zip")
        val deadPort = ServerSocket(0).use { it.localPort }
        val deadUrl = "http://127.0.0.1:$deadPort/pack.zip"

        val error = runCatching {
            downloader.downloadFileWithFallback(
                urls = listOf(deadUrl),
                output = output,
                onProgress = {},
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertTrue(
            "message should append the url, was ${error?.message}",
            error?.message?.contains(deadUrl) == true,
        )
    }
}

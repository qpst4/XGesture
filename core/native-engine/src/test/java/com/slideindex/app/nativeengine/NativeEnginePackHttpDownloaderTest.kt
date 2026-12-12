package com.slideindex.app.nativeengine

import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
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
    fun downloadFileWithFallback_usesPrimaryWhenReachable() = runBlocking {
        val output = File(outputDir, "pack.zip")
        server.enqueue(MockResponse().setResponseCode(200)) // 探测
        server.enqueue(MockResponse().setBody("from-primary"))

        downloader.downloadFileWithFallback(
            urls = listOf(server.url("/primary").toString(), server.url("/mirror").toString()),
            output = output,
            onProgress = {},
        )

        assertEquals("from-primary", output.readText())
        assertEquals(2, server.requestCount)
        // 第一条是探测（HEAD），第二条才是真实下载（GET）
        assertEquals("HEAD", server.takeRequest().method)
        assertEquals("GET", server.takeRequest().method)
    }

    @Test
    fun downloadFileWithFallback_fallsBackWhenPrimaryReturnsError() = runBlocking {
        val output = File(outputDir, "pack.zip")
        server.enqueue(MockResponse().setResponseCode(200)) // 探测：可达
        server.enqueue(MockResponse().setResponseCode(500)) // 真实下载失败
        server.enqueue(MockResponse().setBody("from-mirror")) // 镜像（最后一条不探测）

        downloader.downloadFileWithFallback(
            urls = listOf(server.url("/primary").toString(), server.url("/mirror").toString()),
            output = output,
            onProgress = {},
        )

        assertEquals("from-mirror", output.readText())
        assertEquals(3, server.requestCount)
    }

    @Test
    fun downloadFileWithFallback_skipsUnreachablePrimary() = runBlocking {
        val output = File(outputDir, "pack.zip")
        val deadPort = ServerSocket(0).use { it.localPort }
        server.enqueue(MockResponse().setBody("from-mirror"))

        downloader.downloadFileWithFallback(
            urls = listOf("http://127.0.0.1:$deadPort/pack.zip", server.url("/mirror").toString()),
            output = output,
            onProgress = {},
        )

        assertEquals("from-mirror", output.readText())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun downloadFileWithFallback_boundsProbeWithoutResponse() = runBlocking {
        // 主源接受连接但永不出响应：没有探测上界时要等满 readTimeout（15 分钟）。
        val bounded = NativeEnginePackHttpDownloader(
            client = OkHttpClient(),
            probeTimeout = 500.milliseconds,
        )
        val output = File(outputDir, "pack.zip")
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setBody("from-mirror"))

        bounded.downloadFileWithFallback(
            urls = listOf(server.url("/primary").toString(), server.url("/mirror").toString()),
            output = output,
            onProgress = {},
        )

        assertEquals("from-mirror", output.readText())
    }

    @Test
    fun downloadFileWithFallback_reportsLastFailedUrl() = runBlocking {
        val output = File(outputDir, "pack.zip")
        val firstPort = ServerSocket(0).use { it.localPort }
        val lastPort = ServerSocket(0).use { it.localPort }
        val lastUrl = "http://127.0.0.1:$lastPort/pack.zip"

        val error = runCatching {
            downloader.downloadFileWithFallback(
                urls = listOf("http://127.0.0.1:$firstPort/pack.zip", lastUrl),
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

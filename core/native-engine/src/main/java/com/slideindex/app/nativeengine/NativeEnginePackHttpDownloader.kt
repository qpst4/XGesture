package com.slideindex.app.nativeengine

import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

internal class NativeEnginePackHttpDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(60.seconds)
        .readTimeout(15.minutes)
        .writeTimeout(15.minutes)
        .build(),
    /** 可达性探测的总预算；只覆盖「发请求到收到响应头」，与大文件传输无关。 */
    private val probeTimeout: Duration = 10.seconds,
) {
    private val probeClient: OkHttpClient by lazy {
        client.newBuilder().callTimeout(probeTimeout).build()
    }

    suspend fun downloadFileWithFallback(
        urls: List<String>,
        output: File,
        onProgress: (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        var lastUrl: String? = null
        for ((index, url) in urls.withIndex()) {
            lastUrl = url
            // 后面还有备选时才探测：部分网络下主源会「TLS 成功但不发任何 HTTP/2 帧」，
            // 直接拿真实下载去撞要等满 readTimeout（15 分钟），先 HEAD 一次用短超时判死。
            if (index < urls.lastIndex && !isReachable(url)) continue
            try {
                downloadFile(url, output, onProgress)
                return@withContext
            } catch (error: Throwable) {
                lastError = error
                if (output.exists()) output.delete()
            }
        }
        // 原因里已含 URL（http_404:<url>）就不重复拼；OkHttp 原文（如
        // "Required SETTINGS preface not received"）不含地址，补上最后尝试的 URL，
        // 否则用户反馈里分不清挂在镜像还是 GitHub。
        val cause = lastError?.message ?: "unknown"
        val urlSuffix = lastUrl?.takeUnless { cause.contains(it) }?.let { " @ $it" }.orEmpty()
        throw IOException("download_failed:$cause$urlSuffix")
    }

    /**
     * 只判断「能不能拿到响应」：任何 HTTP 响应都算可达（HEAD 不被允许、404 之类
     * 交给真实下载去报错），只有超时 / 连接重置 / TLS 失败才算不可达。
     */
    private fun isReachable(url: String): Boolean = try {
        probeClient.newCall(Request.Builder().url(url).head().build()).execute().use { true }
    } catch (error: IOException) {
        false
    }

    private fun downloadFile(url: String, output: File, onProgress: (Long) -> Unit) {
        output.parentFile?.mkdirs()
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("http_${response.code}:$url")
            }
            val body = response.body
            val total = body.contentLength().takeIf { it > 0L }
            body.byteStream().use { input ->
                output.outputStream().use { out ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded)
                    }
                    out.flush()
                }
            }
            if (output.length() <= 0L) {
                throw IOException("download_empty:$url")
            }
            if (total != null && output.length() != total) {
                throw IOException("download_size_mismatch:expected=$total,actual=${output.length()}:$url")
            }
        }
    }
}

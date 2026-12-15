package com.slideindex.app.search

import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * 搜狗识图上传：先读首页拿 uploadToken / uuid，再 multipart 上传图片，拿到搜狗图床 URL。
 *
 * 聚合图片搜索面板和以图搜图微件共用这份实现，避免两套 token 解析 / 表单字段各自演化。
 */
object SogouImageSearchUploader {

    private const val TAG = "SogouImageUploader"
    private const val TIMEOUT_MS = 30_000
    private const val MAX_IMAGE_DIMENSION = 1200
    private const val JPEG_QUALITY = 85
    private const val LINE_BREAK = "\r\n"

    /** 供聚合图片搜索面板使用：上传 bitmap 并直接返回 WebView 可以加载的结果页地址。 */
    suspend fun search(bitmap: Bitmap): ImageSearchPostResult? = withContext(Dispatchers.IO) {
        val imageBytes = encodeJpeg(bitmap)
        val uploadedUrl = uploadJpeg(imageBytes) ?: return@withContext null
        ImageSearchPostResult.RedirectUrl(SogouImageSearchProtocol.resultUrl(uploadedUrl))
    }

    /**
     * 阻塞上传已经编码好的 JPEG，返回搜狗图片 URL；失败返回 null。
     *
     * 以图搜图微件直接传它自己编码的 JPEG 字节，这里不再二次缩放/压缩。
     */
    fun uploadJpeg(jpegBytes: ByteArray): String? {
        val startedAt = System.currentTimeMillis()
        val auth = fetchAuth()
        val boundary = "----WebKitFormBoundary" + UUID.randomUUID().toString().replace("-", "")
        return try {
            val connection = (URL(SogouImageSearchProtocol.uploadUrl(auth.uuid)).openConnection()
                as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                useCaches = false
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", SogouImageSearchProtocol.DESKTOP_CHROME_USER_AGENT)
                setRequestProperty("Referer", SogouImageSearchProtocol.HOME_URL)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            DataOutputStream(connection.outputStream).use { dos ->
                writeFileField(dos, boundary, "pic_path", "image.jpg", "image/jpeg", jpegBytes)
                writeFormField(dos, boundary, "token", auth.token)
                dos.writeBytes("--$boundary--$LINE_BREAK")
                dos.flush()
            }
            val responseCode = connection.responseCode
            val body = readResponseBody(connection)
            val uploadedUrl = body?.trim()?.trim('"').orEmpty()
            Log.d(
                TAG,
                "upload HTTP $responseCode in ${System.currentTimeMillis() - startedAt}ms, " +
                    "url=${uploadedUrl.takeIf { it.isNotBlank() }?.take(64)}",
            )
            if (responseCode in 200..299 && uploadedUrl.startsWith("http")) uploadedUrl else null
        } catch (e: Exception) {
            Log.w(TAG, "upload error", e)
            null
        }
    }

    private fun fetchAuth(): SogouImageSearchProtocol.UploadAuth {
        val fallbackUuid = UUID.randomUUID().toString()
        val html = try {
            val connection = (URL(SogouImageSearchProtocol.HOME_URL).openConnection()
                as HttpURLConnection).apply {
                requestMethod = "GET"
                doInput = true
                useCaches = false
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", SogouImageSearchProtocol.DESKTOP_CHROME_USER_AGENT)
            }
            if (connection.responseCode in 200..299) readResponseBody(connection) else null
        } catch (e: Exception) {
            Log.w(TAG, "fetch home page error", e)
            null
        }
        return SogouImageSearchProtocol.extractAuth(
            html = html.orEmpty(),
            fallbackUuid = fallbackUuid,
        )
    }

    private fun encodeJpeg(bitmap: Bitmap): ByteArray {
        val resized = ImageSearchBitmapUtils.resizeForUpload(bitmap, maxLength = MAX_IMAGE_DIMENSION)
        val shouldRecycle = resized !== bitmap
        return try {
            ByteArrayOutputStream().use { stream ->
                resized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
                stream.toByteArray()
            }
        } finally {
            if (shouldRecycle) resized.recycle()
        }
    }

    private fun writeFileField(
        dos: DataOutputStream,
        boundary: String,
        fieldName: String,
        fileName: String,
        contentType: String,
        imageBytes: ByteArray,
    ) {
        dos.writeBytes("--$boundary$LINE_BREAK")
        dos.writeBytes(
            "Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$fileName\"$LINE_BREAK"
        )
        dos.writeBytes("Content-Type: $contentType$LINE_BREAK")
        dos.writeBytes(LINE_BREAK)
        dos.write(imageBytes)
        dos.writeBytes(LINE_BREAK)
    }

    private fun writeFormField(
        dos: DataOutputStream,
        boundary: String,
        name: String,
        value: String,
    ) {
        dos.writeBytes("--$boundary$LINE_BREAK")
        dos.writeBytes("Content-Disposition: form-data; name=\"$name\"$LINE_BREAK")
        dos.writeBytes(LINE_BREAK)
        dos.writeBytes(value)
        dos.writeBytes(LINE_BREAK)
    }

    private fun readResponseBody(connection: HttpURLConnection): String? {
        val stream = if (connection.responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        } ?: return null
        return BufferedReader(InputStreamReader(stream)).use { reader ->
            buildString {
                var line = reader.readLine()
                while (line != null) {
                    append(line)
                    append(LINE_BREAK)
                    line = reader.readLine()
                }
            }.trim()
        }.takeIf { it.isNotBlank() }
    }
}

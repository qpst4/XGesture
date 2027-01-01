package com.slideindex.app.ocr.vlm

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.slideindex.app.common.llm.CloudAiClient
import com.slideindex.app.common.llm.CloudAiPurpose
import com.slideindex.app.common.llm.CloudAiRequest
import com.slideindex.app.common.llm.CloudAiResponse
import com.slideindex.app.ocr.OcrRecognizeResult
import com.slideindex.app.ocr.R
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 云端视觉 OCR 的任务层：负责图片压缩、OCR 提示词和结果清洗。
 * 模型选择与具体协议请求统一交给 [CloudAiClient]，不再在这里拼 OpenAI 兼容请求。
 */
object VlmFormulaOcrEngine {
    private const val TAG = "VlmFormulaOcrEngine"

    fun defaultSystemPrompt(context: Context): String =
        context.getString(R.string.vlm_default_system_prompt)

    suspend fun recognize(
        context: Context,
        bitmap: Bitmap,
        client: CloudAiClient,
    ): OcrRecognizeResult = withContext(Dispatchers.IO) {
        if (!client.isConfigured(CloudAiPurpose.OCR)) {
            Log.w(TAG, "recognize skipped: cloud OCR model is not configured")
            return@withContext OcrRecognizeResult.Failure(
                context.getString(R.string.ocr_error_api_key_not_configured),
            )
        }

        val defaultPrompt = defaultSystemPrompt(context)
        val systemPromptText = client.systemPrompt(CloudAiPurpose.OCR)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: defaultPrompt
        return@withContext try {
            val base64Data = compressBitmapToBase64(bitmap)
            val response = client.complete(
                CloudAiRequest(
                    purpose = CloudAiPurpose.OCR,
                    systemPrompt = systemPromptText,
                    userText = context.getString(R.string.vlm_user_recognition_prompt),
                    imageDataUrl = "data:image/jpeg;base64,$base64Data",
                ),
            )
            when (response) {
                is CloudAiResponse.Success -> {
                    val sanitized = sanitizeOcrOutput(response.text)
                    if (sanitized.isBlank()) {
                        OcrRecognizeResult.Failure(context.getString(R.string.ocr_error_no_text_recognized))
                    } else {
                        OcrRecognizeResult.Success(sanitized)
                    }
                }
                is CloudAiResponse.Failure -> OcrRecognizeResult.Failure(
                    response.message.ifBlank { context.getString(R.string.vlm_error_unknown) },
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "VLM formula OCR recognition error", error)
            val message = error.localizedMessage
                ?: error.message
                ?: context.getString(R.string.vlm_error_unknown)
            OcrRecognizeResult.Failure(context.getString(R.string.vlm_error_network, message))
        }
    }

    /**
     * 对 OCR 输出进行轻量清洗保障
     */
    private fun sanitizeOcrOutput(raw: String): String {
        var text = raw.trim()
        // 去除模型可能包裹的外层代码块标记，例如 ```markdown ... ``` 或 ```latex ... ```
        if (text.startsWith("```") && text.endsWith("```")) {
            val lines = text.lines()
            if (lines.size >= 2 && lines.first().startsWith("```") && lines.last().startsWith("```")) {
                text = lines.subList(1, lines.size - 1).joinToString("\n").trim()
            }
        }
        // 清洗明显误加 $ 的纯数字、序号等，如 $A.$ -> A. , $(1)$ -> (1) , $2026$ -> 2026
        text = text.replace(Regex("""\$(?!\$)([0-9]+|[A-Za-z]\.|\([0-9A-Za-z]+\)|\[[0-9A-Za-z]+\])\$""")) { matchResult ->
            matchResult.groupValues[1]
        }
        return text
    }

    private fun compressBitmapToBase64(bitmap: Bitmap): String {
        val maxDimension = 1200
        val width = bitmap.width
        val height = bitmap.height
        val scale = if (width > maxDimension || height > maxDimension) {
            val maxSide = maxOf(width, height)
            maxDimension.toFloat() / maxSide
        } else {
            1.0f
        }

        val targetBitmap = if (scale < 1.0f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        targetBitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.NO_WRAP)
    }
}

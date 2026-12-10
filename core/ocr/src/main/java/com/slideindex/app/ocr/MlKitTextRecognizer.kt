package com.slideindex.app.ocr

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

object MlKitTextRecognizer {
    private var recognizer: TextRecognizer? = null

    suspend fun recognize(bitmap: Bitmap): String? {
        val client = recognizer ?: TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build(),
        ).also { recognizer = it }
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = client.process(image).await()
        return result.text
            .lineSequence()
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .joinToString("\n")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    /**
     * 识别图像中的每一行文本及其像素边界框，用于屏幕翻译等需要位置对齐的场景。
     */
    suspend fun recognizeLines(bitmap: Bitmap): List<OcrRecognizedLine> {
        val client = recognizer ?: TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build(),
        ).also { recognizer = it }
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = client.process(image).await()
        val lines = mutableListOf<OcrRecognizedLine>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val rect = line.boundingBox ?: continue
                val text = line.text.trim()
                if (text.isNotEmpty() && !rect.isEmpty) {
                    lines += OcrRecognizedLine(bounds = rect, text = text)
                }
            }
        }
        return OcrRtlText.orderedForReading(lines)
    }

    fun close() {
        recognizer?.close()
        recognizer = null
    }

    private suspend fun <T> Task<T>.await(): T =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { value ->
                if (continuation.isActive) continuation.resume(value)
            }
            addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
            addOnCanceledListener {
                continuation.cancel()
            }
        }
}

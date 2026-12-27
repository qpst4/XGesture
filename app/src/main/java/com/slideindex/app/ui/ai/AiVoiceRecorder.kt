package com.slideindex.app.ui.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AiVoiceRecorder {
    private const val SAMPLE_RATE = 16_000
    private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
    private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    @Volatile private var recording = false
    private var record: AudioRecord? = null
    private var writerThread: Thread? = null
    private var currentPath: String? = null

    fun newPath(context: Context): String {
        val dir = File(context.filesDir, "ai_audio").apply { mkdirs() }
        return File(dir, "${System.currentTimeMillis()}.wav").absolutePath
    }

    @SuppressLint("MissingPermission")
    fun start(path: String): Boolean = runCatching {
        stop()
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBuffer <= 0) return false
        val r = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            maxOf(minBuffer * 2, 6400),
        )
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return false
        }
        val out = FileOutputStream(path)
        out.write(ByteArray(44))
        r.startRecording()
        record = r
        currentPath = path
        recording = true
        writerThread = Thread {
            val buffer = ByteArray(minBuffer)
            try {
                while (recording) {
                    val count = r.read(buffer, 0, buffer.size)
                    if (count > 0) out.write(buffer, 0, count)
                    else if (count < 0) break
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { out.close() }
                val dataSize = (File(path).length() - 44).coerceAtLeast(0).toInt()
                runCatching { writeHeader(File(path), dataSize) }
            }
        }.also { it.start() }
        true
    }.getOrElse {
        runCatching { record?.release() }
        record = null
        currentPath = null
        recording = false
        false
    }

    fun stop(): String? {
        if (!recording && record == null) return currentPath
        val path = currentPath
        recording = false
        // 先停录音并释放，再等写入线程关闭文件、补齐 WAV 头；否则短录音会留下空文件。
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        runCatching { writerThread?.join(1500L) }
        writerThread = null
        currentPath = null
        val file = path?.let(::File)
        if (file == null || !file.exists() || file.length() <= 44L) {
            file?.let { runCatching { it.delete() } }
            return null
        }
        return path
    }

    fun isRecording(): Boolean = recording

    fun toBase64(path: String): String? = runCatching {
        Base64.encodeToString(File(path).readBytes(), Base64.NO_WRAP)
    }.getOrNull()

    private fun writeHeader(file: File, dataSize: Int) {
        if (!file.exists() || dataSize <= 0) return
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(1.toShort())
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2)
        header.putShort(2.toShort())
        header.putShort(16.toShort())
        header.put("data".toByteArray())
        header.putInt(dataSize)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header.array())
        }
    }
}

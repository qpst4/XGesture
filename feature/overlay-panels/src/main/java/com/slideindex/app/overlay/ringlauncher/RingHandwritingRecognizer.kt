package com.slideindex.app.overlay.ringlauncher

import android.content.Context
import android.graphics.PointF
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.slideindex.app.diagnostic.EdgeDiag
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

/** 手写识别模型最近一次操作的结果（设置页显示失败文案用）。 */
enum class HandwritingModelFailure { DOWNLOAD, DELETE }

/**
 * 手写模型状态：圆环启动器设置页、运行时引擎页、圆环内自动下载共用这一份，
 * 避免两个入口各自记状态，出现一边下载完另一边还显示"未下载"。
 */
data class HandwritingModelState(
    /** null = 还没查询过。 */
    val downloaded: Boolean? = null,
    val downloading: Boolean = false,
    val deleting: Boolean = false,
    val failure: HandwritingModelFailure? = null,
)

/**
 * 圆环手写检索的识别引擎：**ML Kit 数字墨水识别**（`en-US` 模型）。
 *
 * 为什么换成它（此前是"笔迹渲染成位图 → 文本 OCR"）：
 * OCR 是为印刷体设计的，手写字母连笔时识别率很低。数字墨水识别直接吃**笔画序列**
 * （每个点的 x/y/时间），是专门为手写训练的小模型，字母数字的准确率与延迟都好得多。
 * 参考实现：jol333/SwypLauncher（同样用 ML Kit Digital Ink + en-US 模型）。
 *
 * 模型策略：`en-US` 模型在首次识别前从 Google 下载一次（十几 MB，之后完全离线）。
 * 下载失败（无网 / 被墙）时返回 false，由调用方回退到原有的 OCR 路径，功能不至于不可用。
 */
object RingHandwritingRecognizer {

    private const val LANGUAGE_TAG = "en-US"
    private const val TAG = "RingInk"
    private const val DIAG_TAG = "RingInk"
    /** 模型下载可能很久；给个上限，避免界面永远停在"识别中"（下载失败会超时后回退）。 */
    private const val DOWNLOAD_TIMEOUT_MS = 120_000L
    /** 单次识别上限：正常 100ms 内，卡住说明客户端状态坏了，直接判定失败。 */
    private const val RECOGNIZE_TIMEOUT_MS = 8_000L
    /** 初始化失败后多久才允许重试（给用户连上网/开代理的时间）。 */
    private const val RETRY_AFTER_MS = 60_000L

    private val initMutex = Mutex()
    /** 供设置页触发下载/删除使用，脱离单个页面的生命周期，避免退页取消协程误判下载失败。 */
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _modelState = MutableStateFlow(HandwritingModelState())

    /** 模型状态，多个入口共用（设置页按它显示下载/删除/失败）。 */
    val modelState: StateFlow<HandwritingModelState> = _modelState.asStateFlow()

    @Volatile
    private var recognizer: DigitalInkRecognizer? = null

    @Volatile
    private var model: DigitalInkRecognitionModel? = null

    @Volatile
    private var lastFailureAt = 0L

    /** 模型是否已就绪（界面用它决定显示"识别中"还是"首次需下载模型"）。 */
    val isReady: Boolean get() = recognizer != null

    /** 模型文件是否已下载到本机（只查状态，不触发下载；供"运行时引擎"页显示）。 */
    suspend fun isModelDownloaded(): Boolean {
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(LANGUAGE_TAG)
            ?: return false
        val inkModel = model ?: DigitalInkRecognitionModel.builder(identifier).build().also {
            model = it
        }
        return withContext(Dispatchers.Default) {
            runCatching { RemoteModelManager.getInstance().isModelDownloaded(inkModel).awaitTaskOrNull() }
                .getOrNull() ?: false
        }
    }

    /** 重新查询本机模型是否已下载；设置页进入/回到前台时调用，避免状态过期。 */
    suspend fun refreshModelState(): Boolean {
        val downloaded = isModelDownloaded()
        _modelState.update { current ->
            if (current.downloading || current.deleting) current else current.copy(downloaded = downloaded)
        }
        return downloaded
    }

    /**
     * 删除本机已下载的手写模型（"运行时引擎"页的「删除」按钮）。
     *
     * 同时释放识别器：模型没了之后旧客户端继续用只会一直返回空结果。
     */
    suspend fun deleteModel(): Boolean {
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(LANGUAGE_TAG)
        if (identifier == null) {
            _modelState.update { it.copy(deleting = false, failure = HandwritingModelFailure.DELETE) }
            return false
        }
        val inkModel = model ?: DigitalInkRecognitionModel.builder(identifier).build().also {
            model = it
        }
        _modelState.update { it.copy(deleting = true, failure = null) }
        val ok = withContext(Dispatchers.Default) {
            runCatching { recognizer?.close() }
            recognizer = null
            lastFailureAt = 0L
            runCatching {
                RemoteModelManager.getInstance().deleteDownloadedModel(inkModel).awaitTaskDone()
                EdgeDiag.log(DIAG_TAG, "handwriting model deleted")
                true
            }.getOrElse {
                EdgeDiag.log(DIAG_TAG, "deleteModel failed: ${it.javaClass.simpleName}: ${it.message}")
                false
            }
        }
        _modelState.update {
            if (ok) {
                it.copy(downloaded = false, deleting = false, failure = null)
            } else {
                it.copy(deleting = false, failure = HandwritingModelFailure.DELETE)
            }
        }
        return ok
    }

    /** 在进程级作用域触发模型下载，退出设置页不会中断状态更新。 */
    fun launchDownload(context: Context) {
        val appContext = context.applicationContext
        processScope.launch { ensureReady(appContext, force = true) }
    }

    /** 在进程级作用域触发模型删除，退出设置页不会中断删除。 */
    fun launchDelete() {
        processScope.launch { deleteModel() }
    }

    /**
     * 确保识别器可用：创建客户端 → 检查模型 → 必要时下载。
     *
     * @return true = 可以识别；false = 不可用（无网 / 下载失败 / 设备不支持），调用方应回退。
     */
    suspend fun ensureReady(context: Context, force: Boolean = false): Boolean {
        recognizer?.let { return true }
        val now = System.currentTimeMillis()
        if (!force && lastFailureAt != 0L && now - lastFailureAt < RETRY_AFTER_MS) return false
        return initMutex.withLock {
            recognizer?.let { return@withLock true }
            withContext(Dispatchers.Default) {
                runCatching { initInternal(context) }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "ensureReady failed", error)
                        EdgeDiag.log(DIAG_TAG, "ensureReady failed: ${error.javaClass.simpleName}: ${error.message}")
                        lastFailureAt = System.currentTimeMillis()
                        _modelState.update {
                            it.copy(downloading = false, failure = HandwritingModelFailure.DOWNLOAD)
                        }
                        false
                    }
            }
        }
    }

    private suspend fun initInternal(context: Context): Boolean {
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(LANGUAGE_TAG)
            ?: run {
                Log.w(TAG, "no model identifier for $LANGUAGE_TAG")
                EdgeDiag.log(DIAG_TAG, "no model identifier for $LANGUAGE_TAG")
                _modelState.update {
                    it.copy(downloading = false, failure = HandwritingModelFailure.DOWNLOAD)
                }
                return false
            }
        val inkModel = model ?: DigitalInkRecognitionModel.builder(identifier).build().also {
            model = it
        }
        val manager = RemoteModelManager.getInstance()
        val downloaded = manager.isModelDownloaded(inkModel).awaitTaskOrNull() ?: false
        EdgeDiag.log(DIAG_TAG, "model downloaded=$downloaded")
        if (!downloaded) {
            _modelState.update { it.copy(downloading = true, failure = null) }
            Log.i(TAG, "handwriting model not downloaded, start download")
            EdgeDiag.log(DIAG_TAG, "start downloading handwriting model")
            // 下载成功的 Task 是 `Task<Void>`：回调值是 null，绝不能拿"返回值是否为 null"
            // 判断成败，否则成功也会被当成失败（之前就是这样每次重下都判失败）。
            val downloadedOk = withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
                runCatching {
                    manager.download(inkModel, DownloadConditions.Builder().build()).awaitTaskDone()
                    true
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "handwriting model download failed", error)
                    EdgeDiag.log(
                        DIAG_TAG,
                        "handwriting model download failed: ${error.javaClass.simpleName}: ${error.message}",
                    )
                    false
                }
            } ?: false
            if (!downloadedOk) {
                Log.w(TAG, "handwriting model download failed or timed out")
                EdgeDiag.log(DIAG_TAG, "handwriting model download failed or timed out")
                _modelState.update {
                    it.copy(downloading = false, failure = HandwritingModelFailure.DOWNLOAD)
                }
                return false
            }
            EdgeDiag.log(DIAG_TAG, "handwriting model downloaded")
            _modelState.update { it.copy(downloaded = true, downloading = false) }
        } else {
            _modelState.update { it.copy(downloaded = true, downloading = false, failure = null) }
        }
        val client = DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(inkModel).build(),
        )
        recognizer = client
        lastFailureAt = 0L
        _modelState.update { it.copy(downloaded = true, downloading = false, failure = null) }
        Log.i(TAG, "handwriting recognizer ready")
        EdgeDiag.log(DIAG_TAG, "recognizer ready")
        return true
    }

    /**
     * 识别笔迹。坐标沿用屏幕像素，时间戳由点序推出来（模型只用它判断笔顺/速度）。
     *
     * 刻意不传 `RecognitionContext`：没有 `WritingArea` 时它会让墨迹被判成越界。
     */
    suspend fun recognize(strokes: List<List<PointF>>): String? {
        val client = recognizer ?: return null
        if (strokes.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val inkBuilder = Ink.builder()
                var stamp = 0L
                strokes.forEach { stroke ->
                    if (stroke.isEmpty()) return@forEach
                    val strokeBuilder = Ink.Stroke.builder()
                    stroke.forEach { point ->
                        strokeBuilder.addPoint(Ink.Point.create(point.x, point.y, stamp))
                        stamp += 16L
                    }
                    inkBuilder.addStroke(strokeBuilder.build())
                }
                // 只调 recognize(ink)：参考实现（SwypLauncher）就是这样用的。
                // 之前额外传 RecognitionContext 却没有 setWritingArea，墨迹会被判成
                // "不在书写区内"，表现就是模型已就绪、却永远返回空结果。
                var pointCount = 0
                strokes.forEach { pointCount += it.size }
                val result = withTimeoutOrNull(RECOGNIZE_TIMEOUT_MS) {
                    client.recognize(inkBuilder.build()).awaitTaskOrNull()
                }
                if (result == null) {
                    Log.w(TAG, "recognize timed out or failed")
                    EdgeDiag.log(DIAG_TAG, "recognize timed out or failed points=$pointCount strokes=${strokes.size}")
                    return@runCatching null
                }
                val candidates = result.candidates
                EdgeDiag.log(
                    DIAG_TAG,
                    "recognize ok points=$pointCount candidates=${candidates.size} " +
                        "texts=" + candidates.take(3).joinToString("|") { it.text },
                )
                Log.i(TAG, "recognized: ${candidates.firstOrNull()?.text}")
                candidates.firstOrNull()?.text
            }.getOrElse {
                EdgeDiag.log(DIAG_TAG, "recognize error: ${it.javaClass.simpleName}: ${it.message}")
                null
            }
        }
    }
}

/**
 * Google Play Services 的 Task 转挂起函数（本工程未引入 kotlinx-coroutines-play-services）。
 *
 * 返回值必须是**可空**的：`Task<Void>`（模型下载）成功时回调值是 null，若声明成非空 T，
 * `resume(null)` 会抛 "Parameter specified as non-null is null"，监听器里抛出的异常被 Task
 * 吞掉、协程永远不恢复 —— 界面就卡在「识别中…」。这条曾经就是"手写永远不出字"的真凶。
 */
private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTaskOrNull(): T? =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }

/** 只关心"成功/失败"的任务（下载、删除）：成功时恢复 Unit，不碰回调值。 */
private suspend fun com.google.android.gms.tasks.Task<*>.awaitTaskDone(): Unit =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener {
            if (continuation.isActive) continuation.resume(Unit)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }

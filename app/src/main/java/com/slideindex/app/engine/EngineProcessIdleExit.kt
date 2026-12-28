package com.slideindex.app.engine

import android.content.Context
import android.os.Process
import android.util.Log
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.util.AppProcess
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * `:engine` 进程空闲自动退场协调器。
 *
 * 背景：OCR / ONNX Runtime / OpenCV 即使在 Kotlin 层调用 `release()`，底层 C++ 分配器仍会
 * 把 ~160 MB 匿名内存池留在进程内（实测 `:engine` 空闲常驻 ~250 MB PSS / 223 MB Swap）。
 * 当 `:engine` 没有任何活跃绑定或推理任务且持续空闲 [IDLE_EXIT_DELAY_MS] 后，主动释放并退出
 * 进程把内存彻底归还系统；下次识屏时客户端通过 `BIND_AUTO_CREATE` 按需自动拉起。
 */
internal object EngineProcessIdleExit {

    private const val TAG = "EngineIdleExit"

    /** 空闲满 35 秒（晚于 OcrInferenceService 的 30 秒会话释放）后退出 `:engine` 进程。 */
    private const val IDLE_EXIT_DELAY_MS = 35_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activeWork = AtomicInteger(0)
    private val lock = Any()
    private var exitJob: Job? = null

    fun acquireWork() {
        if (!AppProcess.isEngine) return
        activeWork.incrementAndGet()
        synchronized(lock) {
            exitJob?.cancel()
            exitJob = null
        }
    }

    fun releaseWork(context: Context, reason: String) {
        if (!AppProcess.isEngine) return
        val remaining = activeWork.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0) {
            scheduleExit(context.applicationContext, reason)
        }
    }

    fun scheduleIfIdle(context: Context, reason: String) {
        if (!AppProcess.isEngine) return
        if (activeWork.get() <= 0) {
            scheduleExit(context.applicationContext, reason)
        }
    }

    private fun scheduleExit(appContext: Context, reason: String) {
        synchronized(lock) {
            exitJob?.cancel()
            exitJob = scope.launch {
                delay(IDLE_EXIT_DELAY_MS)
                if (!AppProcess.isEngine || activeWork.get() > 0) return@launch
                runCatching {
                    OcrDependencyAccess.inferenceService(appContext)?.release()
                }.onFailure {
                    Log.w(TAG, "release before idle exit failed", it)
                }
                if (!AppProcess.isEngine || activeWork.get() > 0) return@launch
                Log.i(TAG, ":engine idle for ${IDLE_EXIT_DELAY_MS / 1000}s ($reason), exiting process to reclaim native memory")
                Process.killProcess(Process.myPid())
            }
        }
    }
}

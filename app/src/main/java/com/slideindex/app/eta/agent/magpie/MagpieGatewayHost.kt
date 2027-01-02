package com.slideindex.app.eta.agent.magpie

import android.content.Context
import com.slideindex.app.eta.agent.runtime.AgentRunCancelledException
import com.slideindex.app.eta.agent.runtime.AgentRunController
import com.slideindex.app.eta.core.AndroidAgentLogger
import com.slideindex.app.eta.data.model.OpenAiCompatibleProviderSetting
import com.slideindex.app.eta.data.model.OpenAiEndpointMode
import com.slideindex.app.eta.data.model.ProviderSourceTypes
import com.slideindex.app.eta.data.model.withEnabled
import com.slideindex.app.eta.data.repository.ModelRepository
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.eta.data.repository.catalog.RemoteModelFetcher
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal enum class MagpieRunState {
    STOPPED,
    STARTING,
    RUNNING_MANAGED,
    RUNNING_EXTERNAL,
}

internal data class MagpieHostSnapshot(
    val installed: Boolean = false,
    val installedVersion: String? = null,
    val runState: MagpieRunState = MagpieRunState.STOPPED,
    val managedPid: Long? = null,
    val gatewayReachable: Boolean = false,
    val providerLinked: Boolean = false,
    val providerEnabled: Boolean = false,
    val providerModelCount: Int = 0,
)

internal sealed interface MagpieActionResult {
    data object Success : MagpieActionResult
    data class Failed(val code: String, val message: String? = null) : MagpieActionResult
}

internal data class MagpieProviderSyncResult(
    val providerId: String,
    val syncedModels: Int,
    val syncAttempted: Boolean,
    val syncError: Boolean = false,
)

internal data class MagpieLogsResult(
    val ok: Boolean,
    val text: String = "",
)

internal data class MagpieInstallState(
    val running: Boolean = false,
    val progress: MagpieInstallProgress? = null,
    val result: MagpieInstallResult? = null,
    val generation: Long = 0L,
)

/**
 * 本机 Magpie 网关宿主管家：统一维护运行态、原生进程启停、Web 管理页随机密钥与 Provider 接入。
 * 安卓原生 arm64 二进制直接运行，安装内容与可卸载的运行文件分开存放。
 */
internal object MagpieGatewayHost {
    const val LOCAL_PROVIDER_ID = "local-magpie"
    const val LOCAL_PROVIDER_NAME = "Magpie"
    const val GATEWAY_HOST = MagpieInstaller.GATEWAY_HOST
    const val GATEWAY_PORT = MagpieInstaller.GATEWAY_PORT
    const val WEB_PORT = MagpieInstaller.WEB_PORT
    const val GATEWAY_BASE_URL = "http://$GATEWAY_HOST:$GATEWAY_PORT/v1"
    const val GATEWAY_MODELS_URL = "$GATEWAY_BASE_URL/models"
    const val WEB_UI_BASE_URL = "http://$GATEWAY_HOST:$WEB_PORT"

    private const val LOCAL_API_KEY = "magpie"
    private const val WEB_KEY_BYTES = 24
    private const val STARTUP_PROBE_ATTEMPTS = 40
    private const val STARTUP_PROBE_INTERVAL_MS = 250L
    private const val MAX_LOG_CHARS = 200_000

    private val lifecycleMutex = Mutex()
    private val secureRandom = SecureRandom()
    private val startCoordinator = MagpieStartCoordinator()
    private val operationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var managedProcess: Process? = null

    private val _snapshot = MutableStateFlow(MagpieHostSnapshot())
    val snapshot: StateFlow<MagpieHostSnapshot> = _snapshot.asStateFlow()

    private val _installState = MutableStateFlow(MagpieInstallState())
    val installState: StateFlow<MagpieInstallState> = _installState.asStateFlow()

    fun initialize(context: Context) {
        appContext = context.applicationContext
        MagpieRuntimeService.initialize(context.applicationContext)
    }

    fun isInstalling(): Boolean = _installState.value.running

    /**
     * 请求命中的本机 Magpie 网关未监听时按需拉起；并发请求共享同一轮启动，
     * 并在等待期间响应 [controller] 的取消信号，避免阻塞停止操作。
     */
    fun ensureStartedForRequest(controller: AgentRunController): MagpieActionResult {
        controller.throwIfCancelled()
        val app = appContext ?: return MagpieActionResult.Failed("HOST_UNINITIALIZED")
        return startCoordinator.awaitStart(controller) {
            AndroidAgentLogger.info("Magpie host action=auto_start outcome=requested")
            val result = start(app)
            when (result) {
                MagpieActionResult.Success ->
                    AndroidAgentLogger.info("Magpie host action=auto_start outcome=ready")
                is MagpieActionResult.Failed ->
                    AndroidAgentLogger.warn("Magpie host action=auto_start outcome=failed code=${result.code}")
            }
            result
        }
    }

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .callTimeout(2, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun isLocalMagpieEndpoint(url: HttpUrl): Boolean =
        url.host.lowercase() in setOf("127.0.0.1", "localhost", "::1") &&
            url.port == GATEWAY_PORT

    suspend fun refresh(context: Context): MagpieHostSnapshot = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        appContext = app
        val status = MagpieInstaller.readInstallStatus(app)
        val managedPid = MagpieStorage.managedPid(app)
        val reachable = probeGatewayReachable()
        val runState = when {
            managedPid != null -> MagpieRunState.RUNNING_MANAGED
            reachable -> MagpieRunState.RUNNING_EXTERNAL
            else -> MagpieRunState.STOPPED
        }
        val provider = runCatching { ProviderRepository.providerById(LOCAL_PROVIDER_ID) }.getOrNull()

        MagpieHostSnapshot(
            installed = status.installed,
            installedVersion = status.version,
            runState = runState,
            managedPid = managedPid,
            gatewayReachable = reachable,
            providerLinked = provider != null,
            providerEnabled = provider?.isEnabled == true,
            providerModelCount = provider?.models?.size ?: 0,
        ).also { _snapshot.value = it }
    }

    suspend fun start(context: Context): MagpieActionResult = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            appContext = app
            val current = refresh(app)
            if (current.gatewayReachable) {
                if (current.runState == MagpieRunState.RUNNING_MANAGED) {
                    MagpieRuntimeService.ensureStarted(app)
                }
                return@withContext MagpieActionResult.Success
            }
            current.managedPid?.let { pid ->
                return@withContext awaitGatewayReady(app, pid, process = null)
            }
            if (!current.installed) {
                return@withContext MagpieActionResult.Failed("NOT_INSTALLED")
            }
            if (ensureWebKey(app) == null) {
                return@withContext MagpieActionResult.Failed("WEB_KEY_FAILED")
            }

            _snapshot.value = current.copy(runState = MagpieRunState.STARTING)
            try {
                val logFile = MagpieStorage.logFile(app).apply { parentFile?.mkdirs() }
                MagpieStorage.clearPid(app)
                val builder = MagpieStorage.processBuilder(
                    context = app,
                    binary = MagpieStorage.binaryFile(app),
                    arguments = listOf("serve", "--web=$GATEWAY_HOST:$WEB_PORT"),
                    webKey = readWebKey(app),
                    pidFile = MagpieStorage.pidFile(app),
                )
                    .directory(app.filesDir)
                    .redirectErrorStream(true)
                    .redirectOutput(logFile)
                val process = try {
                    builder.start()
                } catch (throwable: Throwable) {
                    AndroidAgentLogger.warn(
                        "Magpie host action=start outcome=failed errorType=${throwable.javaClass.simpleName}",
                    )
                    refresh(app)
                    return@withContext MagpieActionResult.Failed("START_FAILED", throwable.message)
                }
                managedProcess = process
                val pid = awaitLaunchPid(app, process)
                if (pid == null) {
                    process.destroyForcibly()
                    MagpieStorage.clearPid(app)
                    refresh(app)
                    return@withContext MagpieActionResult.Failed("PID_FILE_FAILED")
                }
                awaitGatewayReady(app, pid, process)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { refresh(app) }
                throw cancelled
            }
        }
    }

    private suspend fun awaitGatewayReady(
        app: Context,
        pid: Long,
        process: Process?,
    ): MagpieActionResult {
        repeat(STARTUP_PROBE_ATTEMPTS) {
            if (probeGatewayReachable()) {
                AndroidAgentLogger.info("Magpie host action=start outcome=ready")
                MagpieRuntimeService.ensureStarted(app)
                refresh(app)
                return MagpieActionResult.Success
            }
            val alive = process?.isAlive == true || MagpieStorage.managedPid(app) != null
            if (!alive) {
                AndroidAgentLogger.warn("Magpie host action=start outcome=exited_early")
                refresh(app)
                return MagpieActionResult.Failed("EXITED_EARLY")
            }
            delay(STARTUP_PROBE_INTERVAL_MS)
        }
        val finalSnapshot = refresh(app)
        if (finalSnapshot.gatewayReachable) {
            MagpieRuntimeService.ensureStarted(app)
            AndroidAgentLogger.info("Magpie host action=start outcome=ready")
            return MagpieActionResult.Success
        }
        if (finalSnapshot.managedPid == null && process?.isAlive != true) {
            return MagpieActionResult.Failed("EXITED_EARLY")
        }
        AndroidAgentLogger.warn("Magpie host action=start outcome=startup_timeout pid=$pid")
        return MagpieActionResult.Failed("STARTUP_TIMEOUT")
    }

    private suspend fun awaitLaunchPid(app: Context, process: Process): Long? {
        repeat(STARTUP_PROBE_ATTEMPTS) {
            val pid = MagpieStorage.readPid(app)
            if (pid != null && MagpieStorage.isMagpieProcess(app, pid)) {
                return pid
            }
            if (!process.isAlive) return null
            delay(50)
        }
        return MagpieStorage.readPid(app)?.takeIf { MagpieStorage.isMagpieProcess(app, it) }
    }

    suspend fun stop(context: Context): MagpieActionResult = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            var allStopped = true
            val tracked = MagpieStorage.managedPid(app)
            val local = managedProcess
            if (local != null && local.isAlive) {
                local.destroy()
                if (!local.waitFor(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    local.destroyForcibly()
                    local.waitFor(1, TimeUnit.SECONDS)
                }
            }
            val initialPids = (MagpieStorage.magpieProcessIds(app) + listOfNotNull(tracked)).toSet()
            initialPids.forEach { pid ->
                if (MagpieStorage.isMagpieProcess(app, pid)) {
                    signalProcess(pid, "TERM")
                }
            }
            val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(STOP_TIMEOUT_SECONDS)
            while (initialPids.any { MagpieStorage.isMagpieProcess(app, it) } &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(50)
            }
            MagpieStorage.magpieProcessIds(app).forEach { pid ->
                signalProcess(pid, "KILL")
            }
            if (initialPids.any { MagpieStorage.isMagpieProcess(app, it) }) {
                initialPids.forEach { pid ->
                    if (MagpieStorage.isMagpieProcess(app, pid)) {
                        signalProcess(pid, "KILL")
                    }
                }
            }
            Thread.sleep(100)
            allStopped = MagpieStorage.magpieProcessIds(app).isEmpty()
            managedProcess = null
            MagpieStorage.clearPid(app)
            MagpieRuntimeService.stop(app)
            refresh(app)
            if (allStopped) {
                AndroidAgentLogger.info("Magpie host action=stop outcome=stopped")
                MagpieActionResult.Success
            } else {
                MagpieActionResult.Failed("STOP_FAILED")
            }
        }
    }

    private fun signalProcess(pid: Long, signal: String) {
        runCatching {
            ProcessBuilder("/system/bin/kill", "-$signal", pid.toString())
                .redirectErrorStream(true)
                .start()
                .waitFor(2, TimeUnit.SECONDS)
        }
    }

    fun startInstall(context: Context) {
        if (_installState.value.running) return
        val app = context.applicationContext
        val generation = _installState.value.generation + 1
        _installState.value = MagpieInstallState(
            running = true,
            progress = MagpieInstallProgress(MagpieInstallStage.CHECKING),
            generation = generation,
        )
        MagpieRuntimeService.startInstall(app)
        operationScope.launch {
            val wasRunning = withContext(Dispatchers.IO) {
                refresh(app).runState == MagpieRunState.RUNNING_MANAGED
            }
            if (wasRunning) stop(app)
            val result = try {
                MagpieInstaller(app).installOrUpdate { progress ->
                    _installState.update { it.copy(progress = progress) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                MagpieInstallResult.Failed(MagpieInstallStage.ACTIVATING)
            }
            if (wasRunning && result is MagpieInstallResult.Installed) {
                start(app)
            }
            _installState.value = MagpieInstallState(
                running = false,
                result = result,
                generation = generation,
            )
            refresh(app)
        }
    }

    suspend fun readLogs(context: Context): MagpieLogsResult = withContext(Dispatchers.IO) {
        val file = MagpieStorage.logFile(context.applicationContext)
        if (!file.isFile || file.length() == 0L) return@withContext MagpieLogsResult(ok = false)
        val text = runCatching { file.readText().takeLast(MAX_LOG_CHARS) }.getOrNull().orEmpty()
        MagpieLogsResult(ok = text.isNotBlank(), text = text)
    }

    /** 读取本机 Web 管理页访问地址（含内存态随机 key，不写日志或持久化记录）。 */
    suspend fun webAccessUrl(context: Context): String? = withContext(Dispatchers.IO) {
        val key = ensureWebKey(context.applicationContext) ?: return@withContext null
        "$WEB_UI_BASE_URL/?k=$key"
    }

    /** 轮换本机 Web 管理页访问密钥；若服务正在运行则自动重启使新密钥立即生效。 */
    suspend fun rotateWebKey(context: Context): MagpieActionResult {
        val app = context.applicationContext
        val wasManagedRunning = _snapshot.value.runState == MagpieRunState.RUNNING_MANAGED
        val rotated = withContext(Dispatchers.IO) {
            writeWebKey(app, generateWebKey())
        }
        if (!rotated) return MagpieActionResult.Failed("WEB_KEY_FAILED")
        if (wasManagedRunning) {
            stop(app)
            return start(app)
        }
        refresh(app)
        return MagpieActionResult.Success
    }

    /**
     * 一键接入或启用本机 Magpie 模型提供商，并在网关可达时自动同步模型目录。
     * 不污染 BuiltinProviders，用户已有协议、模型覆盖和自定义参数会被完整保留。
     */
    suspend fun ensureLocalProviderAndSync(context: Context): MagpieProviderSyncResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val existing = ProviderRepository.providerById(LOCAL_PROVIDER_ID)
        val provider = if (existing == null) {
            val created = OpenAiCompatibleProviderSetting(
                id = LOCAL_PROVIDER_ID,
                name = LOCAL_PROVIDER_NAME,
                baseUrl = GATEWAY_BASE_URL,
                sourceType = ProviderSourceTypes.MAGPIE,
                apiKey = LOCAL_API_KEY,
                isEnabled = true,
                isBuiltIn = false,
                endpointMode = OpenAiEndpointMode.RESPONSES,
            )
            ProviderRepository.addProvider(created)
        } else if (!existing.isEnabled) {
            ProviderRepository.updateProvider(existing.withEnabled(true))
            ProviderRepository.providerById(LOCAL_PROVIDER_ID) ?: existing
        } else {
            existing
        }

        val reachable = probeGatewayReachable()
        var syncedCount = provider.models.size
        var syncError = false
        if (reachable) {
            val catalogResult = RemoteModelFetcher.fetchCatalog(provider)
            if (catalogResult.isSuccess) {
                val catalog = catalogResult.getOrThrow()
                val adopted = catalog.models.mapTo(mutableSetOf()) { it.modelId }
                ModelRepository.syncRemoteCatalog(catalog, adoptedModelIds = adopted)
                syncedCount = ProviderRepository.providerById(LOCAL_PROVIDER_ID)?.models?.size ?: catalog.models.size
            } else {
                syncError = true
            }
        }
        RuntimeConfigRepository.syncToRemotePreferences()
        refresh(app)
        MagpieProviderSyncResult(
            providerId = provider.id,
            syncedModels = syncedCount,
            syncAttempted = reachable,
            syncError = syncError,
        )
    }

    private fun probeGatewayReachable(): Boolean = try {
        val request = Request.Builder()
            .url(GATEWAY_MODELS_URL)
            .header("Authorization", "Bearer $LOCAL_API_KEY")
            .get()
            .build()
        probeClient.newCall(request).execute().use { response ->
            response.isSuccessful
        }
    } catch (_: Throwable) {
        false
    }

    private suspend fun ensureWebKey(context: Context): String? {
        readWebKey(context)?.let { return it }
        val fresh = generateWebKey()
        return if (writeWebKey(context, fresh)) fresh else null
    }

    private suspend fun readWebKey(context: Context): String? = withContext(Dispatchers.IO) {
        val file = MagpieStorage.webKeyFile(context)
        if (!file.isFile) return@withContext null
        runCatching { file.readText().trim().takeIf(::isValidWebKey) }.getOrNull()
    }

    private suspend fun writeWebKey(context: Context, key: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = MagpieStorage.dataDir(context).apply { mkdirs() }
            val file = File(dir, ".web-key")
            file.writeText("$key\n")
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
            true
        }.getOrElse { throwable ->
            AndroidAgentLogger.warn(
                "Magpie host action=write_web_key outcome=failed errorType=${throwable.javaClass.simpleName}",
            )
            false
        }
    }

    private fun generateWebKey(): String {
        val bytes = ByteArray(WEB_KEY_BYTES)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun isValidWebKey(value: String): Boolean =
        value.length in 16..128 && value.all { it.isLetterOrDigit() || it in "-._~" }

    private const val STOP_TIMEOUT_SECONDS = 3L
}

/**
 * 合并并发的按需拉起请求：同一时间仅运行一轮启动，
 * 单个调用方取消时立即解除阻塞而不中断其他仍在等待的请求。
 */
internal class MagpieStartCoordinator(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val lock = Any()
    private var inFlight: CompletableFuture<MagpieActionResult>? = null

    fun awaitStart(
        controller: AgentRunController,
        starter: suspend () -> MagpieActionResult,
    ): MagpieActionResult {
        controller.throwIfCancelled()
        val future = synchronized(lock) {
            inFlight?.takeIf { !it.isDone } ?: launchStartLocked(starter)
        }
        val latch = CountDownLatch(1)
        future.whenComplete { _, _ -> latch.countDown() }
        val cancelBinding = controller.register { latch.countDown() }
        try {
            controller.throwIfCancelled()
            latch.await()
            controller.throwIfCancelled()
            return future.getNow(MagpieActionResult.Failed("START_FAILED"))
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw AgentRunCancelledException()
        } finally {
            cancelBinding.close()
        }
    }

    private fun launchStartLocked(
        starter: suspend () -> MagpieActionResult,
    ): CompletableFuture<MagpieActionResult> {
        val future = CompletableFuture<MagpieActionResult>()
        inFlight = future
        val job = scope.launch {
            val outcome = try {
                starter()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                AndroidAgentLogger.warn(
                    "Magpie host action=auto_start outcome=failed errorType=${throwable.javaClass.simpleName}",
                )
                MagpieActionResult.Failed("START_FAILED")
            }
            future.complete(outcome)
        }
        job.invokeOnCompletion {
            if (!future.isDone) {
                future.complete(MagpieActionResult.Failed("START_FAILED"))
            }
            synchronized(lock) {
                if (inFlight === future) inFlight = null
            }
        }
        return future
    }
}

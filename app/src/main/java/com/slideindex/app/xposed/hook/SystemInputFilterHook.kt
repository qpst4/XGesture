package com.slideindex.app.xposed.hook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import com.slideindex.app.xposed.HookParam
import com.slideindex.app.xposed.LibXposedMethodHook
import com.slideindex.app.xposed.LibXposedReflect
import com.slideindex.app.xposed.XposedLog
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import com.slideindex.app.xposed.hookMethod
import com.slideindex.app.xposed.takeover.SystemGestureTakeoverController
import com.slideindex.app.xposed.takeover.TakeoverSessionPolicy
import io.github.libxposed.api.XposedInterface
import java.io.File
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong

/**
 * 输入层接管：hook `InputManagerService.filterInputEvent`（EdgeX 同款路径）。
 *
 * 状态通道（广播接收器）与 hook 安装完全解耦、优先建立：任何一步失败都能通过
 * 状态响应回传到 app，避免"看着装上了但没生效、又查不到原因"的黑盒。
 *
 * **不变量：绝不调用 `InputManagerService.setInputFilter`。**
 *
 * 那个槽位全系统只有一个，无障碍开启时里面躺着的就是 `AccessibilityInputFilter`；
 * 换掉它会触发 `AccessibilityInputFilter.onUninstalled()` → `disableFeatures()` →
 * `AccessibilityManagerService.setMotionEventInjectors(null)`，把系统的无障碍手势注入器
 * 一并销毁。之后所有 `AccessibilityService.dispatchGesture` 都会在 system_server 里
 * 空等 `WAIT_INPUT_FILTER_INSTALL_TIMEOUT_MS`（1000ms）再失败——真机表现就是
 * 「点击穿透、悬浮指针、滑动等全部慢 1 秒或直接失效」。
 *
 * 因此接管只做三件事：
 * 1. 在策略层 `filterInputEvent` hook 上吞事件（第一层）；
 * 2. 在无障碍过滤器 `onInputEvent` hook 上再吞一次（第二层，兜 ROM 差异）；
 * 3. 过滤开关只「补 true」，任何情况下不主动关（关掉同样会让无障碍注入失效）。
 */
class SystemInputFilterHook(
  private val moduleApkPath: () -> String? = { null },
  private val onConfigBroadcast: (String?) -> Unit = {},
) {
  @Volatile
  private var systemContext: Context? = null

  @Volatile
  private var currentClassLoader: ClassLoader? = null

  @Volatile
  private var xposedInterface: XposedInterface? = null

  @Volatile
  private var controller: SystemGestureTakeoverController? = null

  @Volatile
  private var receiverRegistered = false

  @Volatile
  private var filterHookInstalled = false

  @Volatile
  private var enableHookInstalled = false

  @Volatile
  private var startHookInstalled = false

  @Volatile
  private var inputManagerService: Any? = null

  @Volatile
  private var enableApplier: ((Boolean) -> Unit)? = null

  /**
   * 第二层拦截：hook 无障碍过滤器自身的入口（`AccessibilityInputFilter.onInputEvent`）。
   *
   * 为什么需要：`filterInputEvent` 这层依赖 ROM 把事件交给策略过滤器，个别 ROM 会先被更早的
   * 手势通道拿走；再挂一层在无障碍过滤器内部，屏蔽就不依赖单一链路。
   *
   * 关键：两层都只"拦事件"，谁都不碰输入过滤器的槽位（原因见 [install] 顶部注释）。
   */
  @Volatile
  private var accessibilityHookInstalled = false

  /** 类/方法在 ROM 上不存在时置位，避免每次状态请求都重试并刷日志。 */
  @Volatile
  private var accessibilityHookUnavailable = false

  /** 两层 hook 会看到同一条事件：按事件时间戳去重，避免同一条被处理两次。 */
  private val dedupeLock = Any()
  private var lastHandledEventTime = -1L
  private var lastHandledAction = -1
  private var lastHandledAtMs = 0L

  private val moduleErrors: MutableList<String> = Collections.synchronizedList(mutableListOf())
  private val eventsSeen = AtomicLong()
  private val eventsSwallowed = AtomicLong()
  private val eventsPassed = AtomicLong()
  private var applyingEnable = false
  private val mainHandler = Handler(Looper.getMainLooper())
  private val reservedEdgeHook = SystemReservedEdgeHook { message -> XposedLog.w(TAG, message) }
  private var bridgeReceiver: BroadcastReceiver? = null
  @Volatile private var retired = false

  /** 热重载前断开旧代的系统回调，避免旧 receiver 继续回报已经卸载的 Hook。 */
  fun detach() {
    retired = true
    reservedEdgeHook.detach()
    mainHandler.removeCallbacksAndMessages(null)
    bridgeReceiver?.let { receiver -> runCatching { systemContext?.unregisterReceiver(receiver) } }
    bridgeReceiver = null
    receiverRegistered = false
    controller?.close()
    controller = null
    // 不释放、不替换输入过滤器：槽位自始至终归系统（无障碍）所有，见类注释。
    // 旧实现这里会 setInputFilter(null)，同样会把无障碍过滤器一起摘掉。
    xposedInterface = null
  }

  /**
   * 建立状态通道（广播接收器）。
   *
   * `onSystemServerStarting` 阶段 ActivityManagerService 往往还没就绪，
   * 此时 `registerReceiver` 会因 IActivityManager 为 null 抛 NPE，因此按固定间隔重试。
   */
  fun registerStatusChannel(classLoader: ClassLoader) {
    currentClassLoader = classLoader
    if (receiverRegistered) return
    attemptReceiverRegistration(classLoader, attempt = 0)
  }

  private fun attemptReceiverRegistration(classLoader: ClassLoader, attempt: Int) {
    if (retired) return
    if (receiverRegistered) return
    runCatching {
      val context = systemContext ?: resolveSystemContext(classLoader)
        ?: throw IllegalStateException("system context unavailable")
      systemContext = context
      registerBridgeReceiver(context)
      receiverRegistered = true
    }.onSuccess {
      XposedLog.i(TAG, "Takeover status channel registered in system_server")
      // 注册成功后再补齐：模块可能错过了 app 启动时的配置广播。
      mainHandler.post {
        ensureController()?.let { controller ->
          controller.requestSnapshotIfNeeded()
          syncFilterEnabled(controller)
        }
      }
    }.onFailure { throwable ->
      if (attempt >= MAX_RECEIVER_REGISTER_ATTEMPTS) {
        recordModuleError(describe("receiver", throwable))
      } else {
        mainHandler.postDelayed(
          { attemptReceiverRegistration(classLoader, attempt + 1) },
          RECEIVER_REGISTER_RETRY_MS,
        )
      }
    }
  }

  fun recordModuleError(message: String) {
    moduleErrors.add(message)
    XposedLog.w(TAG, message)
  }

  fun install(xposed: XposedInterface, classLoader: ClassLoader): List<XposedInterface.HookHandle> {
    if (retired) return emptyList()
    xposedInterface = xposed
    currentClassLoader = classLoader
    if (!receiverRegistered) {
      registerStatusChannel(classLoader)
    }
    val takeoverController = ensureController()
      ?: run {
        recordModuleError("controller: unavailable")
        return emptyList()
      }

    val handles = mutableListOf<XposedInterface.HookHandle>()
    reservedEdgeHook.setSnapshot(takeoverController.snapshot())
    runCatching { handles += reservedEdgeHook.install(xposed, classLoader) }
      .onFailure { recordModuleError(describe("reservedEdges", it)) }
    val imsClass = LibXposedReflect.findClassIfExists(
      "com.android.server.input.InputManagerService",
      classLoader,
    )
    if (imsClass == null) {
      recordModuleError("ims: InputManagerService not found")
      return handles
    }
    // 热重载发生时 IMS.start 已执行过，不能再等启动回调提供实例。
    if (inputManagerService == null) {
      inputManagerService = runCatching {
        val serviceManager = LibXposedReflect.findClass("android.os.ServiceManager", classLoader)
        LibXposedReflect.callStaticMethod(serviceManager, "getService", "input")
          ?.takeIf { imsClass.isInstance(it) }
      }.getOrNull()
    }
    if (!enableHookInstalled) {
      runCatching { handles += hookFilterEnable(xposed, imsClass, classLoader, takeoverController) }
        .onSuccess { enableHookInstalled = true }
        .onFailure { recordModuleError(describe("enableFilter", it)) }
    }
    if (!filterHookInstalled) {
      runCatching { handles += hookFilterInputEvent(xposed, imsClass, takeoverController) }
        .onSuccess { filterHookInstalled = true }
        .onFailure { recordModuleError(describe("filterInputEvent", it)) }
    }
    if (!startHookInstalled) {
      runCatching { handles += hookStart(xposed, imsClass, takeoverController) }
        .onSuccess { startHookInstalled = true }
        .onFailure { recordModuleError(describe("start", it)) }
    }
    if (!accessibilityHookInstalled && !accessibilityHookUnavailable) {
      runCatching { hookAccessibilityFilter(xposed, classLoader, takeoverController) }
        .onSuccess { newHandles ->
          handles += newHandles
          accessibilityHookInstalled = newHandles.isNotEmpty()
        }
        .onFailure { recordModuleError(describe("accessibilityFilter", it)) }
    }
    XposedLog.i(
      TAG,
      "System input filter hook installed: a11y=${accessibilityHookInstalled} " +
        "enable=$enableHookInstalled start=$startHookInstalled receiver=$receiverRegistered " +
        "hooks=${handles.size}",
    )
    return handles
  }

  /** 状态请求到达时按需重试未完成的步骤（例如首次安装部分失败）。 */
  private fun retryInstallIfNeeded() {
    if (filterHookInstalled && enableHookInstalled && startHookInstalled && receiverRegistered &&
      (accessibilityHookInstalled || accessibilityHookUnavailable) &&
      (reservedEdgeHook.isInstalled || controller?.snapshot()?.hasReservedAreas() != true)
    ) return
    val xposed = xposedInterface ?: return
    val classLoader = currentClassLoader ?: return
    install(xposed, classLoader)
  }

  private fun ensureController(): SystemGestureTakeoverController? {
    controller?.let { return it }
    val context = systemContext ?: return null
    return SystemGestureTakeoverController(context) { message -> XposedLog.i(TAG, message) }
      .also { controller = it }
  }

  private fun describe(step: String, throwable: Throwable): String =
    "$step: ${throwable.javaClass.simpleName}: ${throwable.message}"

  private fun hookFilterEnable(
    xposed: XposedInterface,
    imsClass: Class<*>,
    classLoader: ClassLoader,
    takeoverController: SystemGestureTakeoverController,
  ): List<XposedInterface.HookHandle> {
    val handles = mutableListOf<XposedInterface.HookHandle>()
    handles += hookEnableLikeMethod(xposed, imsClass, takeoverController, "ims")
    handles += hookEnableLikeMethod(
      xposed,
      LibXposedReflect.findClassIfExists(
        "com.android.server.input.NativeInputManagerService\$NativeImpl",
        classLoader,
      ),
      takeoverController,
      "native",
    )

    // 这里**不再**装「转发过滤器」。
    //
    // 旧实现为压过 SystemUI 的手势监听通道，用 `setInputFilter(proxy)` 抢走了全系统唯一的
    // 输入过滤器槽位；代价是无障碍的 `AccessibilityInputFilter` 被 uninstall，手势注入器
    // 被销毁，所有 `dispatchGesture` 空等 1000ms 后失败（点穿/指针/滑动全废）。
    // 现在改由第二层 `AccessibilityInputFilter.onInputEvent` hook 兜住同样的场景，
    // 槽位始终留给系统自己。

    return handles
  }

  /**
   * 第一层（已验证有效）：在 Java 回调入口丢弃被接管的事件。
   *
   * 该路径不依赖 `mInputFilter` 是谁——即使系统或无障碍把过滤器换掉，这里依然能拦住窗口派发。
   */
  private fun hookFilterInputEvent(
    xposed: XposedInterface,
    imsClass: Class<*>,
    takeoverController: SystemGestureTakeoverController,
  ): List<XposedInterface.HookHandle> {
    val methods = imsClass.declaredMethods.filter { it.name == FILTER_INPUT_EVENT }
    if (methods.isEmpty()) throw IllegalStateException("filterInputEvent not found")
    return methods.map { method ->
      xposed.hookMethod(
        method,
        object : LibXposedMethodHook() {
          override fun beforeHookedMethod(param: HookParam) {
            val event = param.arg(0) as? MotionEvent ?: return
            val policyFlags = (param.arg(1) as? Int) ?: 0
            if (!decideSwallow(event, policyFlags, takeoverController)) return
            param.returnEarly = true
            param.result = false
          }
        },
        id = "xgesture_input_filter_event_${method.parameterTypes.joinToString { it.simpleName }}",
      )
    }
  }

  /**
   * 第二层：在无障碍过滤器内部再拦一次（`AccessibilityInputFilter.onInputEvent`）。
   *
   * 这层不碰过滤器槽位，只是"事件进来时先问一句要不要吞"，所以不会破坏手势注入。
   * 找不到类（老 ROM / 被裁剪）时返回空列表，由第一层独立工作。
   */
  private fun hookAccessibilityFilter(
    xposed: XposedInterface,
    classLoader: ClassLoader,
    takeoverController: SystemGestureTakeoverController,
  ): List<XposedInterface.HookHandle> {
    val filterClass = LibXposedReflect.findClassIfExists(
      "com.android.server.accessibility.AccessibilityInputFilter",
      classLoader,
    ) ?: run {
      accessibilityHookUnavailable = true
      XposedLog.w(TAG, "a11yFilter: AccessibilityInputFilter not found, second layer disabled")
      return emptyList()
    }
    val methods = filterClass.declaredMethods.filter {
      it.name == ACCESSIBILITY_ON_INPUT_EVENT && it.parameterCount == 2
    }
    if (methods.isEmpty()) {
      accessibilityHookUnavailable = true
      XposedLog.w(TAG, "a11yFilter: onInputEvent not found, second layer disabled")
      return emptyList()
    }
    return methods.map { method ->
      xposed.hookMethod(
        method,
        object : LibXposedMethodHook() {
          override fun beforeHookedMethod(param: HookParam) {
            val event = param.arg(0) as? MotionEvent ?: return
            val policyFlags = (param.arg(1) as? Int) ?: 0
            if (!decideSwallow(event, policyFlags, takeoverController)) return
            // void 方法：只跳过原实现，不需要结果值。
            param.returnEarly = true
          }
        },
        id = "xgesture_a11y_filter_event_${method.parameterTypes.joinToString { it.simpleName }}",
      )
    }
  }

  /**
   * 两层 hook 共用的吞/放判定。
   *
   * 两层看到的可能是**同一条**事件（第一层放行后，事件继续流进无障碍过滤器），因此按
   * `eventTime + action` 去重：同一条只问一次，第二次直接按"放行"处理，避免重复转发。
   */
  private fun decideSwallow(
    event: MotionEvent,
    policyFlags: Int,
    takeoverController: SystemGestureTakeoverController,
  ): Boolean {
    val action = event.actionMasked
    synchronized(dedupeLock) {
      val now = SystemClock.uptimeMillis()
      if (event.eventTime == lastHandledEventTime && action == lastHandledAction &&
        now - lastHandledAtMs < DEDUPE_WINDOW_MS
      ) {
        return false
      }
      lastHandledEventTime = event.eventTime
      lastHandledAction = action
      lastHandledAtMs = now
    }
    eventsSeen.incrementAndGet()
    if (!takeoverController.handleEvent(event, policyFlags)) {
      eventsPassed.incrementAndGet()
      return false
    }
    eventsSwallowed.incrementAndGet()
    return true
  }

  private fun hookEnableLikeMethod(
    xposed: XposedInterface,
    target: Class<*>?,
    takeoverController: SystemGestureTakeoverController,
    idSuffix: String,
  ): List<XposedInterface.HookHandle> {
    target ?: return emptyList()
    val methods = target.declaredMethods.filter { it.name == SET_INPUT_FILTER_ENABLED }
    return methods.map { method ->
      xposed.hookMethod(
        method,
        object : LibXposedMethodHook() {
          override fun afterHookedMethod(param: HookParam) {
            if (applyingEnable) return
            if (!takeoverController.hasEnabledGroups()) return
            // 期望开启时若被别的组件关掉，这里补回一次。
            applyFilterEnabled(true)
          }
        },
        id = "xgesture_input_filter_enable_${idSuffix}_${
          method.parameterTypes.joinToString { it.simpleName }
        }",
      )
    }
  }

  private fun hookStart(
    xposed: XposedInterface,
    imsClass: Class<*>,
    takeoverController: SystemGestureTakeoverController,
  ): List<XposedInterface.HookHandle> {
    val methods = imsClass.declaredMethods.filter { it.name == "start" && it.parameterCount == 0 }
    return methods.map { method ->
      xposed.hookMethod(
        method,
        object : LibXposedMethodHook() {
          override fun afterHookedMethod(param: HookParam) {
            inputManagerService = param.thisObject
            mainHandler.post {
              takeoverController.requestSnapshotIfNeeded()
              takeoverController.ensureBridgeBound()
              syncFilterEnabled(takeoverController)
            }
          }
        },
        id = "xgesture_input_filter_start",
      )
    }
  }

  private fun registerBridgeReceiver(context: Context) {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(receiverContext: Context?, intent: Intent?) {
        if (retired) return
        val takeoverController = controller
        when (intent?.action) {
          ModuleHookBridgeContract.ACTION_CONFIG_CHANGED -> {
            val configJson = intent.getStringExtra(ModuleHookBridgeContract.EXTRA_CONFIG_JSON)
            ensureController()?.onConfigBroadcast(configJson)
            // 剪贴板白名单的 reader 不会自己收广播（它的 HookConfigReader 只被这里转手才会更新），
            // 漏掉这一行 = 白名单只能靠磁盘那份旧快照，用户后加的包永远不生效。
            ClipboardWhitelistHook.onConfigBroadcast(configJson)
            onConfigBroadcast(configJson)
            persistSystemSnapshot(configJson)
            ensureController()?.let { syncFilterEnabled(it) }
          }
          ModuleHookBridgeContract.ACTION_MODULE_STATUS_REQUEST -> {
            retryInstallIfNeeded()
            // 顺带拉一次配置：app 先于模块启动时会错过变更广播。
            ensureController()?.requestSnapshotIfNeeded()
            sendStatusResponse(context)
          }
          ModuleHookBridgeContract.ACTION_HOST_STATE_CHANGED -> {
            // app 侧 overlay 宿主就绪/失活：就绪时立刻重绑，失活时立刻收掉吞流会话。
            ensureController()?.onHostStateChanged(
              intent.getBooleanExtra(ModuleHookBridgeContract.EXTRA_HOST_READY, false),
            )
          }
          Intent.ACTION_SCREEN_OFF -> {
            takeoverController?.endActiveSession(TakeoverSessionPolicy.REASON_RESET)
          }
          Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
            ensureController()?.requestSnapshotIfNeeded()
            ensureController()?.let { syncFilterEnabled(it) }
          }
        }
      }
    }
    val filter = IntentFilter().apply {
      addAction(ModuleHookBridgeContract.ACTION_CONFIG_CHANGED)
      addAction(ModuleHookBridgeContract.ACTION_MODULE_STATUS_REQUEST)
      addAction(ModuleHookBridgeContract.ACTION_HOST_STATE_CHANGED)
      addAction(Intent.ACTION_SCREEN_OFF)
      addAction(Intent.ACTION_SCREEN_ON)
      addAction(Intent.ACTION_USER_PRESENT)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    bridgeReceiver = receiver
  }

  /**
   * 模块侧也持久化一份到 `/data/system`（system_server 有写权限，电话进程没有）。
   *
   * 为什么需要：磁盘兜底顺序是「app 外部快照 → app 设备保护目录 → 这份遗留快照」，
   * 而前两份在部分 ROM（实测 Flyme/Android 16）system_server 读不到 —— 外部目录被 FUSE 拒、
   * 设备保护目录是 app 私有。于是这份遗留快照就成了冷启动唯一读得到的配置：
   * 不刷新它，模块重启后会一直用几天前那份旧名单（现象：白名单里只有自己）。
   */
  private fun persistSystemSnapshot(json: String?) {
    if (json.isNullOrBlank()) return
    runCatching {
      val dir = File(ModuleHookBridgeContract.SYSTEM_SNAPSHOT_DIR)
      if (!dir.isDirectory) dir.mkdirs()
      File(dir, ModuleHookBridgeContract.SNAPSHOT_FILE_NAME).writeText(json)
    }.onFailure { XposedLog.w(TAG, "persist system snapshot failed: ${it.message}") }
  }

  private fun sendStatusResponse(context: Context, attempt: Int = 0) {
    val report = buildStatusReport()
    // 桥在重连中、或 app 宿主刚随进程启动还没挂上时，稍等一下再回，避免 app 误判为故障。
    val waitForRecovery = report.detail.contains(SystemGestureTakeoverController.STATUS_BRIDGE_PENDING) ||
      report.detail.contains(SystemGestureTakeoverController.STATUS_HOST_NOT_READY)
    if (waitForRecovery && attempt < BRIDGE_WAIT_ATTEMPTS) {
      mainHandler.postDelayed(
        { sendStatusResponse(context, attempt + 1) },
        BRIDGE_WAIT_INTERVAL_MS,
      )
      return
    }
    runCatching {
      context.sendBroadcast(
        Intent(ModuleHookBridgeContract.ACTION_MODULE_STATUS_RESPONSE).apply {
          setPackage(ModuleHookBridgeContract.MODULE_PACKAGE)
          addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
          putExtra(ModuleHookBridgeContract.EXTRA_STATUS_ACTIVE, report.state == ACTIVE_STATE)
          putExtra(ModuleHookBridgeContract.EXTRA_STATUS_STATE, report.state)
          putExtra(ModuleHookBridgeContract.EXTRA_STATUS_DETAIL, report.detail)
        },
      )
    }.onFailure { XposedLog.w(TAG, "Status response failed: ${it.message}") }
  }

  private data class StatusReport(val state: String, val detail: String)

  /**
   * 状态串：`<state>:hook=ok,a11y=ok,enable=ok,start=ok,receiver=ok,controller=<detail>[,errors=...]`。
   *
   * 三态（同时随 [ModuleHookBridgeContract.EXTRA_STATUS_STATE] 回传）：
   *
   * - `ready`：接管**真的会生效**——hook 装齐、输入过滤器可用、且控制器已连上 app 事件桥并确认 app 宿主就绪。
   * - `armed`：模块本身装好了，但接管此刻不生效。`controller=` 段给出原因：
   *   `disabled`（三个开关全关）/ `bridge-pending`（事件桥没连上）/ `host-not-ready`（桥在但 app 宿主没起来）。
   * - `not-ready`：模块没装齐（hook / 状态通道缺失）。
   *
   * 旧实现把 `bridge-pending` 也算 `ready`，于是出现了「状态显示已就绪、实际一个事件都没接管」的假阳性。
   */
  private fun buildStatusReport(): StatusReport {
    val reservedRequested = controller?.snapshot()?.hasReservedAreas() == true
    val reservedEffective = reservedRequested && reservedEdgeHook.isEffective()
    val controllerDetail = when {
      reservedEffective && controller?.hasEnabledGroups() != true -> "ready:reserved-edges"
      else -> controller?.statusDetail() ?: CONTROLLER_NO_CONTROLLER
    }
    val errors = synchronized(moduleErrors) { moduleErrors.toList() }
    val steps = buildString {
      append("hook=").append(if (filterHookInstalled) "ok" else "fail")
      append(",a11y=").append(if (accessibilityHookInstalled) "ok" else "fail")
      append(",enable=").append(if (enableHookInstalled) "ok" else "fail")
      append(",start=").append(if (startHookInstalled) "ok" else "fail")
      append(",receiver=").append(if (receiverRegistered) "ok" else "fail")
      append(",controller=").append(controllerDetail)
      append(",events=").append(eventsSeen.get())
      append(",passed=").append(eventsPassed.get())
      append(",swallowed=").append(eventsSwallowed.get())
      // 模块代码版本 + 剪贴板白名单 hook 状态：app 侧据此判断"是不是覆盖安装后还没重启"。
      append(",code=").append(ModuleHookBridgeContract.MODULE_CODE_VERSION)
      moduleApkPath()?.let { append(",apk=").append(it) }
      append(",clip=").append(ClipboardWhitelistHook.installStatus)
      append(",reserved=").append(if (reservedEdgeHook.isInstalled) "ok" else "fail")
      // 模块当前生效的白名单大小：app 侧拿它和本地设置比对，不一致就是"配置没下发到 system_server"。
      append(",wl=").append(ClipboardWhitelistHook.activeWhitelist().size)
      if (errors.isNotEmpty()) {
        append(",errors=").append(errors.joinToString(" | "))
      }
    }
    val moduleArmed = filterHookInstalled &&
      enableHookInstalled &&
      startHookInstalled &&
      receiverRegistered
    // 吞流靠两层 Java hook（策略层 + 无障碍过滤器层），任意一层可用就算 transport 就绪。
    // 注意：不再有"转发过滤器"，槽位始终归系统。
    val transportReady = filterHookInstalled || accessibilityHookInstalled
    val reservedArmed = reservedRequested && reservedEdgeHook.isInstalled && receiverRegistered
    val takeoverActive = moduleArmed &&
      transportReady &&
      controllerDetail.startsWith(SystemGestureTakeoverController.STATUS_READY_PREFIX)
    val state = when {
      takeoverActive || (reservedArmed && reservedEffective) -> ACTIVE_STATE
      moduleArmed || reservedArmed -> ModuleHookBridgeContract.STATUS_STATE_ARMED
      else -> ModuleHookBridgeContract.STATUS_STATE_NOT_READY
    }
    return StatusReport(state = state, detail = "$state:$steps")
  }

  /**
   * 让 native 层的 InputFilter 开关与当前接管开关保持一致。
   *
   * **只补 true，绝不主动关**：这个开关是全局的，关掉会连无障碍自己的过滤器一起停掉，
   * 手势注入同样会失效。关接管时保持原样即可（过滤器在谁手里就谁用）。
   */
  private fun syncFilterEnabled(takeoverController: SystemGestureTakeoverController) {
    reservedEdgeHook.setSnapshot(takeoverController.snapshot())
    val ims = inputManagerService
    if (ims != null) {
      currentClassLoader?.let { resolveEnableApplier(ims, it) }
    }
    repairInputFilterSlotIfBroken()
    if (takeoverController.hasEnabledGroups()) applyFilterEnabled(true)
  }

  /**
   * 迁移/自愈：把被旧版本破坏的输入过滤器槽位修回来。
   *
   * 旧版本（模块代码版本 7 及以前）会把自己的「转发过滤器」装进唯一的槽位，无障碍过滤器因此
   * 被 uninstall、手势注入器被销毁。升级或热重载之后那个代理可能：
   * 1. 还留在槽里（`mInputFilter` 是 Java Proxy）；
   * 2. 被旧代码的 `detach()` 清成 null，但 AMS 仍认为自己装着过滤器（`mHasInputFilter=true`）。
   * 两种情况下 AMS 都不会自己重装，所以这里主动把它的过滤器对象装回去。
   *
   * 只在"槽里是我们那种 Proxy"或"槽空但 AMS 认为装着"时动手，正常状态（槽里就是无障碍过滤器）
   * 一律不碰。
   */
  private fun repairInputFilterSlotIfBroken() {
    val ims = inputManagerService ?: return
    val current = runCatching { LibXposedReflect.getObjectField(ims, "mInputFilter") }.getOrNull()
    val staleProxy = current != null && Proxy.isProxyClass(current.javaClass)
    if (current != null && !staleProxy) return
    val ams = resolveAccessibilityManagerService()
    if (ams == null) {
      XposedLog.w(TAG, "input filter repair skipped: ams unresolved")
      return
    }
    val amsFilter = runCatching { LibXposedReflect.getObjectField(ams, "mInputFilter") }.getOrNull()
    if (amsFilter == null) {
      XposedLog.w(TAG, "input filter repair skipped: amsFilter=null")
      return
    }
    val amsWantsFilter = runCatching {
      LibXposedReflect.getObjectField(ams, "mHasInputFilter") as? Boolean
    }.getOrNull()
    if (!staleProxy && amsWantsFilter != true) {
      XposedLog.w(TAG, "input filter repair skipped: current=null wantsFilter=$amsWantsFilter")
      return
    }
    runCatching {
      LibXposedReflect.callMethod(ims, "setInputFilter", amsFilter)
      XposedLog.i(TAG, "input filter slot repaired (staleProxy=$staleProxy wants=$amsWantsFilter)")
    }.onFailure { XposedLog.w(TAG, "repair input filter slot failed: ${it.message}") }
  }

  /** 取 system_server 里的 `AccessibilityManagerService` 实例。 */
  private fun resolveAccessibilityManagerService(): Any? {
    val loader = currentClassLoader ?: return null
    // 路径 1：AMS 自己就是发布在 ServiceManager 里的 binder（同进程会拿到真实对象）。
    runCatching {
      val serviceManager = LibXposedReflect.findClass("android.os.ServiceManager", loader)
      val service = LibXposedReflect.callStaticMethod(serviceManager, "getService", "accessibility")
      if (service != null && service.javaClass.name == AMS_CLASS) return service
      XposedLog.w(TAG, "ams via ServiceManager: unexpected class ${service?.javaClass?.name}")
    }.onFailure { XposedLog.w(TAG, "ams via ServiceManager failed: ${it.message}") }
    // 路径 2：LocalServices 里的包装器（AccessibilityManagerInternal -> LocalServiceImpl.mService）。
    runCatching {
      val internalClass = LibXposedReflect.findClassIfExists(
        "com.android.server.accessibility.AccessibilityManagerInternal",
        loader,
      ) ?: throw IllegalStateException("AccessibilityManagerInternal not found")
      val localServices = LibXposedReflect.findClass("android.util.LocalServices", loader)
      val localService = LibXposedReflect.callStaticMethod(localServices, "getService", internalClass)
        ?: throw IllegalStateException("LocalServices.getService returned null")
      runCatching { return LibXposedReflect.getObjectField(localService, "mService") }
      var clazz: Class<*>? = localService.javaClass
      while (clazz != null) {
        for (field in clazz.declaredFields) {
          runCatching {
            field.isAccessible = true
            val value = field.get(localService)
            if (value != null && value.javaClass.name == AMS_CLASS) return value
          }
        }
        clazz = clazz.superclass
      }
      throw IllegalStateException("AMS field not found in ${localService.javaClass.name}")
    }.onFailure { XposedLog.w(TAG, "ams via LocalServices failed: ${it.message}") }
    return null
  }

  private fun applyFilterEnabled(enabled: Boolean) {
    if (applyingEnable) return
    applyingEnable = true
    runCatching { enableApplier?.invoke(enabled) }
      .onFailure { XposedLog.w(TAG, "setInputFilterEnabled($enabled) failed: ${it.message}") }
    applyingEnable = false
  }

  /** 解析“启用/停用 InputFilter”的可用策略；只做能力探测，不改变当前状态。 */
  private fun resolveEnableApplier(ims: Any, classLoader: ClassLoader) {
    if (enableApplier != null) return

    ims.javaClass.declaredMethods
      .firstOrNull { it.name == SET_INPUT_FILTER_ENABLED && it.parameterCount == 1 }
      ?.let { method ->
        method.isAccessible = true
        enableApplier = { value -> method.invoke(ims, value) }
        XposedLog.i(TAG, "InputFilter strategy: InputManagerService.$SET_INPUT_FILTER_ENABLED")
        return
      }

    val native = runCatching { LibXposedReflect.getObjectField(ims, "mNative") }.getOrNull()
    val nativeMethod = native?.javaClass?.declaredMethods
      ?.firstOrNull { it.name == SET_INPUT_FILTER_ENABLED && it.parameterCount == 1 }
    if (native != null && nativeMethod != null) {
      nativeMethod.isAccessible = true
      enableApplier = { value -> nativeMethod.invoke(native, value) }
      XposedLog.i(TAG, "InputFilter strategy: NativeImpl.$SET_INPUT_FILTER_ENABLED")
      return
    }

    val legacyMethod = ims.javaClass.declaredMethods
      .firstOrNull { it.name == NATIVE_SET_INPUT_FILTER_ENABLED && it.parameterCount == 2 }
    if (legacyMethod != null) {
      legacyMethod.isAccessible = true
      val pointer = runCatching { readNativePtr(ims) }.getOrNull()
      if (pointer != null) {
        enableApplier = { value -> legacyMethod.invoke(null, pointer, value) }
        XposedLog.i(TAG, "InputFilter strategy: $NATIVE_SET_INPUT_FILTER_ENABLED")
        return
      }
    }
    recordModuleError("enableStrategy: none (android=${Build.VERSION.SDK_INT})")
  }

  private fun readNativePtr(ims: Any): Long {
    for (field in listOf("mPtr", "mNativePtr")) {
      val value = runCatching { LibXposedReflect.getLongField(ims, field) }.getOrNull()
      if (value != null && value != 0L) return value
    }
    throw NoSuchFieldException("mPtr")
  }

  private fun resolveSystemContext(classLoader: ClassLoader): Context? =
    runCatching {
      val activityThreadClass = LibXposedReflect.findClass("android.app.ActivityThread", classLoader)
      val currentActivityThread =
        LibXposedReflect.callStaticMethod(activityThreadClass, "currentActivityThread")
      LibXposedReflect.callMethod(currentActivityThread!!, "getSystemContext") as Context
    }.getOrNull()

  private companion object {
    const val TAG = "SlideIndexInputFilter"
    const val AMS_CLASS = "com.android.server.accessibility.AccessibilityManagerService"
    const val FILTER_INPUT_EVENT = "filterInputEvent"
    const val ACCESSIBILITY_ON_INPUT_EVENT = "onInputEvent"
    const val SET_INPUT_FILTER_ENABLED = "setInputFilterEnabled"
    const val NATIVE_SET_INPUT_FILTER_ENABLED = "nativeSetInputFilterEnabled"
    const val CONTROLLER_NO_CONTROLLER = "no-controller"
    const val ACTIVE_STATE = ModuleHookBridgeContract.STATUS_STATE_READY
    const val RECEIVER_REGISTER_RETRY_MS = 500L
    const val MAX_RECEIVER_REGISTER_ATTEMPTS = 40
    const val BRIDGE_WAIT_ATTEMPTS = 5
    const val BRIDGE_WAIT_INTERVAL_MS = 300L

    /** 两层 hook 的事件去重窗口：同一条事件在两层之间只相隔毫秒级。 */
    const val DEDUPE_WINDOW_MS = 1_000L
  }
}

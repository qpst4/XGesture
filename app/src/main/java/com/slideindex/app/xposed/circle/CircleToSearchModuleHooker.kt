package com.slideindex.app.xposed.circle

/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app: merged into the existing LibXposed module and config bridge.
 */

import android.content.Context
import android.content.res.Resources
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.slideindex.app.circle.CircleToSearchProtocol
import com.slideindex.app.circle.CircleToSearchTrigger
import com.slideindex.app.settings.CircleToSearchTriggerService
import com.slideindex.app.xposed.HookParam
import com.slideindex.app.xposed.LibXposedMethodHook
import com.slideindex.app.xposed.LibXposedReflect
import com.slideindex.app.xposed.XposedLog
import com.slideindex.app.xposed.bridge.HookConfigReader
import com.slideindex.app.xposed.bridge.ModuleHookCircleToSearchPolicy
import com.slideindex.app.xposed.hookMethod
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import kotlin.math.abs

/**
 * MiCTS 即圈即搜的 LSPosed 适配层。
 *
 * 系统框架：VIMS（VIS / CSHelper）与 ContextualSearchManagerService（CSService）。
 * 平台入口：小米小白条、长按 Home、魅族 SystemUI。
 * Google 进程：可选的 Build 字段伪装（只改该进程内读到的值）。
 *
 * 没读到显式快照时，平台 Hook 一律放行；只有 App 写入的 `circle_to_search` 段明确开启才生效。
 */
internal class CircleToSearchModuleHooker {
    private val configReader = HookConfigReader()
    private var xposed: XposedInterface? = null

    private var vimsContextualSearchKeyId = 0
    private var vimsContextualSearchPackageId = 0
    private var csmsContextualSearchPackageId = 0
    private var enforcePermission: Method? = null
    private var getContextualSearchPackageName: Method? = null

    private var homeContextField: Field? = null
    private var homeKeyCodeField: Field? = null
    private var navBarEventContextField: Field? = null
    private var miuiAppGetInstance: Method? = null
    private var navStubContext: WeakReference<Context>? = null
    private var navStubActionField: Field? = null
    private var navStubXField: Field? = null
    private var navStubInitXField: Field? = null
    private var navStubYField: Field? = null
    private var navStubInitYField: Field? = null

    private val navStubLongPress = Runnable {
        val policy = policy() ?: return@Runnable
        if (!policy.triggerByLongPressGesture) return@Runnable
        invokeTrigger(1, navStubContext?.get(), policy)
    }

    private fun policy(): ModuleHookCircleToSearchPolicy? =
        configReader.current()?.circleToSearch

    /** 接收 app 广播的最新快照，避免 system_server 在部分 ROM 上读不到磁盘快照。 */
    fun onConfigBroadcast(json: String?) {
        configReader.applyBroadcast(json)
    }

    private fun invokeTrigger(
        entryPoint: Int,
        context: Context?,
        policy: ModuleHookCircleToSearchPolicy,
    ) {
        runCatching {
            CircleToSearchTrigger.trigger(entryPoint, context, policy.vibrate)
        }.onFailure { error ->
            XposedLog.e(TAG, "trigger Circle to Search failed", error)
        }
    }

    fun installSystemHooks(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        this.xposed = xposed
        val handles = mutableListOf<XposedInterface.HookHandle>()
        val supported = CircleToSearchTriggerService.supported()
        if (CircleToSearchTriggerService.CS_HELPER in supported) {
            runCatching { handles += installVimsHook(xposed, classLoader) }
                .onFailure { XposedLog.e(TAG, "install VIMS hook failed", it) }
        }
        if (CircleToSearchTriggerService.CS_SERVICE in supported) {
            runCatching { handles += installContextualSearchHook(xposed, classLoader) }
                .onFailure { XposedLog.e(TAG, "install CSMS hook failed", it) }
        }
        return handles
    }

    // ---- system_server: VoiceInteractionManagerService (VIS / CSHelper) ----

    private fun installVimsHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val vimsStub = classLoader.loadClass(
            "com.android.server.voiceinteraction.VoiceInteractionManagerService\$VoiceInteractionManagerServiceStub",
        )
        val rString = classLoader.loadClass("com.android.internal.R\$string")
        vimsContextualSearchKeyId = rString
            .getField("config_defaultContextualSearchKey")
            .getInt(null)
        vimsContextualSearchPackageId = rString
            .getField("config_defaultContextualSearchPackageName")
            .getInt(null)
        val method = vimsStub.getDeclaredMethod(
            "showSessionFromSession",
            IBinder::class.java,
            Bundle::class.java,
            Int::class.javaPrimitiveType,
            String::class.java,
        )
        return listOf(
            xposed.hookMethod(
                method,
                object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? =
                        interceptShowSession(chain)
                },
            ),
        )
    }

    private fun interceptShowSession(chain: XposedInterface.Chain): Any? {
        val bundle = chain.getArg(1) as? Bundle ?: return chain.proceed()
        if (!bundle.getBoolean(CircleToSearchProtocol.TRIGGER_MARKER, false)) {
            return chain.proceed()
        }
        val snapshotPolicy = policy() ?: return chain.proceed()
        val service = CircleToSearchTriggerService.fromOrdinal(snapshotPolicy.triggerServiceOrdinal)
            ?: CircleToSearchTriggerService.VIS

        if (service == CircleToSearchTriggerService.CS_SERVICE) {
            val result = runCatching {
                Binder.clearCallingIdentity()
                startContextualSearch(
                    bundle.getInt(
                        CircleToSearchProtocol.ENTRY_POINT_KEY,
                        CircleToSearchProtocol.DEFAULT_ENTRY_POINT,
                    ),
                )
            }.onFailure { error ->
                XposedLog.e(TAG, "startContextualSearch failed", error)
            }
            // 与 MiCTS 一致：CSService 分支成功进入后不再交回原 VIMS 调用。
            if (result.isSuccess) return result.getOrNull() == true
            return chain.proceed()
        }

        val getStringHook = runCatching {
            Binder.clearCallingIdentity()
            xposed?.hookMethod(
                Resources::class.java.getDeclaredMethod("getString", Int::class.java),
                object : XposedInterface.Hooker {
                    override fun intercept(innerChain: XposedInterface.Chain): Any? {
                        return when (innerChain.getArg(0) as? Int) {
                            vimsContextualSearchKeyId ->
                                if (service != CircleToSearchTriggerService.VIS) "omni.entry_point" else ""
                            vimsContextualSearchPackageId -> CircleToSearchProtocol.GOOGLE_PACKAGE
                            else -> innerChain.proceed()
                        }
                    }
                },
            )
        }.onFailure { error ->
            XposedLog.e(TAG, "install Resources.getString hook failed", error)
        }.getOrNull()
        return try {
            chain.proceed()
        } finally {
            runCatching { getStringHook?.unhook() }
        }
    }

    // ---- system_server: ContextualSearchManagerService (CSService) ----

    private fun installContextualSearchHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val rString = classLoader.loadClass("com.android.internal.R\$string")
        csmsContextualSearchPackageId = rString
            .getField("config_defaultContextualSearchPackageName")
            .getInt(null)
        val systemServer = classLoader.loadClass("com.android.server.SystemServer")
        val deviceHasConfigString = systemServer.getDeclaredMethod(
            "deviceHasConfigString",
            Context::class.java,
            Int::class.javaPrimitiveType,
        )
        val csms = classLoader.loadClass(
            "com.android.server.contextualsearch.ContextualSearchManagerService",
        )
        enforcePermission = csms.getDeclaredMethod("enforcePermission", String::class.java)
        getContextualSearchPackageName = csms.getDeclaredMethod("getContextualSearchPackageName")
        return listOf(
            xposed.hookMethod(
                deviceHasConfigString,
                object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? {
                        return if ((chain.getArg(1) as? Int) == csmsContextualSearchPackageId) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }
                },
            ),
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun startContextualSearch(entryPoint: Int): Boolean {
        val hooks = mutableListOf<XposedInterface.HookHandle>()
        return runCatching {
            val module = xposed ?: error("xposed unavailable")
            val permissionMethod = enforcePermission ?: error("enforcePermission unavailable")
            val packageMethod = getContextualSearchPackageName
                ?: error("getContextualSearchPackageName unavailable")
            hooks += module.hookMethod(
                permissionMethod,
                object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? = null
                },
            )
            hooks += module.hookMethod(
                packageMethod,
                object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? =
                        CircleToSearchProtocol.GOOGLE_PACKAGE
                },
            )
            val icsmClass = Class.forName("android.app.contextualsearch.IContextualSearchManager")
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "contextual_search")
            val icsm = Class.forName("android.app.contextualsearch.IContextualSearchManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
            icsmClass
                .getDeclaredMethod("startContextualSearch", Int::class.javaPrimitiveType)
                .invoke(icsm, entryPoint)
        }.onFailure { error ->
            XposedLog.e(TAG, "invoke startContextualSearch failed", error)
        }.also {
            hooks.forEach { handle -> runCatching { handle.unhook() } }
        }.isSuccess
    }

    // ---- Xiaomi / Meizu platform entry points ----

    fun installLongPressHomeHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val ruleClass = classLoader.loadClass("com.android.server.policy.MiuiSingleKeyRule")
        homeContextField = ruleClass.getDeclaredField("mContext").apply { isAccessible = true }
        homeKeyCodeField = ruleClass.getDeclaredField("mKeyCode").apply { isAccessible = true }
        val handles = mutableListOf<XposedInterface.HookHandle>()
        handles += xposed.hookMethod(
            ruleClass.getDeclaredMethod("onLongPress", Long::class.javaPrimitiveType),
            object : LibXposedMethodHook() {
                override fun beforeHookedMethod(param: HookParam) {
                    val target = param.thisObject ?: return
                    val keyCode = runCatching { homeKeyCodeField?.getInt(target) }
                        .getOrNull() ?: return
                    if (keyCode != HOME_KEY_CODE) return
                    val snapshotPolicy = policy() ?: return
                    if (!snapshotPolicy.triggerByLongPressHome) return
                    val context = runCatching {
                        homeContextField?.get(target) as? Context
                    }.getOrNull()
                    invokeTrigger(1, context, snapshotPolicy)
                    param.returnEarly = true
                    param.result = null
                }
            },
        )
        handles += xposed.hookMethod(
            ruleClass.getDeclaredMethod("supportLongPress"),
            object : LibXposedMethodHook() {
                override fun beforeHookedMethod(param: HookParam) {
                    val target = param.thisObject ?: return
                    val keyCode = runCatching { homeKeyCodeField?.getInt(target) }
                        .getOrNull() ?: return
                    if (keyCode != HOME_KEY_CODE) return
                    val snapshotPolicy = policy() ?: return
                    if (!snapshotPolicy.triggerByLongPressHome) return
                    param.returnEarly = true
                    param.result = true
                }
            },
        )
        return handles
    }

    fun installMiuiLauncherHooks(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        fun attempt(block: () -> List<XposedInterface.HookHandle>): Boolean =
            runCatching(block)
                .onSuccess { handles += it }
                .onFailure { XposedLog.e(TAG, "MIUI Circle to Search hook failed", it) }
                .isSuccess

        val skipHookTouch =
            attempt { installNavStubGestureEventManagerHook(xposed, classLoader) } ||
                attempt { installInvokeOmniHook(xposed, classLoader) } ||
                attempt { installNavBarEventHelperHook(xposed, classLoader) }
        attempt { installNavStubViewHook(xposed, classLoader, skipHookTouch) }
        return handles
    }

    private fun installInvokeOmniHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val helperClass = classLoader.loadClass("com.miui.home.recents.cts.CircleToSearchHelper")
        val method = helperClass.getDeclaredMethod(
            "invokeOmni",
            Context::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        )
        return listOf(
            xposed.hookMethod(
                method,
                object : LibXposedMethodHook() {
                    override fun beforeHookedMethod(param: HookParam) {
                        val snapshotPolicy = policy() ?: return
                        if (!snapshotPolicy.triggerByLongPressGesture) return
                        val entryPoint = param.arg(2) as? Int ?: 1
                        val context = param.arg(0) as? Context
                        param.result = runCatching {
                            CircleToSearchTrigger.trigger(
                                entryPoint,
                                context,
                                snapshotPolicy.vibrate,
                            )
                        }.getOrDefault(false)
                        param.returnEarly = true
                    }
                },
            ),
        )
    }

    private fun installNavBarEventHelperHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val helperClass = classLoader.loadClass("com.miui.home.recents.cts.NavBarEventHelper")
        navBarEventContextField = helperClass.getDeclaredField("mContext").apply {
            isAccessible = true
        }
        return listOf(
            xposed.hookMethod(
                helperClass.getDeclaredMethod("onLongPress", MotionEvent::class.java),
                object : LibXposedMethodHook() {
                    override fun beforeHookedMethod(param: HookParam) {
                        val snapshotPolicy = policy() ?: return
                        if (!snapshotPolicy.triggerByLongPressGesture) return
                        val target = param.thisObject ?: return
                        val context = runCatching {
                            navBarEventContextField?.get(target) as? Context
                        }.getOrNull()
                        invokeTrigger(1, context, snapshotPolicy)
                        param.returnEarly = true
                        param.result = null
                    }
                },
            ),
        )
    }

    private fun installNavStubGestureEventManagerHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val managerClass = classLoader.loadClass(
            "com.miui.home.recents.gesture.NavStubGestureEventManager",
        )
        miuiAppGetInstance = runCatching {
            classLoader.loadClass("com.miui.home.launcher.Application")
                .getDeclaredMethod("getInstance")
                .apply { isAccessible = true }
        }.getOrNull()
        return listOf(
            xposed.hookMethod(
                managerClass.getDeclaredMethod("handleLongPressEvent"),
                object : LibXposedMethodHook() {
                    override fun beforeHookedMethod(param: HookParam) {
                        val snapshotPolicy = policy() ?: return
                        if (!snapshotPolicy.triggerByLongPressGesture) return
                        val context = runCatching {
                            miuiAppGetInstance?.invoke(null) as? Context
                        }.getOrNull()
                        invokeTrigger(1, context, snapshotPolicy)
                        param.returnEarly = true
                        param.result = null
                    }
                },
            ),
        )
    }

    private fun installNavStubViewHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
        skipHookTouch: Boolean,
    ): List<XposedInterface.HookHandle> {
        val navStubView = classLoader.loadClass("com.miui.home.recents.NavStubView")
        val handles = mutableListOf<XposedInterface.HookHandle>()
        runCatching {
            handles += xposed.hookMethod(
                navStubView.getDeclaredMethod("startRecentsAnimationPre"),
                object : LibXposedMethodHook() {
                    override fun beforeHookedMethod(param: HookParam) {
                        val snapshotPolicy = policy() ?: return
                        if (!snapshotPolicy.triggerByLongPressGesture) return
                        param.returnEarly = true
                        param.result = null
                    }
                },
            )
        }.onFailure { XposedLog.e(TAG, "hook NavStubView.startRecentsAnimationPre failed", it) }
        if (skipHookTouch) return handles
        // 与上游一致：旧版 NavStubView 自带 mCheckLongPress 时不再重复接管触摸。
        runCatching { navStubView.getDeclaredField("mCheckLongPress") }.onSuccess {
            throw IllegalStateException("mCheckLongPress exists")
        }
        navStubActionField = navStubView.getDeclaredField("mCurrAction").apply { isAccessible = true }
        navStubXField = navStubView.getDeclaredField("mCurrX").apply { isAccessible = true }
        navStubInitXField = navStubView.getDeclaredField("mInitX").apply { isAccessible = true }
        navStubYField = navStubView.getDeclaredField("mCurrY").apply { isAccessible = true }
        navStubInitYField = navStubView.getDeclaredField("mInitY").apply { isAccessible = true }
        handles += xposed.hookMethod(
            navStubView.getDeclaredMethod("onTouchEvent", MotionEvent::class.java),
            object : LibXposedMethodHook() {
                override fun afterHookedMethod(param: HookParam) {
                    val view = param.thisObject as? View ?: return
                    runCatching {
                        when (navStubActionField?.getInt(view)) {
                            0 -> view.postDelayed(
                                navStubLongPress,
                                ViewConfiguration.getLongPressTimeout().toLong(),
                            )
                            2 -> {
                                val moved = abs(
                                    (navStubXField?.getFloat(view) ?: 0f) -
                                        (navStubInitXField?.getFloat(view) ?: 0f),
                                ) > 4f || abs(
                                    (navStubYField?.getFloat(view) ?: 0f) -
                                        (navStubInitYField?.getFloat(view) ?: 0f),
                                ) > 4f
                                if (moved) view.removeCallbacks(navStubLongPress)
                            }
                            else -> view.removeCallbacks(navStubLongPress)
                        }
                    }.onFailure { error ->
                        XposedLog.e(TAG, "NavStubViewHooker onTouchEvent failed", error)
                    }
                }
            },
        )
        handles += xposed.hookMethod(
            navStubView.getDeclaredConstructor(Context::class.java),
            object : LibXposedMethodHook() {
                override fun afterHookedMethod(param: HookParam) {
                    val context = param.arg(0) as? Context ?: return
                    navStubContext = WeakReference(context)
                }
            },
        )
        return handles
    }

    fun installMeizuSystemUiHook(
        xposed: XposedInterface,
        classLoader: ClassLoader,
    ): List<XposedInterface.HookHandle> {
        val configClass = classLoader.loadClass(
            "com.flyme.systemui.navigationbar.actions.NavBarActionsConfig",
        )
        return listOf(
            xposed.hookMethod(
                configClass.getDeclaredMethod(
                    "helpStartAI",
                    Context::class.java,
                    String::class.java,
                ),
                object : LibXposedMethodHook() {
                    override fun beforeHookedMethod(param: HookParam) {
                        val snapshotPolicy = policy() ?: return
                        if (!snapshotPolicy.triggerByLongPressHome) return
                        val context = param.arg(0) as? Context
                        invokeTrigger(1, context, snapshotPolicy)
                        param.returnEarly = true
                        param.result = null
                    }
                },
            ),
        )
    }

    // ---- Google process ----

    fun applyGoogleDeviceSpoof(classLoader: ClassLoader) {
        val snapshotPolicy = policy() ?: return
        if (!snapshotPolicy.deviceSpoof) return
        val buildClass = classLoader.loadClass("android.os.Build")
        setBuildField(buildClass, "MANUFACTURER", snapshotPolicy.spoofManufacturer)
        setBuildField(buildClass, "BRAND", snapshotPolicy.spoofBrand)
        setBuildField(buildClass, "MODEL", snapshotPolicy.spoofModel)
        setBuildField(buildClass, "DEVICE", snapshotPolicy.spoofDevice)
        XposedLog.i(TAG, "Google device spoof applied: ${snapshotPolicy.spoofModel}")
    }

    private fun setBuildField(buildClass: Class<*>, name: String, value: String) {
        val field = buildClass.getDeclaredField(name).apply { isAccessible = true }
        field.set(null, value)
    }

    private companion object {
        const val TAG = "XGestureCircleToSearch"
        const val HOME_KEY_CODE = 3
    }
}

package com.slideindex.app.xposed

import android.os.Build
import android.util.Log
import com.slideindex.app.xposed.circle.CircleToSearchModuleHooker
import com.slideindex.app.xposed.hook.ClipboardWhitelistHook
import com.slideindex.app.xposed.hook.PermissionGranterHook
import com.slideindex.app.xposed.hook.SmsHandlerHook
import com.slideindex.app.xposed.hook.SmsProviderHook
import com.slideindex.app.xposed.hook.SystemInputFilterHook
import com.slideindex.app.xposed.hook.SystemInputInjectorHook
import com.slideindex.app.xposed.hook.otp.SmsPolicyRuntime
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam

class SlideIndexLibXposedModule : XposedModule() {
  private val reloadTargets = ModuleReloadTargets()
  private val smsHandlerHook = SmsHandlerHook()
  private val smsProviderHook = SmsProviderHook()
  private val systemInputInjectorHook = SystemInputInjectorHook()
  private val circleToSearchHooks = CircleToSearchModuleHooker()
  private val systemInputFilterHook = SystemInputFilterHook(
    moduleApkPath = { moduleApplicationInfo.sourceDir },
    onConfigBroadcast = { json -> circleToSearchHooks.onConfigBroadcast(json) },
  )
  private val permissionGranterHook = PermissionGranterHook()

  override fun onModuleLoaded(param: ModuleLoadedParam) {
    XposedLog.bind(this)
    log(
      Log.INFO,
      TAG,
      "onModuleLoaded process=${param.processName} systemServer=${param.isSystemServer} " +
        "framework=$frameworkName($frameworkVersionCode) api=$apiVersion",
    )
  }

  override fun onSystemServerStarting(param: SystemServerStartingParam) {
    reloadTargets.remember(ModuleReloadTargets.SYSTEM, param.classLoader)
    log(Log.INFO, TAG, "onSystemServerStarting")
    installSystemServerHooks(param.classLoader)
  }

  override fun onPackageLoaded(param: PackageLoadedParam) {
    if (param.packageName == PHONE_PACKAGE) {
      log(Log.INFO, TAG, "onPackageLoaded phone first=${param.isFirstPackage}")
    }
  }

  override fun onPackageReady(param: PackageReadyParam) {
    if (!param.isFirstPackage) return
    when (param.packageName) {
      PHONE_PACKAGE -> {
        reloadTargets.remember(PHONE_PACKAGE, param.classLoader)
        log(Log.INFO, TAG, "onPackageReady phone")
        installPackageHooks(PHONE_PACKAGE, param.classLoader)
      }
      TELEPHONY_PROVIDER_PACKAGE -> {
        reloadTargets.remember(TELEPHONY_PROVIDER_PACKAGE, param.classLoader)
        log(Log.INFO, TAG, "onPackageReady telephony provider")
        installPackageHooks(TELEPHONY_PROVIDER_PACKAGE, param.classLoader)
      }
      GOOGLE_PACKAGE -> {
        reloadTargets.remember(GOOGLE_PACKAGE, param.classLoader)
        log(Log.INFO, TAG, "onPackageReady Google")
        installPackageHooks(GOOGLE_PACKAGE, param.classLoader)
      }
      XIAOMI_HOME_PACKAGE, XIAOMI_GLOBAL_LAUNCHER_PACKAGE -> {
        reloadTargets.remember(param.packageName, param.classLoader)
        log(Log.INFO, TAG, "onPackageReady ${param.packageName}")
        installPackageHooks(param.packageName, param.classLoader)
      }
      MEIZU_SYSTEM_UI_PACKAGE -> if (Build.MANUFACTURER == "meizu") {
        reloadTargets.remember(MEIZU_SYSTEM_UI_PACKAGE, param.classLoader)
        log(Log.INFO, TAG, "onPackageReady Meizu SystemUI")
        installPackageHooks(MEIZU_SYSTEM_UI_PACKAGE, param.classLoader)
      }
    }
  }

  override fun onHotReloading(param: HotReloadingParam): Boolean {
    log(Log.INFO, TAG, "onHotReloading")
    param.setSavedInstanceState(reloadTargets.save())
    systemInputFilterHook.detach()
    systemInputInjectorHook.detach()
    SmsPolicyRuntime.detach()
    return true
  }

  override fun onHotReloaded(param: HotReloadedParam) {
    // 这是新模块实例；onModuleLoaded / onSystemServerStarting / onPackageReady 均不会重放。
    XposedLog.bind(this)
    reloadTargets.restore(param.savedInstanceState)
    val systemLoader = if (param.isSystemServer) reloadTargets.systemLoader(param.oldHookHandles) else null
    super.onHotReloaded(param)
    log(Log.INFO, TAG, "onHotReloaded process=${param.processName}")
    if (param.isSystemServer) {
      if (systemLoader == null) {
        log(Log.ERROR, TAG, "hot reload: system class loader unavailable")
      } else {
        reloadTargets.remember(ModuleReloadTargets.SYSTEM, systemLoader)
        installSystemServerHooks(systemLoader)
      }
    } else {
      reloadTargets.packageLoaders(param.processName).forEach { (target, loader) ->
        reloadTargets.remember(target, loader)
        installPackageHooks(target, loader)
      }
    }
  }

  private fun installSystemServerHooks(classLoader: ClassLoader) {
    // 状态通道最先建立：后续任何一步失败都能通过状态响应回传到 app，避免静默失败。
    runCatching { systemInputFilterHook.registerStatusChannel(classLoader) }
      .onFailure { log(Log.ERROR, TAG, "status channel failed: $it") }
    runCatching { systemInputInjectorHook.install(this, classLoader) }
      .onFailure { reportStepFailure("inputInjector", it) }
    runCatching { systemInputFilterHook.install(this, classLoader) }
      .onFailure { reportStepFailure("inputFilter", it) }
    runCatching { permissionGranterHook.install(this, classLoader) }
      .onFailure { reportStepFailure("permissionGranter", it) }
    runCatching { ClipboardWhitelistHook.install(this, classLoader) }
      .onFailure { reportStepFailure("clipboardWhitelist", it) }
    runCatching { circleToSearchHooks.installSystemHooks(this, classLoader) }
      .onFailure { log(Log.ERROR, TAG, "Circle to Search system hooks failed: $it") }
    if (Build.MANUFACTURER == "Xiaomi") {
      runCatching { circleToSearchHooks.installLongPressHomeHook(this, classLoader) }
        .onFailure { log(Log.ERROR, TAG, "Circle to Search long-press Home hook failed: $it") }
    }
  }

  private fun reportStepFailure(step: String, throwable: Throwable) {
    val message = "$step: ${throwable.javaClass.simpleName}: ${throwable.message}"
    systemInputFilterHook.recordModuleError(message)
    log(Log.ERROR, TAG, "system hook failed -> $message")
  }

  private fun installPhoneHooks(classLoader: ClassLoader) {
    SmsPolicyRuntime.register(ModuleHookBridgeContract.CHANNEL_PHONE, moduleApplicationInfo.sourceDir)
    smsHandlerHook.install(this, classLoader)
  }

  private fun installTelephonyProviderHooks(classLoader: ClassLoader) {
    SmsPolicyRuntime.register(ModuleHookBridgeContract.CHANNEL_TELEPHONY, moduleApplicationInfo.sourceDir)
    smsProviderHook.install(this, classLoader)
  }

  private fun installPackageHooks(packageName: String, classLoader: ClassLoader) {
    when (packageName) {
      PHONE_PACKAGE -> installPhoneHooks(classLoader)
      TELEPHONY_PROVIDER_PACKAGE -> installTelephonyProviderHooks(classLoader)
      GOOGLE_PACKAGE -> runCatching {
        circleToSearchHooks.applyGoogleDeviceSpoof(classLoader)
      }.onFailure { log(Log.ERROR, TAG, "Google device spoof failed: $it") }
      XIAOMI_HOME_PACKAGE, XIAOMI_GLOBAL_LAUNCHER_PACKAGE -> runCatching {
        circleToSearchHooks.installMiuiLauncherHooks(this, classLoader)
      }.onFailure { log(Log.ERROR, TAG, "MIUI launcher Circle to Search hooks failed: $it") }
      MEIZU_SYSTEM_UI_PACKAGE -> runCatching {
        circleToSearchHooks.installMeizuSystemUiHook(this, classLoader)
      }.onFailure { log(Log.ERROR, TAG, "Meizu SystemUI Circle to Search hook failed: $it") }
    }
  }

  companion object {
    private const val TAG = "SlideIndexXposed"
    private const val PHONE_PACKAGE = "com.android.phone"
    private const val TELEPHONY_PROVIDER_PACKAGE = "com.android.providers.telephony"
    private const val GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox"
    private const val XIAOMI_HOME_PACKAGE = "com.miui.home"
    private const val XIAOMI_GLOBAL_LAUNCHER_PACKAGE = "com.mi.android.globallauncher"
    private const val MEIZU_SYSTEM_UI_PACKAGE = "com.android.systemui"
    // 剪贴板白名单是单例：安装点和配置广播入口必须共用同一个 reader（见 ClipboardWhitelistHook）。
  }
}

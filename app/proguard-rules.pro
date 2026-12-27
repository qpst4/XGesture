# SlideIndex — R8 / ProGuard rules

# ---------------------------------------------------------------------------
# Debugging (keep line numbers in crash reports)
# ---------------------------------------------------------------------------
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature, InnerClasses, EnclosingMethod, Exceptions, *Annotation*

# ---------------------------------------------------------------------------
# Xposed / LSPosed module entry (LibXposed API 102)
# ---------------------------------------------------------------------------
-dontwarn io.github.libxposed.annotation.**
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-keep class com.slideindex.app.xposed.** { *; }
-keep class com.slideindex.app.autofill.** { *; }

-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**

# ---------------------------------------------------------------------------
# Kotlin coroutines
# ---------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# ---------------------------------------------------------------------------
# Jetpack Compose (rely on compiler-generated consumer rules; keep only runtime essentials)
-keep,allowobfuscation class androidx.compose.runtime.Composer { *; }
-keep,allowobfuscation class androidx.compose.runtime.ComposerImpl { *; }
-keep,allowobfuscation class androidx.compose.runtime.ComposerKt { *; }
-keepclassmembers class androidx.compose.runtime.** {
    <init>(...);
}
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}
-dontwarn androidx.compose.**

# ---------------------------------------------------------------------------
# DataStore Preferences (protobuf lite)
# ---------------------------------------------------------------------------
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class androidx.datastore.preferences.** {
    <fields>;
}
-dontwarn androidx.datastore.**

# ---------------------------------------------------------------------------
# WorkManager (Room WorkDatabase_Impl is reflectively constructed at startup)
# ---------------------------------------------------------------------------
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.InputMerger
-keep class androidx.work.impl.** { *; }
-keepclassmembers class androidx.work.impl.** {
    <init>(...);
}
-keep class com.slideindex.app.update.UpdateCheckWorker { *; }
-dontwarn androidx.work.**

# ---------------------------------------------------------------------------
# AndroidX App Startup (WorkManagerInitializer runs in InitializationProvider)
# ---------------------------------------------------------------------------
-keep class androidx.startup.** { *; }

# ---------------------------------------------------------------------------
# Shizuku
# ---------------------------------------------------------------------------
-keep class rikka.shizuku.** { *; }
-keep class dev.rikka.shizuku.** { *; }
-keep interface com.slideindex.app.shizuku.ITaskManagerService { *; }
-keep class com.slideindex.app.shizuku.** { *; }
-keep class com.slideindex.app.clipboard.monitor.** { *; }

# ---------------------------------------------------------------------------
# AIDL / Binder stubs
# ---------------------------------------------------------------------------
-keep class * implements android.os.IInterface { *; }
-keepclassmembers class * implements android.os.IInterface {
    public static ** CREATOR;
}

# ---------------------------------------------------------------------------
# Third-party libraries
# ---------------------------------------------------------------------------
-keep class com.github.skydoves.colorpicker.** { *; }
-keep class net.sourceforge.pinyin4j.** { *; }
-dontwarn net.sourceforge.pinyin4j.**

# Paddle OCR / ONNX Runtime
-keep class com.paddle.ocr.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn ai.onnxruntime.**
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Google ML Kit & Play Services
-keep class com.google.mlkit.** { *; }
-keep interface com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# ---------------------------------------------------------------------------
# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }
-keepclasseswithmembers class * {
    @dagger.* <methods>;
}
-keepclasseswithmembers class * {
    @javax.inject.* <fields>;
}
-keep class com.slideindex.app.SlideIndexApp { *; }
-keep class com.slideindex.app.privilege.root.TaskManagerRootDaemonMain {
    public static void main(java.lang.String[]);
}

-keep class * extends android.app.Activity { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keep class * extends android.content.ContentProvider { *; }

# ---------------------------------------------------------------------------
# Android framework types used by codecs & intents
# ---------------------------------------------------------------------------
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

-keepclassmembers enum com.slideindex.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---------------------------------------------------------------------------
# ShortCuts port: Shizuku loads UserService by class name
# ---------------------------------------------------------------------------
-keep class com.slideindex.app.shortcut.port.UserService { *; }
-keep interface com.slideindex.app.shortcut.port.IUserService { *; }
-keep class com.slideindex.app.shortcut.port.IUserService$Stub { *; }
-keep class com.slideindex.app.shortcut.port.IUserService$Stub$Proxy { *; }

# ---------------------------------------------------------------------------
# Wi-Fi 热点：android.net 下的 tethering AIDL 垫片（编译期用，运行期由系统同名类接管）
#
# 运行期解析到的是 boot classpath 里的系统类，所以这些垫片类名不能被 R8 重命名，
# 否则 TetheringOps 里的引用会指向一个运行时并不存在的重命名类。
# ---------------------------------------------------------------------------
-keep class android.net.ITetheringConnector { *; }
-keep class android.net.ITetheringEventCallback { *; }
-keep class android.net.IIntResultListener { *; }
-keep class android.net.TetheringRequestParcel { *; }
-keep class android.net.TetherStatesParcel { *; }
-keep class android.net.TetheringCallbackStartedParcel { *; }
-keep class android.net.TetheringInterface { *; }
-keep class android.net.TetheredClient { *; }
-keep class android.net.TetheringConfigurationParcel { *; }

# ---------------------------------------------------------------------------
# KeyMapper 原生 evdev_manager JNI 桥（libevdev_manager.so）
#
# 这套类只被 native 侧按名字调用（GetMethodID / GetFieldID / NewObject），
# Java/Kotlin 侧没有调用点，R8 会把它们当 unused 裁掉：
#   - SystemBridge.onLogMessage / onEvdevEvent / onGrabbedDevicesChanged /
#     onEvdevDevicesChanged / onEmergencyKillSystemBridge
#   - EvdevDeviceInfo / GrabbedDeviceHandle / GrabTargetKeyCode 的构造器与字段
# AGP 默认规则 -keepclasseswithmembernames,includedescriptorclasses 只保
# 「类名 + native 方法名 + 描述符里的类名」，保不住这些成员。
#
# 症状（1.85/1.86 复现）：release 包 initEvdevManager 抛 NoSuchMethodError，
# 随后二次 init 触发 Rust panic（"Log callback holder already initialized"），
# root 守护进程 SIGABRT。debug 包不裁剪，不复现。
# ---------------------------------------------------------------------------
-keep class io.github.sds100.keymapper.sysbridge.service.SystemBridge { *; }
-keep class io.github.sds100.keymapper.common.models.** { *; }
# libevdev_manager.so 重编译记录（GPL 合规 + 崩溃修复）

## 为什么要重编

`:task_manager_v*`（Shizuku/root 用户服务，`app_process` 拉起）每次启动都会崩一次：

```
Abort message: 'No pending exception expected: java.lang.ClassNotFoundException:
io.github.sds100.keymapper.common.models.GrabbedDeviceHandle'
```

根因在 KeyMapper 的 Rust 端：`evdev_jni_observer.rs` 在事件线程（`attach_current_thread_permanently`）
里用 `JNIEnv::find_class` 按名字反查 App 侧的模型类。该线程没有 App 的 ClassLoader，`FindClass`
必然走 bootstrap loader 失败；错误分支只 `error!` 后 return，**没有清掉 pending exception**，
ART 在后续 JNI 返回时直接 abort。上游 v4.7.2 仍是这段代码（与 v4.7.0 逐字节一致）。

仓库内没有原生源码，只有预编译的 `.so`，所以这次是回上游源码打补丁后重编。

## 上游来源

| 项 | 值 |
|---|---|
| 仓库 | [keymapperorg/KeyMapper](https://github.com/keymapperorg/KeyMapper) |
| 版本 | v4.7.2（2026-11-25） |
| 目录 | `evdev/src/main/rust/evdev_manager`（crate `main` 产出 `libevdev_manager.so`） |
| 许可 | GPL-3.0（见 `ATTRIBUTIONS.md`） |

## 补丁

```diff
diff --git "a/D:\\AndroidDev\\Projects\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/evdev_jni_observer.rs" "b/D:\\Downloads\\ABDM\\Compressed\\KeyMapper-develop\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/evdev_jni_observer.rs"
index fc3a54432..3feca864e 100644
--- "a/D:\\AndroidDev\\Projects\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/evdev_jni_observer.rs"
+++ "b/D:\\Downloads\\ABDM\\Compressed\\KeyMapper-develop\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/evdev_jni_observer.rs"
@@ -4,8 +4,8 @@ use evdev_manager_core::android::android_codes::AKEYCODE_UNKNOWN;
 use evdev_manager_core::android::keylayout::key_layout_map_manager::KeyLayoutMapManager;
 use evdev_manager_core::evdev_device_info::EvdevDeviceInfo;
 use evdev_manager_core::grabbed_device_handle::GrabbedDeviceHandle;
-use jni::objects::{GlobalRef, JValue};
-use jni::JavaVM;
+use jni::objects::{GlobalRef, JClass, JValue};
+use jni::{JNIEnv, JavaVM};
 use std::process;
 use std::sync::atomic::{AtomicBool, Ordering};
 use std::sync::{Arc, Mutex};
@@ -38,6 +38,10 @@ fn should_emergency_kill(
 pub struct EvdevJniObserver {
     jvm: Arc<JavaVM>,
     system_bridge: GlobalRef,
+    /// 加载期缓存的模型类。事件线程 attach 上来后没有 App 的 ClassLoader，
+    /// 在那里运行时 find_class 必然 CNFE（并留下未清除的 pending exception → ART abort）。
+    grabbed_handle_class: GlobalRef,
+    evdev_info_class: GlobalRef,
     key_layout_map_manager: Arc<KeyLayoutMapManager>,
     power_button_down_time: Mutex<Option<Instant>>,
 }
@@ -58,11 +62,28 @@ impl EvdevJniObserver {
     pub fn new(
         jvm: Arc<JavaVM>,
         system_bridge: GlobalRef,
+        env: &mut JNIEnv,
         key_layout_map_manager: Arc<KeyLayoutMapManager>,
     ) -> Self {
+        // 必须在 Java 线程上（initEvdevManager 里）解析一次并缓存成全局引用。
+        let grabbed_handle_class = env
+            .find_class("io/github/sds100/keymapper/common/models/GrabbedDeviceHandle")
+            .expect("Failed to find GrabbedDeviceHandle class");
+        let grabbed_handle_class = env
+            .new_global_ref(grabbed_handle_class)
+            .expect("Failed to cache GrabbedDeviceHandle class");
+        let evdev_info_class = env
+            .find_class("io/github/sds100/keymapper/common/models/EvdevDeviceInfo")
+            .expect("Failed to find EvdevDeviceInfo class");
+        let evdev_info_class = env
+            .new_global_ref(evdev_info_class)
+            .expect("Failed to cache EvdevDeviceInfo class");
+
         EvdevJniObserver {
             jvm,
             system_bridge,
+            grabbed_handle_class,
+            evdev_info_class,
             key_layout_map_manager,
             power_button_down_time: Mutex::new(None),
         }
@@ -108,15 +129,10 @@ impl EvdevJniObserver {
             .attach_current_thread_permanently()
             .expect("Failed to attach to JVM thread");

-        // Convert Vec<EvdevDeviceInfo> to Java array of GrabbedDeviceHandle
-        let handle_class =
-            match env.find_class("io/github/sds100/keymapper/common/models/GrabbedDeviceHandle") {
-                Ok(c) => c,
-                Err(e) => {
-                    error!("Failed to find GrabbedDeviceHandle class: {:?}", e);
-                    return;
-                }
-            };
+        // Convert Vec<EvdevDeviceInfo> to Java array of GrabbedDeviceHandle.
+        // 类在 init 时已缓存（见 EvdevJniObserver::new），这里不能再 find_class：
+        // 本线程没有 App 的 ClassLoader。
+        let handle_class = unsafe { JClass::from_raw(self.grabbed_handle_class.as_obj().as_raw()) };

         let array = match env.new_object_array(
             grabbed_devices.len() as i32,
@@ -241,15 +257,9 @@ impl EvdevJniObserver {
             .attach_current_thread_permanently()
             .expect("Failed to attach to JVM thread");

-        // Convert Vec<EvdevDeviceInfo> to Java array of EvdevDeviceInfo
-        let info_class =
-            match env.find_class("io/github/sds100/keymapper/common/models/EvdevDeviceInfo") {
-                Ok(c) => c,
-                Err(e) => {
-                    error!("Failed to find EvdevDeviceInfo class: {:?}", e);
-                    return;
-                }
-            };
+        // Convert Vec<EvdevDeviceInfo> to Java array of EvdevDeviceInfo.
+        // 同上：类来自 init 期缓存，不在事件线程 find_class。
+        let info_class = unsafe { JClass::from_raw(self.evdev_info_class.as_obj().as_raw()) };

         let array = match env.new_object_array(
             devices.len() as i32,
diff --git "a/D:\\AndroidDev\\Projects\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/jni_bridge.rs" "b/D:\\Downloads\\ABDM\\Compressed\\KeyMapper-develop\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/jni_bridge.rs"
index b4429c545..e4771d01d 100644
--- "a/D:\\AndroidDev\\Projects\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/jni_bridge.rs"
+++ "b/D:\\Downloads\\ABDM\\Compressed\\KeyMapper-develop\\KeyMapper-develop\\evdev\\src\\main\\rust\\evdev_manager\\jni\\src/jni_bridge.rs"
@@ -44,7 +44,7 @@ impl EvdevCallback for JniEvdevCallback {
 /// MUST only be called once in the lifetime of the process.
 #[no_mangle]
 pub extern "system" fn Java_io_github_sds100_keymapper_sysbridge_service_SystemBridge_initEvdevManager(
-    env: JNIEnv,
+    mut env: JNIEnv,
     this: JObject,
 ) {
     // Get the JavaVM
@@ -74,7 +74,7 @@ pub extern "system" fn Java_io_github_sds100_keymapper_sysbridge_service_SystemB

     // Initialize the JNI observer
     let key_layout_manager = KeyLayoutMapManager::get();
-    let observer = EvdevJniObserver::new(jvm_arc, system_bridge, key_layout_manager);
+    let observer = EvdevJniObserver::new(jvm_arc, system_bridge, &mut env, key_layout_manager);

     if JNI_OBSERVER.set(observer).is_err() {
         panic!("JNI observer already initialized");
```

改动要点：

1. `EvdevJniObserver` 增加两个 `GlobalRef`（`GrabbedDeviceHandle` / `EvdevDeviceInfo`）；
2. 在 `initEvdevManager` 这条 Java 线程路径上（`EvdevJniObserver::new`）解析一次并缓存；
3. 两个回调改用缓存，不再在事件线程 `find_class`；
4. `initEvdevManager` 的 `env` 改为 `mut` 以便传入构造函数。

## 构建

环境：Rust 1.96 + `cargo-ndk 4.1.2` + Android NDK **29.0.14206865**（r29），目标
`aarch64-linux-android` / `armv7-linux-androideabi`。

```powershell
# 1) 生成 libevdev 的 event-names.h（上游由 Gradle 任务跑，手工构建要自己来）
python make-event-names.py <ndk>/.../sysroot/usr/include/linux/input.h `
    <ndk>/.../sysroot/usr/include/linux/input-event-codes.h > event-names.h

# 2) 编译（输出到 out/{arm64-v8a,armeabi-v7a}/libevdev_manager.so）
cd evdev/src/main/rust/evdev_manager
cargo ndk -t arm64-v8a -t armeabi-v7a -o out build --release -p main

# 3) 覆盖本仓库
#    app/src/main/jniLibs/arm64-v8a/libevdev_manager.so
#    app/src/main/jniLibs/armeabi-v7a/libevdev_manager.so
```

补充说明：

- 上游 `evdev/build.rs` 写死查找 `ndk/27.3.13750724` 的 sysroot，本地用目录 junction
  指向 r29，未改源码；`.so` 只依赖 `liblog/libdl/libm/libc`，无需附带 `libevdev.so`。
- `.cargo/config.toml` 已带 `-Wl,-z,max-page-size=16384`，16 KB page 对齐无需额外参数。

## 验证

干净重装后连续冷启动，`logcat -b crash` 无 `task_manager_v*`；辅助进程稳定存活，
日志出现 `native evdev_manager engine ready`。

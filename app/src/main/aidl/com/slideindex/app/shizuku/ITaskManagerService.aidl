package com.slideindex.app.shizuku;

import com.slideindex.app.shizuku.IOnMultiTouchGesture;
import com.slideindex.app.shizuku.IOnPhysicalKeyGesture;
import com.slideindex.app.shizuku.ITouchInterruptionGuard;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface ITaskManagerService {
    void destroy() = 16777114;

    boolean removeTaskById(String taskId) = 1;
    String getFrontTaskId() = 2;
    String[] getTaskIdsForPackage(String packageName) = 3;
    String[] getRecentTaskPackages() = 4;
    boolean moveTaskToFreeWindow(String taskId, int windowingMode, int left, int top, int right, int bottom) = 5;
    int getApiVersion() = 6;
    String getFrontTaskPackage() = 7;
    boolean forceStopPackage(String packageName) = 8;
    String[] getPublishedShortcuts(String packageName) = 9;
    boolean startPublishedShortcut(String packageName, String shortcutId) = 10;
    /** Each row: package<TAB>shortcutId<TAB>label */
    String[] getAllPublishedShortcuts() = 18;
    /** Each row: taskId<TAB>identifier<TAB>title<TAB>topComponent */
    String[] getRecentTasks() = 11;
    boolean switchToTask(String taskId, String identifier, String topComponent) = 12;
    boolean showVoiceAssistant() = 13;
    boolean runShellCommand(in String[] cmd) = 14;
    /** Returns "exitCode\\n---\\noutput" */
    String runShellCommandOutput(in String[] cmd) = 15;
    /** Returns "exitCode\\n---\\noutput" */
    String runShellCommandLine(String command, boolean useRoot, boolean forceAdb) = 16;
    /** Whether root execution is available from the current Shizuku service. */
    boolean probeRootAvailable() = 17;
    /** PNG bytes for a published shortcut icon, or null when unavailable. */
    byte[] getShortcutIconBytes(String packageName, String shortcutId, int userId) = 19;

    /**
     * 开始多指手势观察（读 /dev/input/event*，只读，不拦截）。
     *
     * 观察线程跑在 shell 用户服务里；识别到一次手势就通过 [IOnMultiTouchGesture] 回传一条。
     * 重复调用会先停掉旧的观察器。返回 false 表示当前服务拿不到触摸设备（权限/设备异常）。
     */
    boolean startMultiTouchObservation(in IOnMultiTouchGesture callback, boolean pathPriority) = 20;

    void stopMultiTouchObservation() = 21;

    boolean isMultiTouchObservationRunning() = 22;

    /**
     * root 模式：RPC 无法传 binder callback，改为服务端入队、app 轮询取事件。
     *
     * 事件格式：`g:手势 ordinal:触点数` 或 `p:触点数:x,y;x,y|x,y`。
     */
    boolean startMultiTouchPolling(boolean pathPriority) = 23;

    String[] pollMultiTouchEvents() = 24;

    void stopMultiTouchPolling() = 25;

    /**
     * 横屏方向补偿：把触摸坐标在 service 侧统一旋转成「当前屏幕坐标」再识别。
     *
     * 对齐 GMD：旋转发生在入口，后面的滑动方向、路径录制/匹配、锚点就都自动一致，
     * 不需要在 app 侧逐个手势再翻译一次。rotation 为 Display.getRotation()；
     * 屏幕旋转变化时 app 会再次调用。旧版 service 没有这个接口，调用会失败，
     * app 侧回退到「panel 坐标 + 方向重映射」的旧行为。
     */
    void setMultiTouchDisplay(int rotation, int screenWidthPx, int screenHeightPx) = 26;

    /**
     * 手动覆盖触摸协议 / 设备。protocol = auto|type_a|type_b；devicePath 空串 = 自动。
     * 自动模式下观测器还会用真实事件流嗅探协议，这里的手动值优先级最高。
     */
    void setMultiTouchConfig(String protocol, String devicePath) = 27;

    /** 多指观察诊断（选中设备/协议/候选列表），设置页「诊断」展示用。 */
    String getMultiTouchDiagnostics() = 28;

    /**
     * 触摸设备候选列表，每行 `eventPath|name|protocol|width|height`。
     * 设置页「触摸设备」选择用；空数组表示还没枚举到。
     */
    String[] getTouchDevices() = 29;

    /**
     * Wi-Fi 热点状态：1 = 开，0 = 关，-1 = 读不到 / 不支持。
     *
     * 热点没有公开 API，只能在特权进程里问 `tethering` 服务。
     */
    int getTetheringState() = 30;

    /** 打开 / 关闭 Wi-Fi 热点；oneway，返回 true 只代表请求已发出。 */
    boolean setTetheringEnabled(boolean enable) = 31;

    /**
     * 全局触控的运行参数：
     * - area：保留参数，service 不再消费（区域判定已下沉到 app，每条手势自带区域）
     * - keyboardBehavior：0 = 键盘可见时禁用手势、1 = 仅在键盘上方活动、2 = 在所有区域启用
     * - borderPx：保留参数，service 不再消费
     *
     * 目前只有 keyboardBehavior 生效：观察器把本次触摸起点和键盘 insets 比一遍，
     * 不满足就不回调 app。旧版 service 没有这个方法，调用会失败，行为退化为「不判键盘」。
     */
    void setMultiTouchTrigger(int area, int keyboardBehavior, int borderPx) = 32;

    /**
     * 开始硬件物理按键手势观察（读 /dev/input/event*，只读，不拦截）。
     */
    boolean startPhysicalKeyObservation(in IOnPhysicalKeyGesture callback) = 33;

    void stopPhysicalKeyObservation() = 34;

    boolean isPhysicalKeyObservationRunning() = 35;

    boolean startPhysicalKeyPolling() = 36;

    String[] pollPhysicalKeyEvents() = 37;

    void stopPhysicalKeyPolling() = 38;

    String getPhysicalKeyDiagnostics() = 39;

    void updatePhysicalKeyTargets(in int[] mappedKeyCodes, in int[] doublePressKeyCodes) = 40;

    void updatePhysicalKeyCustomTargets(in int[] mappedKeyCodes, in int[] doublePressKeyCodes, in int[] singlePressKeyCodes) = 41;

    /**
     * 全局长按触摸流（getevent 原始管道）。
     */
    ParcelFileDescriptor openTouchStream(String token, IBinder owner) = 42;

    void closeTouchStream(String token) = 43;

    /**
     * 强行打断源应用触摸（注入 DOWN + CANCEL）。
     */
    boolean interruptTouchForDrag(String token, String sourcePackage, float x, float y, int displayId, long deadlineUptimeMs, in ITouchInterruptionGuard guard) = 44;

    /**
     * 以特权身份（shell / root）在指定 user 下启动应用，并带上 ActivityOptions。
     *
     * 这是「不弹 OEM 选择器 + 保留小窗 bounds / windowingMode」的唯一通道：
     * 公开的 `LauncherApps.startMainActivity(opts)` 会被 Flyme 当成第三方跳转拦下，
     * `am start` 又只有 `--windowingMode`、没有 bounds。服务端走
     * `ILauncherApps.startActivityAsUser`，调用方是 shell，两个问题都不存在。
     *
     * @param component `包名/Activity`（flattenToShortString 的格式）
     * @param options `ActivityOptions.toBundle()`
     */
    boolean startActivityInUser(String component, int userId, in Bundle options) = 45;

    /**
     * 原生触摸接管（evdev EVIOCGRAB + uinput 中继 + touch gate）。
     * 返回 Bundle: "stream" (ParcelFileDescriptor) + "session" (long)。
     */
    Bundle openNativeTouchTakeoverStream(in String[] devicePaths, boolean relayRequired, int sourceDeviceId, int detectedDisplayId, IBinder owner) = 46;

    void closeNativeTouchTakeoverStream() = 47;

    boolean configureNativeTouchGate(
        long session,
        long configGen,
        in int[] gates,
        int panelMinX,
        int panelMinY,
        int panelRangeX,
        int panelRangeY,
        int screenW,
        int screenH,
        int rotation,
        int edgeX,
        int edgeY
    ) = 48;

    boolean commitNativeTouchGate(long session, long ownerGen, int flag) = 49;

    boolean releaseNativeTouchGate(long session, long ownerGen, int expectedPointers) = 50;

    int getNativeTouchGateStatus(long session, long ownerGen) = 51;

    boolean setNativeTouchForwarding(long session, long ownerGen, boolean forward) = 52;

    void ackNativeTouchConsumer(long session, long ownerGen, long checkpoint) = 53;

    void failNativeTouchConsumer(long session, long ownerGen) = 54;

    int consumeAndSynchronizeNativeCancellation(long session, long ownerGen, int displayId, in int[] pointerIds) = 55;

    boolean cancelForwardedNativeTouch(long session, long ownerGen) = 56;

    void setNativeTouchGrabEnabled(boolean enabled) = 57;

    boolean isNativeTouchGrabbed() = 58;

    String getNativeTouchDiagnostics() = 59;

    /**
     * 分应用音量：只由特权服务（Shizuku UID 2000 / root）实现。
     *
     * 普通应用进程拿到的 AudioPlaybackConfiguration 会被匿名化：clientUid 被抹掉、
     * getPlayerProxy() 为空。因此枚举和写入都必须在 UserService 内完成。
     */
    String[] queryActiveAudioPackages() = 60;

    /** 设置单个应用音量（0..2），返回是否至少命中一个活跃播放配置。 */
    boolean applyPerAppVolume(String packageName, float volume) = 61;

    /** 用 app 侧持久化值重建服务端映射；每个元素为 `package<TAB>volume`。 */
    void replacePerAppVolumeEntries(in String[] entries) = 62;

    /** 清空映射并把当前活跃播放恢复为 1.0。 */
    void clearPerAppVolumes() = 63;
}

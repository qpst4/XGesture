# 剪贴板链接「悬浮胶囊」移植说明（LinkGo-X → XGesture）

> 需求：把 `D:\AndroidDev\Projects\LinkGo-X` 里「剪贴板后台监听」这套链路中的**悬浮胶囊**完整移植到本仓库。
> 本文记录：源实现位置、落点、保留了的交互、以及**明确没搬**的部分（本项目没有对应底座）。
> 落地日期：2026-12-12。

## 1. 源实现（LinkGo-X）

| 能力 | 源文件 | 说明 |
| :- | :- | :- |
| 胶囊浮层本体 | `app/src/main/java/com/moting/linkgo/overlay/ClipboardCapsuleOverlay.kt`（1166 行） | 手绘 Canvas 药丸 + 纵向阵列；长按拖动/吸附/落盘；水平甩出关闭；下滑「reverse」打开；点击直达；自动消失；IME 避让 |
| 触发链路 | `clipboard/ClipboardHandler.kt` `process()` / `showSingleUrlCapsule()` / `showMultiUrlCapsule()` | 提取 URL → 本地快预测 → 秒弹首帧 → 深解析短链原地刷新；多链接按 `maxMultiCapsuleCount` 阵列 |
| 实时活动通知 | `util/NotificationHelper.kt`（`LiveActivityData` / `show` / `scheduleDismiss`） | 标题=目标应用、正文=URL、按钮「直接跳转/进入选择/复制链接」、自动撤回、Android 16 实时活动晋升 |
| 设置项 | `ui/settings/ClipboardMonitorSettingsScreen.kt`「后续流转行为」 | 自动消失时长 2–30s、多链接胶囊数量 1–10、点击外部自动隐藏 |
| 停靠持久化 | `data/SettingsRepository.kt`（`capsule_edge` / `capsule_y_ratio` / `updateCapsuleAnchor`） | 左/右 + 纵向归一化比例 |
| IME 避让 | `overlay/ImeInsetsManager.kt` | 全局 IME 监听，键盘弹出时整体上移 |

## 2. 本仓库落点

| 新文件 | 职责 |
| :- | :- |
| `app/.../clipboardoverlay/capsule/ClipboardLinkCapsuleModel.kt` | 纯逻辑：`CapsuleChipKind` / `CapsuleChip` / `CapsulePlan` + 阵列规划 `ClipboardLinkCapsulePlanner`（可单测） |
| `app/.../clipboardoverlay/capsule/ClipboardLinkCapsuleTargets.kt` | 目标预测：`LinkDispatcher.route(resolveShortLinks=false)` 快预测 + `true` 深解析；返回 label/kind/icon |
| `app/.../clipboardoverlay/capsule/ClipboardLinkCapsuleOverlay.kt` | 窗口宿主：停靠、拖拽、吸附、落盘、自动消失、外部点击、屏幕关闭、转屏、IME 顶缘避让 |
| `app/.../clipboardoverlay/capsule/ClipboardLinkCapsuleContent.kt` | Compose 外观与手势（药丸材质、错峰入场/退场、点击收缩、下滑小窗、水平甩出） |
| `app/.../clipboardoverlay/capsule/ClipboardLinkCapsuleCoordinator.kt` | 编排：提取 URL → 预测 → 弹胶囊 + 通知 → 深解析刷新 → 点击分发 |
| `app/.../clipboardoverlay/capsule/ClipboardLinkActivityNotification.kt` | 「实时活动」通知（渠道 `clipboard_link_activity`，ID 4103） |
| `app/.../receiver/ClipboardLinkCapsuleReceiver.kt` | 通知按钮：多链接进选择面板 / 复制链接（先登记 outgoing write） |

| 改动文件 | 改动 |
| :- | :- |
| `app/.../clipboard/ClipboardHistoryRepository.kt` | `maybeShowClipboardOverlay` 里与「已复制」预览浮窗**并行**调用协调器（各自开关独立） |
| `app/.../link/LinkLauncher.kt` | `openUrl` / `openRouted` / `openRoutedRule` 透传 `forceWindowMode`（下滑=小窗） |
| `feature/settings/.../ClipboardLinkCapsuleLimits.kt`（新） | 取值域/默认值集中处 |
| `feature/settings/.../{SettingsPreferenceKeys,AppSettingsSlices,SettingsSnapshotReader,AppSettings,OverlaySettingsMutator,SettingsRepository}.kt` | 7 个配置项读写 |
| `app/.../ui/ClipboardMonitoringSettingsScreen.kt` | 新增「链接悬浮胶囊」分区（开关 / 时长 / 数量 / 外部点击 / 通知 / 重置位置） |
| `app/.../ui/viewmodel/StashClipboardSettingsViewModel.kt`、`ui/navigation/StashClipboardNavEntries.kt` | 设置写入与导航接线 |
| `app/src/main/res/values*/strings.xml`（6 套） | 32 条文案 |
| `app/src/main/AndroidManifest.xml` | 注册 `ClipboardLinkCapsuleReceiver` |
| `app/src/test/.../ClipboardLinkCapsulePlannerTest.kt`（新） | 阵列规划单测 |

## 3. 配置项（全部进既有 DataStore 设置，自动纳入设置备份）

| key | 默认 | 说明 |
| :- | :- | :- |
| `clipboard_link_capsule_enabled` | `true` | 总开关。默认开：它是链接类复制的主反馈；「已复制」预览浮窗仍默认关、行为不变 |
| `clipboard_link_capsule_auto_dismiss_seconds` | `5`（2–30） | 胶囊与通知的自动消失时长 |
| `clipboard_link_capsule_max_items` | `3`（1–10） | 多链接阵列预算；**预算 ≥ 链接数**时全部直出，否则前 `预算-1` 条 + 汇总胶囊 |
| `clipboard_link_capsule_dismiss_on_touch_outside` | `true` | 点击胶囊外立即收起 |
| `clipboard_link_capsule_edge` | `right` | 停靠哪条竖边（拖动松手后写回） |
| `clipboard_link_capsule_y_ratio` | `2/3` | 停靠纵向比例（胶囊中心） |
| `clipboard_link_capsule_notify_enabled` | `true` | 是否同时发状态栏实时活动通知 |

## 4. 保留的交互（逐项对照源实现）

- 单链接一秒弹：先本地规则匹配（不发网络）→ 挂窗；后台深解析短链，命中目标变化就**原地刷新**文案/图标（宽度弹性动画 120ms）。
- 多链接纵向阵列：`maxCount >= urls.size` 时每条一个胶囊；否则前 `maxCount-1` 条 + 末尾「链接选择」汇总（角标为总数，>9 显示 `9+`）。
- 入场：按边方向平移 `胶囊宽度+24dp` + 淡入，**错峰 45ms/项、260ms**；退场反向 200ms 错峰。
- 长按 320ms 进入拖拽（先震动），松手按中心判边吸附（160ms），并把边+纵向比例写回设置。
- 轻点：目标胶囊 0.92× 收缩淡出 100ms → 触发跳转 → 摘窗（跳转期间窗口保持挂载，给后台启动 Activity 豁免）。
- 水平甩出（左右均可）→ 关闭；下滑 → 确认震动 + 下滑 22dp 放大淡出 → **小窗模式**打开（本项目的 reverse 等价物）。
- 点击外部收起（`FLAG_WATCH_OUTSIDE_TOUCH` + `ACTION_OUTSIDE` 检测，只命中胶囊形状外的区域）。
- 键盘弹出：挂窗时用 `ImeBoundsDetector` 读一次 IME 顶缘，若胶囊会落进键盘就整体上移（保留 12dp 间距）。
- 通知：标题「在 X 中打开」/「检测到 N 条链接」、正文 URL、按钮「直接跳转/进入选择」+「复制链接/复制全部」，与胶囊同时自动撤回；低干扰（仅提示一次、静音）。

## 5. 明确没搬的部分（本仓库没有对应底座 / 不适用）

| 源能力 | 为什么没搬 |
| :- | :- |
| **图片胶囊**（`showImageCapsule`、`ImageRouter`、`ImageRule`） | 本仓库没有图片规则系统；`ImageRule`/`ImageRouter` 在 `:app` 里零命中，搬过来只剩空壳 |
| 小米「超级岛」样式与 `superIsland*` 设置 | 厂商私有协议（`HyperIslandHelper`），不属于胶囊本身；Android 16 实时活动晋升已保留 |
| 全局 `ImeInsetsManager` 常驻监听 | 胶囊生命周期只有几秒，挂常驻监听不划算；改为挂窗时读一次 `ImeBoundsDetector`（项目既有的 IME 探针） |
| `capsule` 独立「通知样式/通知时长」设置 | 本项目通知反馈统一跟随胶囊开关与时长，不新增第二套通知设置 |
| 「跳转后清空剪贴板 / 剪贴板变动提示 / 剪贴板变动广播」 | 属于 LinkGo 的剪贴板流转行为，不在「悬浮胶囊」范围内；本仓库已有自己的通知/广播体系 |

## 6. 设置页映射（AGENTS.md §5.3）

页面：`ClipboardMonitoringSettingsScreen`（剪贴板 → 剪贴板后台监听），新分区插在「采集方式」与「运行环境与权限诊断」之间。

| 页面区域 | 组件 | 理由 |
| :- | :- | :- |
| 分区小标题「链接悬浮胶囊」 | `settingsLazySmallTitle` | 与页面其它分区一致 |
| 启用开关 | `groupedCardItems` + `SettingsCardScope.SettingSwitchRow` | 行内控制型行，带说明副标题（缺权限时换成明确警告） |
| 自动消失时长 | 同上 + `SettingsSliderRow` | 2–30 秒离散滑条，提交时才落盘（`commitOnFinish`） |
| 多链接展示数量 | 同上 + `SettingsSliderRow` | 1–10 档，说明「超出收进汇总胶囊」 |
| 点击外部隐藏 | `SettingSwitchRow` | 布尔行内控制 |
| 状态栏实时活动 | `SettingSwitchRow` | 布尔行内控制 |
| 重置胶囊位置 | `SettingLinkRow` | 动作型行（带 summary，不是导航行，故不用 `SettingNavigationRow`） |

页面外边距、卡片行内边距全部由 `SettingsScreenScaffold` / `groupedCardItems` / `SettingsCardRow` 提供，页面里没有手写 `Card(`、没有额外横向 padding。

## 7. 验证记录

- `:app:compileFullDebugKotlin`：通过。
- `:app:testFullDebugUnitTest --tests "*ClipboardLinkCapsulePlannerTest"`：通过（8 条断言覆盖阵列预算/角标/去重/缺目标回落）。
- `:app:assembleFullDebug`：通过（manifest 合并含新 receiver、6 套 locale 资源打包成功）。
- 行尾：改动文件全部 LF（`scripts/normalize-eol.py --check`）。
- 备份登记：`scripts/check-backup-coverage.py` 通过（新 key 走既有 DataStore 设置备份，无需新增外部存储条目）。
- 真机（MEIZU 21）：`adb install -r` 覆盖安装成功、进程启动无崩溃；**胶囊交互本身尚未在真机跑过**（触发需要一次真实的跨应用「复制链接」），
  所以本文件不宣称「真机验证完成」。

### 待真机验证的步骤（按顺序点一遍）

1. 在任意应用里复制 `https://example.com` → 胶囊与通知同时出现；点胶囊直达浏览器。
2. 复制一段含 5 条链接的文本 → 阵列按「展示数量」拆分；末尾汇总胶囊点开进链接选择面板。
3. 长按胶囊拖到屏幕左侧松手 → 再复制一次，胶囊仍贴左侧同一高度（锚点已落盘）。
4. 胶囊上向下滑 → 小窗打开目标应用。
5. 不动它等 5 秒（或设置里调短）→ 胶囊与通知同时消失。
6. 设置页关掉「显示链接胶囊」→ 当前胶囊立即收掉；再复制链接不再弹。



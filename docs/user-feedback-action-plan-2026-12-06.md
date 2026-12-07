# 用户反馈行动方案（2026-12-06）：七条反馈的落地顺序与取舍

> 配套分析：[user-feedback-analysis-2026-12-06.md](user-feedback-analysis-2026-12-06.md)（现状链路与文件:行号证据都在那里，本文不重复）。
> 本文回答三件事：**先做什么、每件事怎么做、做到什么算完。**
> 只定方案，不动代码；提交纪律按 AGENTS.md（逐文件 add、不 push、重构与行为分开）。

---

## 0. 总览

| 批次 | 内容 | 对应反馈 | 工期 | 依赖 |
|---|---|---|---|---|
| 0 | 基线、现场数据、诊断包 | 7（收证据） | 0.5 天 | — |
| 1 | 稳定化：动画自旋、模糊复用、模糊可刷新、诊断补全 | 7 的 P0/P1 | 1.5 天 | 批次 0 |
| 2 | 「进行中状态」通知基础设施 + 常亮 + 提醒倒计时 | 5、4 | 2 天 | — |
| 3 | 自动填充黑名单 + 选择器标题/tab 行 | 1、2、3 | 2.5 天 | — |
| 4 | 智能截图长按拖出 | 6 | 1.5 天 | — |
| 5 | 第 7 条根因（数据驱动，不预设） | 7 | 1~3 天 | 批次 1 的数据 |

**总工期 9~11 天**（单人、含真机验证）。批次 2 与批次 3 可并行；批次 4 独立。
**先做 1 和 2 的理由**：第 7 条是唯一「持续变差」的问题，且其中两处修复是独立的正确性缺陷；第 5 条既有缺陷又有明确诉求，改动只有几十行。

建议发布节奏（按当前 3~4 天一个版本）：

| 版本 | 内容 | 说明 |
|---|---|---|
| 1.91 | 批次 1 + 2 | 「稳定化 + 状态可见」：卡顿/动画/模糊的两个 P0，常亮与提醒的通知 |
| 1.92 | 批次 3 | 黑名单 + 选择器标题/tab 行 |
| 1.93 | 批次 4 (+ 批次 5) | 截图拖出；第 7 条根因按数据决定是否同版 |


---

## 1. 五个关键决策（先拍板，后面不再反复）

### 决策 1：第 7 条先修「确定错的」，根因等数据

- 立刻修：`GestureAnimationCoordinator` 的无上限 post 自旋；`setupBackgroundBlur` 复用 drawable 前校验 ViewRootImpl；面板每次显示时重查系统模糊；诊断报告补 4 项。
- 暂不动：重绑后的僵尸窗口重建/生命周期重构。等批次 0 的 logcat + 诊断报告 + 三组判定实验，再决定是「重建旧壳」还是「环境问题（省电/ROM）」。
- 理由：两处 P0 本身是正确性修复（不管根因是什么都该修），而生命周期重构在无现场证据时做，风险与 1.88 那次「看起来像回归」同级。

### 决策 2：第 2/3 条走「统一可滚胶囊」，不搞按页特判

- 新增一个薄封装 `AppPickerPageTabRow`（内部固定 `scrollable = true` + `height = 40.dp` + `cornerRadius = 15.dp`，即小组件页现在的样子），**6 个页面级调用点**改用它：选择操作类型、蜂窝、圆环、快速启动器（含文件夹添加页）、小组件。
- 浮层内的 `QuickLauncherAddOverlaySheet` 保持原样（紧凑高度是浮层需要，跟页面不是一套视觉）。
- 标题：蜂窝改「添加快捷项」+ 副标题「蜂窝启动器」；圆环**新增** `ring_slot_add_title` =「添加快捷项」，副标题保留「圆环启动器 · 槽位 N」；`ring_launcher_slot_title` 不动（配置弹窗还在用）。
- 理由：用户点名了三页「没有接入」，页面级统一能一次性消灭「这页有那页没有」；按文字宽度自适应的方案要测量字号/语言，复杂且容易在 OEM 字体上误判；浮层与页面本来就是两套容器，不强行合并。
- 可逆：真机评审若认为 3 个 tab 的轮廓胶囊不如玻璃，把封装里的 `scrollable` 改回 `false`（一行回退，页面全部回到玻璃分段）。
- 代价：选择器第一行从「玻璃分段」变成「半透明轮廓胶囊」；这是视觉变化，必须截图评审后再合。

### 决策 3：第 1 条只做一份共享黑名单

- 新增 `launcherAutoFillExcludedPackages: Set<String>`（挂 `LauncherSettings`），**共享**给角轮与圆环，不按启动器拆两份。
- 作用域：两条填充路径的全部候选源（角轮 3 段、圆环 4 段，含「全量应用兜底」）；**不影响**用户显式绑定的槽位。
- 顺带：自动填充也排除 `hiddenAppPackages`（隐藏应用不该被塞回轮盘）。
- UI：复用 `ShakeGestureBlacklistScreen` + 选应用页；两个入口（角轮槽位页、圆环设置页）跳同一个页面。
- 理由：用户心智是「我不想在启动器里看到这些 app」，不是「我不想在角轮里看到」；一份设置少一套设置链和两个入口的维护成本。

### 决策 4：第 6 条以「拖到其他 App」为主，流转栏为附带

- 长按已提交的选区 → 系统拖拽（`DRAG_FLAG_GLOBAL | GLOBAL_URI_READ`），起拖后浮层 `INVISIBLE + FLAG_NOT_TOUCHABLE`，让手指下面的 App 能接住。
- 同时登记 `DragFlowSession`：用户开启了流转栏时自动获得「转文字/复制/分享/钉图/恢复」；没开启时就是纯跨 App 拖放。
- 首版**不加设置开关**；如果出现误触投诉再加（加开关要走 10 文件的设置链，不值得为假设的问题先付）。
- 理由：仓库已有两个完整同款范式（屏幕绘制、全局复制），照抄风险低；两者兼得是这套基础设施的天然能力。

### 决策 5：第 4 条的 deadline 用「运行态镜像」持久化

- 新增 `remind_pending`（SharedPreferences）+ `RemindPendingStore`，记录每个分钟的 `deadline`；同时加 `BOOT_COMPLETED / MY_PACKAGE_REPLACED` 补排（照 `StashReminderBootReceiver`）。
- 在 `SettingsStorageAudit` 登记为 `NEVER`，理由写「闹钟排程镜像：可由补排重建，不是用户设置」。
- 理由：倒计时必须知道 deadline；顺带修掉「重启后提醒丢失」；与闪念提醒的镜像方案同构，不引入新概念。

---

## 2. 批次 0：基线与现场（0.5 天）

1. 编译基线：`.\gradlew.bat :app:compileFullDebugKotlin --offline`；确认没有别人的 Gradle 在跑。
2. 真机基线：在 MEIZU 21（此前验证机）上记录「触钮动画、面板模糊、呼出耗时」的正常态，留作对照。
3. 现场数据（第 7 条）：
   - 用当前工作区的诊断包（`EdgeDiag.DIAGNOSTIC_BUILD_FORCE_ENABLE = true`）复现一次；
   - 向反馈者要：机型/ROM/Android 版本、大概用多久出现、是否 Shizuku/LSPosed、是否开省电、诊断报告、录屏（「手势能触发但没动画」那段）；
   - 按分析文档 §7.6 的三组实验（开关无障碍 / 插拔电源 / 触发重绑）判断 H1 还是 H2。
4. 产出：`docs/` 下追加一份现场记录（机型 + 结论 + 日志片段），作为批次 5 的输入。

**注意**：诊断包本身会加重卡顿（每 MOVE 打点），只用于定位，不作为日常版本。

---

## 3. 批次 1：稳定化（1.5 天，P0）

### 1.1 动画自旋（`GestureAnimationCoordinator`）

- 现状：`startAnimationIfReady()` 在 `animationState == null && overlay.isAttached` 时 `post` 自重试，无上限、无取消（`app/.../overlay/GestureAnimationCoordinator.kt:159-173`）。
- 改法：
  - 用 `Runnable` 持有重试，`onTouchUp / onTouchCanceled / hide / detach` 一律 `removeCallbacks`；
  - 加次数或时长上限（例如 8 次 / 150ms），到上限记一条 `EdgeDiag` 并放弃；
  - `isAttached` 判据升级为「ComposeView `isAttachedToWindow` 且宿主代次未变」。
- 验收：正常手势动画不受影响；人为制造 `animationState=null`（临时日志或关掉动画组合）时，主线程不再出现持续 `post`；`dumpsys gfxinfo` 无异常掉帧。

### 1.2 模糊 drawable 复用校验（`LocalFrostedGlassBackdrop`）

- 现状：`setupBackgroundBlur` 复用已有背景只按类名，不校验 ViewRootImpl（`:238-241`）；canvas 路径的 `ensureDrawable` 有校验（`:304-323`）。
- 改法：给 View 背景路径补同样的 `lastViewRootImpl === currentVri` 校验（弱引用表存 View→VRI，或复用 `LocalFrostedGlassDrawable` 的缓存）；VRI 变了就重建 drawable，拿不到就降级实色。
- 验收：切一次设置触发窗口重建后，模糊能回来（修复前会永久消失）。

### 1.3 系统模糊状态可刷新（`OverlayBlurGate`）

- 现状：`isCrossWindowBlurEnabled` 只在求值时查一次，无监听（`:33-35`）；快捷轮盘半径 show 时算死。
- 改法：注册 `ACTION_POWER_SAVE_MODE_CHANGED` 广播（以及面板/轮盘每次 show）→ 递增一个 `blurRevision`，`rememberOverlayBlurEnabled` 合并该 revision 重新求值；轮盘每次 show 重算半径。
- 验收：开省电 → 模糊降级；关省电 → 下一次呼出恢复模糊（不必重启 App）。

### 1.4 诊断报告补 4 项

- `isCrossWindowBlurEnabled` 当前值；每个面板 `blurActive` / `isHardwareAccelerated`；窗口数量与宿主代次（`overlayHostGeneration()`）；手势动画 `animationState` 是否存在 + post 重试次数。
- 落在现成的诊断报告生成处（`LocalCrashHandler` 的链路小节附近）。
- 验收：分享诊断报告能看到这 4 行；`EdgeDiag=false` 的正式包不增加任何热路径开销。

### 1.5 不要做

- 不重构浮层生命周期、不改重绑自愈策略、不动 `PanelRuntimeHooks`。

---

## 4. 批次 2：进行中状态通知（2 天，P1）

### 2.1 先建共享基础设施（0.5 天）

放 `core/notification`（`:app` 已依赖），一个 `OngoingCountdownNotification`：

| 能力 | 说明 |
|---|---|
| `post(id, channel, deadline, title, text, actions)` | `setWhen(deadline) + setShowWhen + setUsesChronometer + setChronometerCountDown + setOnlyAlertOnce + setOngoing` |
| `cancel(id)` | 幂等 |
| `isActive(context, id)` | `NotificationManager.activeNotifications` 对账 |
| 权限守卫 | `areNotificationsEnabled()` + `POST_NOTIFICATIONS`（照 `StashReminderReceiver.kt:71-85`） |
| 纯函数 | `remainingMs`、id 映射、action PendingIntent flags → 单测 |

两处（4、5）共用，统一 id 段与渠道，不再各写一套。

### 2.2 第 5 条：屏幕常亮（0.5 天）

- `SlideIndexAccessibilityWatchdog.toggleKeepScreenOn()`：
  - 判定从 `wakeLock != null` 改成 `wakeLock?.isHeld == true`；
  - `release()` 包 `runCatching`，`setReferenceCounted(false)`；
  - acquire 成功后记 `deadline = now + 10min` 并 post 通知「屏幕常亮中 · 剩余 mm:ss」；release / 超时 / `onDestroy` / `onUnbind` 撤通知。
- 新增 receiver：action「解除」→ `toggleKeepScreenOn()`（服务实例为空时只撤通知）。
- 对账：服务重连时 `isActive` 为 true 但锁没持有 → 撤掉假通知。
- 验收：开 → 通知出现且倒计时递减；点解除 → 关且通知消失；等 10 分钟 → 自动关且通知消失；杀进程 → 通知被撤（或重连后对账撤掉）；连续按不再出现「要按两次」。

### 2.3 第 4 条：提醒倒计时（1 天）

- `RemindPendingStore`（决策 5）+ `RemindAlarmScheduler`：排程前写 deadline，取消时清；`isPending` 改为读镜像（同时修「到点后仍显示取消」）。
- 排程成功即 post 倒计时通知；action「取消」→ 新 receiver → `cancel` + 撤通知 + 清镜像。
- 到点：`RemindAlarmReceiver` 先撤倒计时通知，再 `startForegroundService`；服务里 `cancel(pendingIntent)` 并清镜像。
- `BOOT_COMPLETED / MY_PACKAGE_REPLACED`：按镜像补排并重发倒计时（照 `StashReminderBootReceiver`）。
- 验收：设 2 分钟 → 通知倒计时，锁屏也走；点取消 → 闹钟不响；到点 → 只剩响铃通知；重启手机 → 提醒仍在；精确闹钟被拒时归零后文案变「即将提醒」。

---

## 5. 批次 3：黑名单与选择器一致性（2.5 天，P2）

### 3.1 第 1 条：自动填充黑名单（1.5 天）

- 设置链：`LauncherSettings` 新字段 → `AppSettings` getter → `SettingsPreferenceKeys` → `SettingsSnapshotReader` → `EdgeSettingsMutator`（add/remove）→ `SettingsRepository` → `GestureSettings`/`UiSettingsSlices`/`SettingsSliceBridges` → `HomeDetailSettingsViewModel` 两个方法。
- 策略抽纯函数（放 `feature:overlay-panels` 可测位置）：

  ```text
  autoFillCandidates(apps, recents, excluded, hidden, selfPackage) -> List<AppInfo>
  ```

  角轮与圆环都调它，避免两条实现再次漂移；单测覆盖：排除、隐藏、自身、顺序、去重。
- 两个过滤点只做「候选来源」过滤，显式槽位在过滤之后解析（顺序不能反）。
- UI：`AppNavKey.LauncherAutoFillBlacklist` + `…Pick`；复用 `ShakeGestureBlacklistScreen`；入口两处（角轮槽位页、圆环设置页）；6 套 values。
- 验收：加黑名单 → 角轮/圆环空槽立即换人（不用重启）；显式绑定的 app 不受影响；圆环槽位少时不再出现被排除的 app；移除后恢复；设置备份/恢复后黑名单仍在（随主设置）。

### 3.2 第 2/3 条：标题 + tab 行（1 天）

- 新增 `AppPickerPageTabRow`（`scrollable=true` + 40dp/15dp 的页面级预设）；6 个页面调用点迁移，浮层 `QuickLauncherAddOverlaySheet` 不动。
- 蜂窝：`honeycomb_launcher_add` 改「添加快捷项」，页面副标题「蜂窝启动器」。
- 圆环：新增 `ring_slot_add_title`=「添加快捷项」；`RingSlotPickScreen` 用它，副标题保留槽位/绑定信息；`ring_launcher_slot_title` 继续服务配置弹窗。
- 6 套 values 同步。
- 验收：真机字体 1.0 / 1.3、中文 / 俄语、深色 / 浅色四组截图；tab 文字不省略、可横滑；标题与返回栈正确；小组件页与浮层内添加页外观不回退。

---

## 6. 批次 4：智能截图长按拖出（1.5 天，P2）

1. `OverlayComposeDialogHost` 新增 `setDragHidden(hidden)`：`INVISIBLE` + `FLAG_NOT_TOUCHABLE` + `updateViewLayout`，默认不调用、不改变现有页面行为。
2. `SmartScreenshotEditor` 编辑态长按判定（按住不动 ≥ 400ms 且位移 < slop）→ `onDragOut`；成立后结束本次手势；框选阶段不动。
3. `SmartScreenshotOverlay`：
   - 裁图 → `ScreenshotStorage.createShareUri`（短 TTL 缓存）→ `ClipData.newUri`；
   - `HistoryEntryDragHelper.startDrag(..., dragFlowSource = DragFlowSource(restore, discard))`；
   - 起拖成功 → `setDragHidden(true)`；`ACTION_DRAG_ENDED` accepted → dismiss，rejected/流转栏恢复 → `setDragHidden(false)`；
   - 失败 → Toast + 触感，浮层不动。
4. 验收：拖到微信/QQ/备忘录能收到图；拖到流转栏能转文字/复制/钉图并「恢复」回浮层；选区内拖动仍是移动选区；框选阶段、四角缩放、形状切换不受影响；起拖失败有提示；MEIZU + 小米（或 Oplus）各一台。

---

## 7. 批次 5：第 7 条根因（1~3 天，数据驱动）

拿到批次 0 的数据后，只走其中一条：

| 数据结论 | 动作 | 体量 |
|---|---|---|
| 三症随「关/开无障碍」一起恢复，`dumpsys window` 缺窗/重窗 | 做「僵尸窗口」清理：宿主代次变化时丢弃旧 ComposeView/旧窗口，重建动画与模糊宿主 | M |
| 只有模糊插拔电源恢复，`low_power`/`power save` 为真 | 批次 1.3 已覆盖；补一条省电下主动降级（不反复建窗） | S |
| 卡顿但窗口/模糊都正常，主线程满核 | 说明是自旋/日志类热点，批次 1 已覆盖；再看 `gfxinfo` 是否硬件层问题 | S |
| 数据拿不到（用户不配合） | 维持批次 1 的可观测性增强，不盲改；把「分享诊断报告」入口在设置里再显眼一点 | S |

**原则**：批次 5 不允许出现「顺手重构浮层」。所有改动必须能指向一条日志或一个 `dumpsys` 证据。

---

## 8. 每个批次的完成定义（DoD）

1. `.\gradlew.bat :app:compileFullDebugKotlin --offline` 通过；相关单测通过。
2. 真机按上面各条的验收项逐项走一遍，留截图/录屏；UI 类按 `docs/ui-page-review-checklist.md` 打勾。
3. 行尾自检：`python scripts/normalize-eol.py --check <改过的文件>`；`git diff --numstat` 的删除行数 = 实际改动行数。
4. 提交拆分：基础设施/重构一个提交，行为一个提交；逐文件 `git add`；不 push。
5. 新增持久化：跑 `python scripts/check-backup-coverage.py`；第 4 条的镜像必须已在 `SettingsStorageAudit` 里。
6. 诊断包：`DIAGNOSTIC_BUILD_FORCE_ENABLE` 在合入前回到 `false`（除非专门出排错包）。

---

## 9. 风险与回滚

| 风险 | 影响 | 预防/回滚 |
|---|---|---|
| 选择器统一轮廓胶囊后观感变差 | 中（视觉） | 截图评审；一行改回默认 `false` |
| 系统拖拽在部分 OEM 浮层上不生效 | 中（功能） | 起拖返回 false 有提示；保留环回收缩的旧交互；必要时加开关 |
| 提醒镜像与 AlarmManager 不一致 | 低 | 补排/对账以 AlarmManager 为准，镜像只做展示与补排输入 |
| P0 修复改变正常路径行为 | 低 | 两处都只在异常分支生效（state=null / VRI 变化），正常路径零变化 |
| 第 7 条根因判断错、白改一轮 | 中 | 批次 5 严格由数据触发；不预设重构 |
| 与用户本地未提交改动冲突 | 低 | 只改本次点名文件；不整文件还原、不碰 `ActionExecutorLaunch`/`CloneAppLauncher`/`FreeWindowLauncher` |

---

## 10. 给反馈者的回复口径（建议）

- 第 1 条：**接受**，做成「自动填充黑名单」，两个启动器共用一份；下个版本进。
- 第 2/3 条：**接受**，标题改「添加快捷项」，选择器 tab 行统一成可滚动；会有一版截图确认观感。
- 第 4 条：**接受**，会加倒计时通知和通知内取消；顺带修「响过还显示取消」。
- 第 5 条：**接受**，常亮期间挂通知，点一下解除；同时修「按一次没反应」。
- 第 6 条：**接受**，长按已框选区域可拖到其他 App；需要一台微信/QQ 的验证机。
- 第 7 条：**需要信息**（机型/ROM/时长/Shizuku/LSPosed/诊断报告/录屏）；同时会先修两个确定的性能缺陷。

---

## 11. 本轮不做

- 不做浮层生命周期重构、不启动新的模块化/迁移工程（AGENTS §四）。
- 不给每条反馈都加设置开关（只加第 1 条必需的设置）。
- 不为第 2/3 条做「按文字宽度自适应」的复杂方案（先统一，观感不对再退）。
- 不在没有现场数据时改无障碍重绑/自愈逻辑。
- 不做独立的通知中心/统一通知开关（第 4、5 条只共用倒计时工具，不扩成系统）。

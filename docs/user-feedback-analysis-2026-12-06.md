# 用户反馈分析（2026-12-06）：七条体验/缺陷反馈

> 面向版本：1.90.0（versionCode 94，`app/build.gradle.kts:42-43`）。
> 本轮共 7 条反馈，来自 QQ 群。**本文只做分析：不动代码、不提交。**
> 结论按「代码证实」与「推断」分开写；体量 S/M/L 按本项目既往改动经验估。
> 工作区当前有未提交改动（`ActionExecutorLaunch` / `CloneAppLauncher` / `FreeWindowLauncher` /
> `EdgeDiag`），其中 `EdgeDiag.DIAGNOSTIC_BUILD_FORCE_ENABLE` 被本地改成 `true`，
> 说明正在出诊断包——第 7 条的分析会用到这个事实，不视为缺陷。

---

## 0. 结论总表（先看这段）

| # | 反馈 | 性质 | 判定 | 体量 | 优先级 | 一句话 |
|---|---|---|---|---|---|---|
| 1 | 启动器空槽自动填充加「不显示某些应用」黑名单 | 新功能 | 可行，基建齐全 | M | P2 | 「上一应用黑名单」的页面/设置链可整套照抄；两条自动填充实现（角轮 + 圆环）都要过滤，圆环还有「全量应用兜底」 |
| 2 | 蜂窝「添加快捷项」页标题 + 没有 scrollable tab row | 文案/一致性 | 标题可直接改；tab 行有前提 | S | P2 | 3 个 tab 中文放得下，只有「玻璃分段行 + 大字体/长语言」才截断；改滚动会丢掉玻璃胶囊 |
| 3 | 圆环槽位添加页同上 | 同上 | 同上 | S | P2 | `ring_launcher_slot_title` 被 3 处共用，不能直接改，要新增标题串 |
| 4 | N 分钟提醒：通知栏实时倒计时 | 新功能 + 修缺陷 | 可行，有 Chronometer 先例 | S~M | P1 | 现在没有「已设置」通知、没有取消入口；到点后 PendingIntent 不 cancel，选择器会一直显示「取消」 |
| 5 | 屏幕常亮：通知栏提示 + 点击解除 | 新功能 + 修缺陷 | 可行 | S | P1 | 现在是 10 分钟硬超时 WakeLock、零反馈；超时后再触发走 release 分支，用户要按两次 |
| 6 | 智能截图：长按选框拖出 | 新功能 | 可行，仓库里有完整同款范式 | M | P2 | 屏幕绘制/全局复制已经做了「整屏浮层长按 → 系统拖拽 → 藏浮层」，照抄；难点是长按与「拖动选区」冲突 |
| 7 | 用一段时间后变卡 + 手势动画/面板模糊消失 | 缺陷 | 需现场证据 | 排查 P0 | — | 三症同现最像「无障碍重绑后的僵尸窗口」；另有 3 个可独立修的放大器 |

---

## 1. 启动器空槽自动填充的「最近应用黑名单」

### 1.1 现状：两条独立实现，四类候选，没有排除

**边角轮盘**（`feature/overlay-panels/.../corner/CornerGestureOverlayView.kt`）：

- 空槽行为是枚举 `CornerEmptySlotBehavior.TRANSPARENT / AUTO_FILL`（`feature/settings/.../CornerEmptySlotBehavior.kt`），设置页下拉在 `app/.../ui/CornerGestureSlotsSettingsScreen.kt:113-135`。
- `AUTO_FILL` 时 `effectiveSlots()`（`:441-466`）把 `GestureAction.None` 的槽按顺序替换成 `LaunchApp(pkg)`。
- 候选来自 `recentAutoFillPackages()`（`:468-521`）：UsageEvents 最近前台 → UsageStats 近 7 天 → `PanelRuntimeHooks.cachedRecentTasks`；只保留 `getCachedApps()` 里存在的包，并排除自身。
- 候选按会话缓存（`autoFillCandidates`，`:86`），`applySettings()` 时置空（`:169`）——所以设置一流回来就生效，不需要额外刷新机制。

**圆环启动器**（`feature/overlay-panels/.../ringlauncher/RingLauncherOverlayWindow.kt`）：

- `resolveTargets()`（`:683-832`）分四段：UsageEvents 最近前台（`:719-752`）→ UsageStats 7 天（`:755-783`）→ 最近任务缓存（`:786-803`）→ **全量应用兜底**（`:805-812`，按「非系统优先 + 拼音」排序）。
- 槽位解析在 `selectRingLauncherSlot()`（`RingLauncherItems.kt:40-43`）：显式绑定的优先，未配置的（`isExplicitlyEmpty` 为 false）才走自动填充队列。
- 第四段意味着：**最近任务不够填满槽位时，任何没排除的已安装应用都会被塞进去**。所以「黑名单」必须连这一段一起过滤，否则用户排掉的应用照样出现。

**共同点**：两处都没有黑名单/隐藏应用过滤；`previousAppExcludedPackages`（上一应用黑名单）目前只服务「切换上一应用」和任务切换器/应用轮播（`TaskSwitcherOverlayController.kt:178`、`AppCarouselSwitcherView.kt:322`）。

### 1.2 可复用的东西

- 设置链：`previousAppExcludedPackages` 是一条现成的「Set<String> + 加/删」样板，触点共 10 个文件：
  `AppSettingsSlices.kt:110`、`AppSettings.kt:293`、`SettingsPreferenceKeys.kt:172`、`SettingsSnapshotReader.kt:350`、`EdgeSettingsMutator.kt:683-693`、`SettingsRepository.kt:348-351`、`GestureSettings.kt:90/196`、`UiSettingsSlices.kt:25/102`、`SettingsSliceBridges.kt:82`、`HomeDetailSettingsViewModel.kt:187-192`。
- UI：`ShakeGestureBlacklistScreen`（`app/.../ui/ShakeGestureBlacklistScreen.kt:22-35`）的标题/说明/分区/空态/移除文案全是参数，可以直接复用；选应用页复用 `ActivityShortcutPickAppScreen`（`HomeNavEntries.kt:1820-1835`）。
- 导航：`AppNavKey` + `HomeNavEntries` 的「列表页 + 选应用页」两个 hiltEntry 是现成模板（`:1799-1835`）。

### 1.3 建议方案

**方案 A（推荐）：独立设置 `launcherAutoFillExcludedPackages`**

1. 设置链照抄 §1.2 的 10 个文件（字段挂在 `LauncherSettings`）。
2. 两个过滤点：
   - `CornerGestureOverlayView.recentAutoFillPackages()` 出口加 `filter { it !in excluded }`；
   - `RingLauncherOverlayWindow.resolveTargets()` 的四段统一加同一个过滤（建议抽成 `private fun isAutoFillExcluded(pkg)`，只写一次）。
3. UI：新增 `AppNavKey.LauncherAutoFillBlacklist` + `…Pick` 两个页面，直接复用 `ShakeGestureBlacklistScreen`；入口放两处（角轮槽位页的空槽行为下方、圆环设置页新增一行），两处跳同一个页面。
4. 字符串：6 套 `values*` 同步（照 `eafbc5c05` 的做法）。

**方案 B（最省）：复用 `previousAppExcludedPackages`**
只在两处过滤点各加一行，0 新设置、0 UI。代价是语义混在一起：用户为了「切上一应用跳过输入法」而加的包，会同时从轮盘空槽里消失；反过来也不直观。

**方案 C：复用「隐藏应用」`hiddenAppPackages`**
需要先确认该设置的产品语义（是否全局隐藏、是否影响选择器）；目前自动填充根本不看它，说明「隐藏应用」与「自动填充」本来就是两套语义，不建议合并。

### 1.4 动手前必须拍板的 4 个问题

1. **共享还是按启动器独立？** 共享一份设置最省，也符合「一次性排掉不想看到的 app」的直觉；按启动器独立要再拆两份设置 + 两个入口。
2. **是否作用于圆环的全量兜底？** 建议是（否则「排掉了还在」）。
3. **「隐藏应用」是否也应从自动填充排除？** 现状没有排除，属于潜在不一致；建议顺手统一（不新增设置，只是让自动填充尊重已有隐藏列表）。这条要在实现说明里写清，别默默改。
4. **排除后槽位顺序前移还是留空？** 建议前移（现有实现就是按队列顺序填第一个空槽，天然前移）。

### 1.5 体量与风险

- 体量 **M**（约 15 个文件，1~2 天），大部分是机械照抄设置链；纯过滤函数可单测（参考 `RingLauncherAutoFillTest`、`CornerEmptySlotBehavior` 相关测试）。
- 风险：`Set<String>` 存在主设置 DataStore 里，随现有备份走，不需要新增 `SettingsStorageAudit`/`SettingsBackupExternalStores` 登记（新 key 落在既有设置 DataStore 内，不属于新增存储；提交前跑一次 `python scripts/check-backup-coverage.py` 确认）；如果改成独立 SharedPreferences 就必须按 AGENTS §八登记。
- 注意：黑名单**只作用于自动填充候选**，不能影响用户显式绑定的槽位——过滤点放在候选收集处，不要放在 `effectiveSlots()`/`selectRingLauncherSlot()` 的最终结果上。

---

## 2 & 3. 蜂窝 / 圆环「添加快捷项」页：标题与 scrollable tab row

### 2.1 标题

| 页面 | 现状 | 使用点 | 能不能直接改 |
|---|---|---|---|
| 蜂窝添加页 | `honeycomb_launcher_add` =「蜂窝启动器 · 添加快捷项」 | 只被 `HoneycombLauncherAddPickerScreen.kt:151` 使用 | 能，改 6 套 values 即可 |
| 圆环槽位页 | `ring_launcher_slot_title` =「圆环启动器 · 槽位 %1$d」 | 被 `RingSlotPickScreen.kt:264`、`RingSlotConfigSheet.kt:230,249` 共用 | **不能**直接改：配置弹窗也要用槽位号。要新增 `ring_slot_add_title` |

先例：`eafbc5c05`「添加页标题改为『添加到面板』」——标题与内容不符时，同时统一搜索提示/空态，**六套 values 同步**。第 2 条照此办理即可；第 3 条如果也要改标题，需要新增字符串并处理槽位号（建议标题「添加快捷项」、副标题保留「圆环启动器 · 槽位 N」）。

### 2.2 为什么只有小组件页接了 scrollable tab row

- `AppPickerTabRow` 的 `scrollable` 默认 `false`（`app/.../ui/picker/AppPickerTabs.kt:46`）。
- 走 `MiuixGlassSegmentedTabRow` 时：`scrollable=false` + 有栏级背板 → `GlassSegmentedTabRow`（**等宽分段，放不下只会省略号，不能滚**）；`scrollable=true` → 改走 `MiuixTabRowWithContour`（LazyRow 可滚、选中居中），但**放弃玻璃胶囊**，改用半透明轮廓胶囊（`MiuixGlassSegmentedTabRow.kt:21-30、49-64`）。
- 全仓 7 个调用点，只有 `WidgetPickerScreen.kt:563-580` 传了 `scrollable = true` + `height = 40.dp` + `cornerRadius = 15.dp`；提交 `f357e67b2` 的理由写在注释里：**4 个 tab 时每槽 78dp、文字只剩 46dp，中文也会被挤成省略号**。
- 其余调用点（都还是 3 个 tab）：`GestureActionPickerScreen.kt:441`（选择操作类型）、`HoneycombLauncherAddPickerScreen.kt:169`、`RingSlotPickScreen.kt:299`、`QuickLauncherAddPickerScreen.kt:229/492`、`QuickLauncherAddOverlaySheet.kt:539`。

**关键判断**：3 个 tab 在中文标准字号下放得下（估算：360dp 屏、左右各 12dp 后内容 336dp，每槽 112dp、文字区约 80dp，「应用程序」约 56dp）。只有两种场景会截断：

- 字体放大到约 1.2× 以上（文字区需求 ≈ 70~90dp）；
- 俄语等长文案（「Приложения」约 70dp）叠加字体放大。

所以用户说的「没有接入」有两种可能，**动手前必须确认是哪一种**：

1. **一致性诉求**：看到小组件页是滚动胶囊，希望其余页一致 → 改了主要是视觉统一（玻璃胶囊 → 轮廓胶囊），不是修 bug；
2. **真的被截断**：需要用户给字号/语言/截图，改滚动才解决问题。

另外两个顺带发现：

- `GestureActionPickerScreen.kt:54` 导入了 `GlassScrollableTabRow` 但**没有任何使用**（死导入）——说明这里曾打算用可滚玻璃行，后来没接完。
- 同一页第二行分类 tab（`MiuixGlassGroupTabRow`）**已经是** `GlassScrollableTabRow`（`app/.../ui/miuix/MiuixGlassGroupTabRow.kt:24`），所以「选择操作类型」页只有第一行是不可滚的。

### 2.3 三个可选做法

| 方案 | 做法 | 代价 | 适用 |
|---|---|---|---|
| 1 | 三页照小组件页传 `scrollable=true / 40dp / 15dp` | S，一行/页；但丢掉第一行的玻璃胶囊，视觉变化明显 | 确实有截断，或产品接受轮廓胶囊 |
| 2 | 给 `AppPickerTabRow` 做「溢出才滚」的自适应（测量文字宽度/字体缩放，超阈值切轮廓行） | M，需要新增测量与阈值，玻璃/轮廓两条路都要真机验 | 想同时保留玻璃外观与大字体可用性 |
| 3 | 第一行直接换 `GlassScrollableTabRow` | M，需要验证选中态、等分与栏级背板自采样（注释明确警告过 HWUI 递归） | 想保留玻璃 + 可滚 |

**建议**：先按方案 1 回答用户「为什么只有小组件页有」；如果用户截断截图属实，再评估方案 2。不要为了「看起来一致」默默把 3 个 tab 的页面全换成轮廓行——这是设计取舍，不是 bug 修复。

### 2.4 体量

- 标题：S（2 个字符串 + 6 套 values；圆环需新增串）。
- tab 行：方案 1 为 S（3 个调用点），方案 2/3 为 M。
- 验收：按 AGENTS 5.6 需真机进/出、切 tab、字体 1.3×、深色/浅色截图。

---

## 4. 「N 分钟后提醒」的实时倒计时通知

### 4.1 现状链路（已核实）

`GestureAction.Remind` → `ActionExecutor` → `RemindDurationPickerOverlay`（已设置的档位显示「取消」，`MinutesDurationPickerCard`）→ `RemindAlarmScheduler.toggle()`：

- 已存在则 `alarmManager.cancel` + `pendingIntent.cancel`（`RemindAlarmScheduler.kt:43-52`）；
- 不存在则算 `triggerAt = now + minutes*60_000`，`setExactAndAllowWhileIdle`；无精确闹钟权限时退化为 `setAndAllowWhileIdle`（`:58-63`）；
- 到点 `RemindAlarmReceiver` → `startForegroundService` → `RemindAlarmService`：渠道 `gesture_remind_ring`、播放/震动/整屏浮层、**一条 ongoing 通知**（id `5000+minutes`，`RemindAlarmService.kt:81-89`），5 分钟后自动停。

### 4.2 现状的 4 个缺口（其中 2 个是缺陷）

1. **没有「已设置、未到点」的常驻通知**：确认后只有 Toast（`gesture_remind_scheduled`），关掉浮层就再也看不到还有多久。
2. **`triggerAt` 不落盘**：`isPending()` 只查 `PendingIntent` 是否存在（`:26-33`），没有任何 deadline 可读，所以「实时剩余时间」目前无从算起。
3. **到点后不 cancel PendingIntent**：整个 remind 包只有 `RemindAlarmScheduler` 的两处 cancel（用户手动取消时）；`RemindAlarmService` 只 `stopForeground`（`:179`）。后果：响过之后再次打开时长浮层，`isPending` 仍为 true，会显示「取消 N 分钟」——**其实已经响过了**。这是与第 4 条一起必须修的缺陷。
4. **响铃通知不可操作**：`setOngoing(true)` + 无 `contentIntent` + 无 action（`RemindAlarmService.kt:81-87`），用户无法从通知停掉，只能等 5 分钟或点全屏浮层。另外 remind 没有开机补排（`StashReminderScheduler` 有，可对照）。

### 4.3 可行做法

- 排程时把 `deadline` 落盘（建议存主设置 DataStore 或一个独立小仓库；若独立存储，按 AGENTS §八在 `SettingsStorageAudit`/`SettingsBackupExternalStores` 登记）。
- 排程成功立刻发一条 ongoing 倒计时通知，照仓库现成范式（`app/.../timeddnd/TempDndManager.kt:217-221`）：

  ```text
  setWhen(deadline) + setShowWhen(true) + setUsesChronometer(true)
  + setChronometerCountDown(true) + setOnlyAlertOnce(true) + setOngoing(true)
  ```

  Chronometer 由 SystemUI 每秒自绘，App 零唤醒；**不要**用每秒 `notify()` 轮询（耗电、易被系统限流，项目里没有秒级轮询先例）。
- 通知 action：「取消」→ 广播 receiver → `RemindAlarmScheduler` 取消 + 撤通知 + 清 deadline。这同时补上了「没有取消入口」。
- 到点路径：先撤倒计时通知，再 `startForegroundService`（复用同一 id 避免闪两条），并在服务里 cancel 该 PendingIntent（修 §4.2-3）。
- 进程重启/开机：用 `activeNotifications` 对账（`AccessibilityRecoverNotifier.kt:117-124` 有现成写法）；如果要「重启后仍显示」，加 `BOOT_COMPLETED` 补排（照闪念提醒 `AndroidManifest.xml:1074-1083`）。
- 精确闹钟被拒时会先归零再响（`:59-63` 的退化路径）：归零后文案建议切成「即将提醒」，避免用户以为卡住。
- 通知权限：`POST_NOTIFICATIONS` 已声明（`AndroidManifest.xml:22`），但发通知前仍要按 `StashReminderReceiver.kt:71-85` 的写法检查 `areNotificationsEnabled()` + 权限，否则倒计时通知根本不可见。
- 多条并存：现有实现按「分钟数」区分 request code，所以 5 分钟和 10 分钟可以同时存在，各自一条通知即可。

### 4.4 体量

S~M（约 1 天）：`RemindAlarmScheduler` + `RemindAlarmService` + 1 个 action receiver + 通知构建 + 6 套字符串。零改动替代方案是引导用户开「使用系统倒计时」（`remind_use_system_timer`，`RemindDurationPickerOverlay.kt:62-78`），系统时钟 App 自带倒计时通知，但会跳到时钟 App 且依赖它存在——可作为给用户的临时答复。

---

## 5. 「屏幕常亮」的通知与解除

### 5.1 现状（已核实）

- 动作 `GestureAction.KeepScreenOn` → `SlideIndexAccessibilityGestureInjector.kt:153` → `SlideIndexAccessibilityService.toggleKeepScreenOn()`（`:1479`）→ `SlideIndexAccessibilityWatchdog.toggleKeepScreenOn()`（`:93-109`）。
- 实现是 `SCREEN_BRIGHT_WAKE_LOCK or ON_AFTER_RELEASE` 的 `WakeLock`，`acquire(10 * 60 * 1000L)`（`:100-106`）——**10 分钟硬超时**。
- 状态只有 watchdog 的私有字段 `wakeLock`；没有持久化、没有对外查询、没有任何 Toast/震动/通知。返回的 boolean 只写日志（`Injector.kt:158-162`）。
- 关闭方式只有「再触发一次」；服务解绑/销毁时 `releaseWakeLock()`（`SlideIndexAccessibilityService.kt:1227/1379/1420`，都有 runCatching）。

### 5.2 两个真实缺陷（比「缺通知」更该先修）

1. **10 分钟后超时，但字段不复位**：系统到点自动释放后，`wakeLock != null` 仍成立。下一次触发走 `wakeLock?.release()` 分支（`:94-98`），而 AOSP 对未持有的锁 release 会抛 `RuntimeException: WakeLock under-locked`；该方法**没有** runCatching（对比服务侧三处调用都包了）。推断（需真机确认）：可能表现为崩溃被上层吞掉、或第一次按「没反应」、第二次才重新亮。
2. **用户完全不可知**：没有通知、没有图标，屏幕自己灭了也不知道是超时还是没开——正是反馈原文。

### 5.3 建议

- `acquire` 成功后发一条 ongoing 通知「屏幕常亮中 · 剩余 mm:ss」，同样用 `setWhen(deadline)+ChronometerCountDown`（与第 4 条共用一套小工具），action「解除」→ receiver → `releaseWakeLock()` + 撤通知。
- 通知带 `setTimeoutAfter(剩余毫秒)` 或在超时点主动撤（10 分钟上限保留时，倒计时归零即撤）。
- toggle 判定改成 `wakeLock?.isHeld == true`；release 包 `runCatching`；`setReferenceCounted(false)`，避免重复 acquire 计数。
- 服务 `onDestroy`/`onUnbind` 已释放锁，同一处撤通知；服务重连时用 `activeNotifications` 对账，防止进程重启后残留「常亮中」假通知（普通通知不会随进程消失）。
- 通知点击（body）也解除常亮最直观：`contentIntent` 指向同一个 receiver；若想跳设置页，就只把 action 做成解除。
- 10 分钟上限建议保留（无上限的屏幕常亮很耗电），但**必须在通知里显示出来**，否则用户无法预期。
- 发通知前同 §4.3 的权限判断；另外 `SCREEN_BRIGHT_WAKE_LOCK` 自 API 17 起 deprecated，个别 ROM 可能直接忽略——若真机确认锁没生效，通知会与事实不符，需要在通知文案上留余地（例如「常亮已请求」而不是「屏幕常亮中」），或用 `dumpsys power | grep -i wakelock` 做验证。

### 5.4 体量

S（0.5~1 天）：watchdog + 1 个 receiver + manifest 注册 + 通知构建 + 6 套字符串；通知 id 需避开已占用区间：1001（浮层服务）、1002（无障碍掉线）、3001/3002（模型下载）、4102（剪贴板）、4207/4208（录屏/截图）、5000+（提醒）、7101/7102（更新）、7301/7320（快捷菜单）、23001（钉图）、24001（验证码）、24100+（闪念提醒）、24200（语音）。

---

## 6. 智能截图：长按框选区域触发 drag&drop

### 6.1 现状

- 「智能截图」执行体只有一处：`ActionExecutor.kt:835-836` → `SlideIndexAccessibilityService.performSmartScreenshot()`（`:652-720`）→ `SmartScreenshotOverlay.show()`（`:30-57`）。入口很多（手势、悬浮球、浮动指针、快捷轮盘、物理键、面板…），但都走同一个执行体，**本需求不需要逐个入口改**。
- 浮层形态：`OverlayComposeDialogHost(fullScreen = true)`，`MATCH_PARENT` + `TYPE_ACCESSIBILITY_OVERLAY`/`TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_TOUCH_MODAL`，**整屏可触摸、可获焦**（`OverlayComposeDialogHost.kt:318-348`）。
- 框选后进入编辑态：DOWN 时判定「手柄缩放 / 选区内整体移动 / 自由形状起笔 / 点暗区取消」（`SmartScreenshotEditor.kt:343-433`）；**长按是空操作**，没有 ClipData / startDragAndDrop。
- 选区确认后的操作：保存/复制/分享/贴图/取词/编辑（`SmartScreenshotOverlay.kt:68-147`）。

### 6.2 仓库里已有「整屏浮层长按拖出」的完整范式

- **屏幕绘制**（最接近）：`ScreenDrawCanvasView.kt:264-283` 长按框选区域 → 触感 → `onRequestDragAndDrop(RectF)`；`ScreenDrawOverlay.startDragAndDropShare()`（`:1198-1275`）裁图 → `ScreenshotStorage.createShareUri` → `ClipData.newUri` + `DRAG_FLAG_GLOBAL|GLOBAL_URI_READ` + 自定义 `DragShadowBuilder` → `DragFlowSession.begin` → 起拖成功后 `tempHideForDragFlow()` 把画布 `GONE`（`:1277-1286`），流转栏点「恢复」再 `restoreFromDragFlow()`。
- **全局复制**（整屏选区窗）：`UniversalCopyOverlay.hideForDragFlow()`（`:213-224`）设 `View.INVISIBLE` + `FLAG_NOT_TOUCHABLE` + `updateViewLayout`，注释写明「让手指下面的应用正常接收这次投放，而不是被铺满全屏的选区窗吃掉」。
- 通用起拖封装：`HistoryEntryDragHelper.startDrag()`（`:191-274`）已处理 URI 重映射、前台包 `grantUriPermission`、`DragFlowSession` 登记、拖影、失败清监听。

结论：**可行，且不需要发明新机制**。真正要补的是「整屏浮层在拖拽期间让出触摸」这一步。

### 6.3 改动点（文件级）

1. `SmartScreenshotEditor.kt`：编辑态手势层加「按住不动 ≥ 长按阈值且未超 slop」判定 → 新回调 `onDragOut`；成立后立即结束本次手势（参照 `ScreenPinManager.kt:2392-2396`），避免同一次按压继续走 `SelectionInteraction.Move`。
2. `SmartScreenshotOverlay.kt`：新增 `startDragOut()`：`ScreenshotCropper.crop` → `ScreenshotStorage.createShareUri` → `ClipData.newUri(resolver, "Screenshot", uri)`（MIME 由 ContentResolver 解析）→ `HistoryEntryDragHelper.startDrag(view, …, dragFlowSource = DragFlowSource(restore = 重显, discard = dismiss))`；失败 Toast。
3. `OverlayComposeDialogHost.kt`：新增 `setDragHidden(Boolean)`——`visibility INVISIBLE` + `FLAG_NOT_TOUCHABLE` + `updateViewLayout`，**不要用 `suspendFromWindow`（会 removeView，可能终止拖拽）**。该 host 有多处调用，新增 API 必须默认不改变现状。
4. `HistoryEntryDragHelper.kt`：现有 `onDragEnd` 不区分 accepted/rejected（`:216-237`），要「投放成功 → 关浮层 / 被拒 → 恢复」需补 `onDropAccepted`（可选）。
5. `ScreenshotStorage.kt`：同一选区重复长按不要重复压 PNG，加短 TTL 缓存（参考 `PickResultDrag.kt:112-126`）。
6. `file_paths.xml` 已覆盖 `cache/screenshots`，无需改。
7. 可选：加设置开关（默认关＝旧行为），但入口是共享执行体，不需要逐入口接。

### 6.4 风险与未决

- **手势冲突**：选区内拖动现在就是「移动选区」，长按起拖必须靠「按住不动」区分；阈值、触感、误触都要真机调，且框选阶段（`SmartScreenshotEditor.kt:959-985`，按下即框选）不能加长按。
- **层序（推断）**：同 type 的窗口按 `addView` 顺序决定 z-order，截图浮层后建，很可能压在流转栏之上；只设 `NOT_TOUCHABLE` 而不隐藏，用户会看不到流转栏。两个现成实现都是「隐藏 + 不可触摸」，照抄最稳。
- **流转栏默认关闭**（`AppSettingsSlices.kt:818` `dragDropFlowEnabled = false`）：没开时没有「恢复」入口，拖拽结束按 accepted 决定关/留。
- **微信/QQ 等接收方**：`HistoryEntryDragHelper` 走的是 URI 重映射/镜像，镜像同步做在起拖前（`ClipboardDragClipHelper`），大图可能有可感延迟；历史文档记录过镜像导致「拖拽根本没起来」，需要回归。
- **OEM**：无障碍浮层发起系统拖拽在 Oplus/HyperOS 上的行为未验证，需至少两台真机；`ACTION_DRAG_ENDED` 偶发丢失要有兜底计时（流转栏已有先例）。
- 起拖返回 false 时必须给可见反馈，不能静默。

**体量 M（1~2 天）**，主要是长按判定与三处共享组件的小改动 + 真机验证。

---

## 7. 「隔段时间突然变卡 + 手势动画没有了 + 面板模糊都没有了」

### 7.1 先看症状组合

三个症状同时出现，说明大概率是**同一个全局状态**坏了，而不是三个独立 bug：

- 卡顿是持续的（「几乎任何操作都卡一下」）；
- 手势动画消失，但手势本身还能触发（用户能操作）；
- 多个面板（快启/快捷轮盘/小组件面板）**同时**失去模糊。

如果只是系统省电关了模糊，动画不该消失；如果只是动画 composable 挂了，模糊不该一起没。最能把三者串起来的，是「浮层窗口/Compose 组合被系统摘掉之后，客户端还以为是好的」。

### 7.2 H1（最可能）：无障碍重绑后的「僵尸窗口」

仓库代码自己记录了这条故障链：

- 无障碍实例销毁时，系统会把它的窗口**整片摘掉**，而客户端**不保证**收到 `onViewDetachedFromWindow`；真机实测 `dumpsys window` 里已无此窗，`View.isAttachedToWindow` 仍为 true。项目为此加了「实例代次」机制（`SlideIndexAccessibilityService.kt:173-185`）。
- **动画消失**：`onServiceConnected` 里明确写着「上一代手势动画的 Compose 组合属于已被系统摘掉的窗口：不丢就会出现『状态机在跑但屏幕上一个像素都没有』」，所以重连时 `GestureAnimationOverlayRegistry.detachAll()`（`:1229-1231`）。反过来，如果重连路径没走到（系统静默摘连接、不回调 `onUnbind`，`:199-204` 注释也承认这种情况），旧组合就会留着占位，新组合又建不出来 → 动画一直不出。
- **模糊消失**：`setupBackgroundBlur()` 复用已有背景时只按类名判断（`LocalFrostedGlassBackdrop.kt:238-241`），**不校验 ViewRootImpl**；窗口被摘掉再重挂后，旧 `BackgroundBlurDrawable` 已失效却继续被复用 → 该 View 整个生命周期都没有模糊。对比 canvas 路径的 `ensureDrawable()` 有 `lastViewRootImpl === currentVri` 校验（`:304-323`）——这是同文件里两条路的不一致，属于可独立修的缺陷。
- **卡顿**：重绑时如果上一代 `EdgeOverlayHost`/窗口没拆干净，会叠两套完全重合的窗口（`EdgeOverlayHost.kt:81-113` 的注释就是为此加的防线）；另有 12 秒一次的触钮自愈巡检在做 `ensureStarted` + `applySettings`（`:271-300`）。`OverlayManager.kt:493-500` 记录过旧实现「一次呼出 8 删 9 加」的成本（现实现已改成 `updateViewLayout`），说明这个方向的历史抖动确实存在；其它路径（z-order 提升、自愈重建）仍会 remove/add。
- **为什么还能操作（推断）**：项目有输入层转发的通道（`canHandleForwardedSide`，`:217-224`，由 system_server 的 binder 线程查询），装 LSPosed 模块时触摸可能由此直达浮层——这样窗口"画不出来"但手势照样能触发，与用户描述吻合。

H1 的判定实验：**手动关/开一次无障碍服务**（或改任意浮层设置触发重绑）。三症一起恢复 → H1；只有模糊恢复 → H2。

### 7.3 H2：系统跨窗模糊被关（只解释模糊，可能带卡顿）

- 唯一判定点 `OverlayBlurGate.isSystemBlurEnabled` = `windowManager.isCrossWindowBlurEnabled == true`（`:33-35`），注释自认「部分 ROM / 省电模式会返回 false」。
- 这是**一次性查询**：没有 ContentObserver/广播；`canBlurInOverlay()` 只在重组时重算（`LocalFrostedGlassBackdrop.kt:203-214`）；快捷轮盘的模糊半径在 show 时算死后塞进 `setContent`，整窗生命周期不复检。
- 省电模式/热限频会同时带来卡顿，所以「变卡 + 模糊没了」也能被这一条解释，但**动画消失解释不了**。
- 判定实验：故障时插拔电源/关省电，模糊是否立刻回来；`adb shell dumpsys power | findstr -i "power save"`。

### 7.4 三个「放大器」（可独立修，且都该修）

1. **`GestureAnimationCoordinator` 的无上限 post 自旋**（`app/.../overlay/GestureAnimationCoordinator.kt:159-173`）：当 `animationState == null` 且 `overlay.isAttached` 时，`post { startAnimationIfReady() }` 无限重试；`isAttached` 只是 `composeView?.parent != null`，比 `isAttachedToWindow` 弱，窗口被摘后仍为 true。`hide()/onTouchUp/onTouchCanceled` 都不会打断它（`:123-155`），只有 `detach()` 把 parent 置空才停。一旦触发就是主线程持续忙等 → **既卡顿又永远没有动画**。这是本次分析里最具体、最该先修的一处。
2. **`EdgeDiag` 被本地强制打开**（工作区未提交：`EdgeDiag.kt:41` `DIAGNOSTIC_BUILD_FORCE_ENABLE = true`，HEAD 是 false）：每个触摸事件含每个 MOVE 都做时间格式化 + 同步锁 + `Log.i`（`EdgeTouches` 热路径），诊断包本身会放大卡顿。排完务必改回 false。
3. **每个浮层 ComposeView 都是 `LAYER_TYPE_HARDWARE`**（`OverlayComposeOwner.kt:163`）：一次呼出新建 8~9 个全屏窗（见上），长期反复建销的 GPU/合成压力不小（推断，需 gfxinfo 佐证）。

### 7.5 现有可观测性与缺口

已有：

- `EdgeDiag` 环形缓冲（4000 行）+ 导出（`DiagnosticReportExporter`）；
- 无障碍链路计数：掉线次数 / 恢复尝试 / 最近结果 / 触钮自愈巡检次数（`app/.../util/LocalCrashHandler.kt:283-284`，数据源在 `core/overlay-host/.../AccessibilityLink.kt:49`）——**这是判定 H1 的关键现成数据**；
- 窗口操作耗时日志（`SideOverlayWindowManager.kt:848-851`）；
- `PerformanceMonitor`（FPS/慢消息），但只在 `debugPerformanceMonitorEnabled` 开启时生效，且默认 false。

缺（建议补进诊断报告，成本低）：

1. `isCrossWindowBlurEnabled` 的当前值与变化（现在完全不可见）；
2. 每个面板 `blurActive` / `isHardwareAccelerated` 的结果；
3. 窗口数量与宿主代次（`overlayHostGeneration()` 已有，但没进报告）；
4. 手势动画 `animationState` 是否存在、post 重试次数。

### 7.6 排查步骤（真机，不改代码优先）

1. 复现时抓：`adb logcat -v time -s EdgeDiag XGStartup AccessibilityLink`。故障前后是否出现 `host.start` / 重绑记录。
2. `adb shell dumpsys window windows | findstr XG`：窗口是缺了还是重复了；`adb shell dumpsys accessibility | findstr -i slideindex`：绑定/重绑次数。
3. `adb shell settings get global low_power`、`adb shell dumpsys power | findstr -i "power save"`、`adb shell dumpsys window | findstr -i blur`。
4. `adb shell dumpsys gfxinfo com.slideindex.app framestats` + `adb shell top -H -p <pid>`：主线程是否接近满核（对应 7.4-1 的自旋）。
5. 三组判定实验：① 手动开关无障碍服务；② 插拔电源/关省电；③ 改一次任意浮层设置触发重绑。看哪些症状跟着恢复。
6. 应用内「分享诊断报告」，重点看「掉线次数 / 恢复尝试 / 触钮自愈巡检」是否随时间暴涨。
7. 如果需要，可让用户用当前这个诊断包（EdgeDiag=true）复现一次，日志会带触摸/会话细节；但要知道诊断本身会加重卡顿，只用于定位。

### 7.7 修复排序建议

| 优先级 | 事项 | 体量 |
|---|---|---|
| P0 | `GestureAnimationCoordinator` 的 post 自旋：加取消令牌/重试上限，`onTouchUp/Canceled` 必须终止 | S |
| P0 | `setupBackgroundBlur` 复用 drawable 前校验 ViewRootImpl（对齐 `ensureDrawable`） | S |
| P1 | 面板 show / 每次呼出时重新查询 `isCrossWindowBlurEnabled`，不要只在重组时算一次 | S |
| P1 | 诊断报告补 7.5 的四项 | S |
| P2 | 重绑后僵尸窗口的清理（用代次判断丢弃旧壳；这需要设计，别在没现场证据前大改） | M |
| 清理 | 排完关掉本地 `DIAGNOSTIC_BUILD_FORCE_ENABLE`（HEAD 是 false） | — |

### 7.8 需要向反馈者要的信息

机型 / ROM / Android 版本；大概用多久后出现；故障前是否刚亮屏/切应用/改过设置；是否装 Shizuku、LSPosed；是否开了省电模式；故障时的诊断报告；能否录屏（尤其「手势能触发但没动画」那段）。

---

## 8. 不建议做的事

- **第 1 条**：不要把 `previousAppExcludedPackages` 直接接到自动填充（语义混淆）；也不要把过滤放在最终槽位结果上（会误伤显式绑定）。
- **第 2/3 条**：不要为了「看起来一致」把 3 个 tab 的页面全换成轮廓胶囊；先确认是截断还是一致性诉求。不要直接改 `ring_launcher_slot_title`（配置弹窗共用）。
- **第 4 条**：不要用每秒 `notify()` 刷通知（耗电 + 限流）；不要只加倒计时通知而不修「到点不 cancel PI」（否则「取消」会永远挂在已响过的档位上）。
- **第 5 条**：不要把 10 分钟上限去掉当作「修好了」（耗电）；也不要用 `SCREEN_BRIGHT_WAKE_LOCK` 之外的方案在无障碍服务里做常亮（`FLAG_KEEP_SCREEN_ON` 需要窗口，服务里没有）。
- **第 6 条**：不要在拖拽中 `removeView` 摘窗（可能终止拖拽会话）；不要给框选阶段（按下即框选）加长按。
- **第 7 条**：不要在没有现场证据前大改浮层生命周期/重绑自愈逻辑——上一轮（1.88 那条反馈）的教训就是「看起来像回归，实际代码没改」。

---

## 9. 交叉与复用

- **4 / 5 共用一套「进行中状态通知」小工具**：倒计时（`setWhen` + ChronometerCountDown）、action → receiver、`activeNotifications` 对账、超时自撤。两处都做可以少一份重复代码，也统一通知 id 管理。
- **1 的 UI 零新增**：`ShakeGestureBlacklistScreen` + `ActivityShortcutPickAppScreen` 已经是参数化的通用页。
- **2/3 的 tab 参数建议收口**：如果最后决定多页都要可滚，别在 7 个调用点各写一份 `scrollable/height/cornerRadius`，给 `AppPickerTabRow` 一个语义化的预设（例如 `pill = true`），避免第 8 个调用点再漏。
- **6 与 7 有交集**：第 6 条会给 `OverlayComposeDialogHost` 加「隐藏/不可触摸」能力；如果第 7 条后续要做「僵尸窗口重建」，这两个能力可以复用同一套显隐/代次判断。

---

## 10. 主要证据索引

| 主题 | 位置 |
|---|---|
| 角轮空槽填充 | `feature/overlay-panels/.../corner/CornerGestureOverlayView.kt:441-521` |
| 圆环自动填充 | `feature/overlay-panels/.../ringlauncher/RingLauncherOverlayWindow.kt:683-832` |
| 上一应用黑名单设置链 | `AppSettingsSlices.kt:110`、`SettingsSnapshotReader.kt:350`、`EdgeSettingsMutator.kt:683-693` |
| 通用黑名单页 | `app/.../ui/ShakeGestureBlacklistScreen.kt:22-35` |
| 蜂窝添加页 | `app/.../ui/quicklauncher/HoneycombLauncherAddPickerScreen.kt:150-184` |
| 圆环槽位页 | `app/.../ui/ringlauncher/RingSlotPickScreen.kt:264、298-313` |
| 可滚 tab 行的三种走法 | `app/.../ui/miuix/MiuixGlassSegmentedTabRow.kt:21-64`、`AppPickerTabs.kt:27-67` |
| 小组件页先例 | `app/.../ui/WidgetPickerScreen.kt:563-580`（提交 `f357e67b2`） |
| 提醒排程 | `app/.../remind/RemindAlarmScheduler.kt:26-70` |
| 提醒响铃服务 | `app/.../remind/RemindAlarmService.kt:56-100、179` |
| 倒计时通知范式 | `app/.../timeddnd/TempDndManager.kt:217-221` |
| 常亮实现 | `app/.../service/SlideIndexAccessibilityWatchdog.kt:93-114` |
| 智能截图浮层 | `feature/overlay-panels/.../overlay/screenshot/SmartScreenshotOverlay.kt:30-151`、`SmartScreenshotEditor.kt:343-433` |
| 屏幕绘制拖出范式 | `app/.../screendraw/ScreenDrawOverlay.kt:1198-1286`、`ScreenDrawCanvasView.kt:264-283` |
| 全局复制藏浮层范式 | `app/.../copy/UniversalCopyOverlay.kt:213-224、1047-1103` |
| 通用起拖封装 | `feature/overlay-panels/.../overlay/history/HistoryEntryDragHelper.kt:191-274` |
| 僵尸窗口代次 | `app/.../service/SlideIndexAccessibilityService.kt:173-185、1229-1231` |
| 模糊复用缺陷 | `core/overlay-host/.../LocalFrostedGlassBackdrop.kt:238-258、304-323` |
| 系统模糊判定 | `core/overlay-host/.../OverlayBlurGate.kt:33-35` |
| 动画 post 自旋 | `app/.../overlay/GestureAnimationCoordinator.kt:159-173` |
| 诊断开关 | `core/overlay-host/.../diagnostic/EdgeDiag.kt:34-44`（本地改动） |

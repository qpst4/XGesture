# 取词多指：卡屏与"第二指即退出"的根因与契约（2026-12-14）

> 本文记录一次**真机取证 → 代码定位 → 修复**的完整链路。起因是用户反馈：
> ① 悬浮球/悬浮指针取词时，另一根手指点屏幕，取词立刻结束；
> ② 悬浮指针取词时第二指点下去，整屏点不动、滑不动，"像有悬浮窗挡住了"。

## 1. 现场证据

复现两次，日志与窗口都抓到了。

### 1.1 窗口：挡住整屏的是挡层

```
Window #2 Window{... u0 XG:pick-guard}:
  mAttrs={(0,0)(fillxfill) ... ty=ACCESSIBILITY_OVERLAY fmt=TRANSLUCENT
  fl=NOT_FOCUSABLE NOT_TOUCH_MODAL LAYOUT_IN_SCREEN LAYOUT_NO_LIMITS HARDWARE_ACCELERATED
  Requested w=1080 h=2340   mViewVisibility=0x0
```

`fillxfill` + **没有 NOT_TOUCHABLE** + 可见 = 一张全屏可触摸窗盖在最上层，吞掉所有触摸。
它就是 `PickTouchGuard` 的挡层（窗口 title 固定为 `XG:pick-guard`）。

### 1.2 日志：它为什么没被撤

```
10:17:07.156 I/PickTouchGuard: arm owner=FloatingPointerHoverSelectController ...
10:17:07.192 I/PickTouchGuard: guard attached
10:17:09.794 I/EdgeDiag: 模块会话结束 sessionId=194 reason=REASON_MULTI_TOUCH target=1
                          → 异常终止：强制复位，收回可能卡住的全屏直触
10:17:11.009 I/EdgeDiag: 忽略迟到的会话结束 sessionId=194 当前=-1 reason=REASON_UP
（此后没有任何 detach）
```

对照正常收尾（同一份日志、前一次会话）：

```
10:16:57.827 模块会话结束 ... reason=REASON_UP → 正常终止
10:16:57.830 I/PickTouchGuard: detach owner=FloatingPointerHoverSelectController
```

**结论：正常 UP 会撤挡层，`REASON_MULTI_TOUCH` 不会。**

## 2. 根因（两条，叠加）

### 2.1 多指被打成"结束会话"

输入层接管（LSPosed 模块）的策略是：`pointerCount > 1` 时默认

```
swallow = true, forwardToApp = false, notifyAppEnd = true, endReason = REASON_MULTI_TOUCH
```

即"吞掉整条流并让 app 放弃当前手势"。这是 2026-09-22 引入接管时的既定设计（避免半条流
漏给系统）。11-27 的 `615d1e6b8` 加了豁免：命中取词时改走
`keepRegionalPick` 分支（只吞流、**不通知结束**）——但判定只写了**区域取词**：
`RegionalPickOverlay.isConsumingEdgeGestureTouch()`。

悬浮球黄框、悬浮指针暂停态从来不在判定里，于是两者都被当成"普通多指"结束会话。

### 2.2 非正常收尾没接取词通道

`handleModuleGestureSessionEnd` 对非 graceful 原因只做：

- `side != null` → `edgeOverlayHost.cancelForwardedTouch(side)`
- 角轮盘 → `CornerGestureHost.cancelForwardedTouch(...)`
- `target.isFloatBallTarget()` → `FloatBallOverlay.cancelForwardedTouch(...)`

而 `EdgeGestureOverlayView.cancelForwardedTouch()` 里只有"区域取词 dismiss + 边缘会话复位"，
**既不碰 `FloatingPointerHoverSelectController`，也不碰 `PickTouchGuard`**。

悬浮指针的挡层存活判据是 `isPickGuardNeeded() = active`，`active` 只有收到 UP/CANCEL 才清；
那条流已经被模块吞了，于是 `active` 永远为 true → liveness 每 500ms 继续"续命" →
全屏挡层常驻 → 整屏卡死，只能等 60 秒保险丝或杀进程。

## 3. 修复与契约

### 3.1 契约（写下来，避免下次再漏）

1. **挡层是全屏可触摸窗**：任何"流被打断"的收尾都必须无条件撤它，不能依赖下游状态自洽。
2. **多指豁免必须覆盖所有取词通道**：区域取词 / 悬浮球 / 悬浮指针。
   新加取词通道时，必须同时接到 `PickCancelTarget` 决策表。
3. **保险丝是"liveness 停摆的兜底"，不是"会话最长寿命"**：
   每次存活检查都续期；否则长会话会被误撤，第二根手指随即漏给下层 App
   （2026-11 的 15s 版就是这么坏的）。

### 3.2 改动

- `SlideIndexAccessibilityService.handleModuleGestureSessionEnd`：非 graceful 分支
  `PickTouchGuard.forceDisarmAll()`。
- `PickTouchGuard.livenessCheck`：每次存活检查重置 `autoDisarm`（保险丝语义修正）。
- 新增 `PickCancelTarget` + `resolvePickCancelTarget`（纯函数，区域 > 球 > 指针 > 放行），
  服务端按它只取消命中的那一路。
- 三条通道各加同步判据 + 取消入口：
  - `FloatBallOverlay.canCancelPickSelectionForModule()` / `cancelPickSelectionForModule()`
  - `FloatingPointerOverlayWindow.canCancelPickSelection()` / `cancelPickSelection()`
    （经 HostLayout → InputHandler → Controller 透传）
- **真机复验暴露的第二个坑（2026-12-14 11:27 日志）**：`cancelModuleRegionalPickSelection`
  开头要求 `sideId.toPanelSideOrNull() != null`，而悬浮球的接管目标是 `TARGET_FLOAT_BALL=16`
  （不是边号 0..3）→ 白名单在判定前就被拒掉，模块仍拿到 keep=false，日志照旧
  `REASON_MULTI_TOUCH target=16`。已改为只校验 sessionId/target 一致，16/17 也能进决策表；
  并加一行 `多指取消判定 session=.. target=.. → REGIONAL/FLOAT_BALL/POINTER/NONE` 便于复验。

## 4. 验收判据（真机）

复现步骤：悬浮指针取词出黄框 → 另一根手指点屏幕。

| 判据 | 期望 |
|---|---|
| 模块会话结束原因 | **不出现** `REASON_MULTI_TOUCH` |
| 挡层 | **不出现** `XG:pick-guard` 残留（`dumpsys window windows`） |
| 屏幕 | 立即可滑动/点击，不需要等 60 秒 |
| 取词 | 黄框回红后继续移动能重新起黄框（会话没结束） |
| 回归 | 圆环/轮盘的多指仍按原语义结束会话（未被误吞） |

### 4.1 真机实跑结果（2026-12-14 11:55–11:56，三条通道各一次）

```
11:55:58.723 I/PickTouchGuard: arm owner=FloatBallOverlay
11:55:59.633 [module] 多指取消判定 session=3 target=16 → FLOAT_BALL     ← 球：命中
11:56:03.890 I/PickTouchGuard: session finished → disarm                  ← 会话没被打断，正常收尾
11:56:05.398 [module] 模块会话结束 sessionId=3 reason=REASON_UP target=16

11:56:06.443 I/PickTouchGuard: arm owner=FloatingPointerHoverSelectController
11:56:08.398 [module] 多指取消判定 session=4 target=1  → POINTER          ← 指针：命中
11:56:09.465 [module] 模块会话结束 sessionId=4 reason=REASON_UP target=1

11:56:11.315 I/PickTouchGuard: arm owner=RegionalPickOverlay
11:56:13.087 [module] 多指取消判定 session=5 target=1  → REGIONAL         ← 区域取词：命中
11:56:13.962 [module] 模块会话结束 sessionId=5 reason=REASON_UP target=1
```

同一窗口内 **没有** `REASON_MULTI_TOUCH`，`dumpsys` 无 `XG:pick-guard` 残留，三次会话都以 `REASON_UP` 正常结束。
（此前无黄框的注入实验也验证了反向行为：没有取词态时判定为 `NONE`，仍按默认多指语义结束——
说明豁免只在真的取词时才生效，没有误吞普通多指。）

## 5. 同一批顺带清完的账

`dialog-exit` 基线（"弹窗被条件组合导致退场动画丢失"的历史遗留）从 **9 条清到 0**：

- 圆环「选择同步方式」：三按钮横排 → 表单式两行选项（用户反馈的直接修复）
- OCR 引擎迁移（`when` 的两个弹窗）、横竖屏单选（`if`）→ 常驻 + `show`
- CloudBackup 恢复确认 / NotificationHistory「打开应用」/ FreezerAppsPicker 移除确认
  （三处 `?.let`）→ 常驻 + `show`，用 last 快照保住退场文案
- SettingsBackup 导入预览（表单 + 选中集合）、FreezerGridUi 应用操作弹窗、
  FileBrowserPanel 新建/重命名（组件本身补 `show`）→ 同上

基线现在为空，这条门锁后续全靠规则拦新增，没有历史欠账。

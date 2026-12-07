# 用户反馈分析（2026-12-04）：1.88.0「无障碍被关 / 不停开闭」

> 面向版本：1.88.0（versionCode 93，`app/build.gradle.kts:42-43`）。
> 反馈原文（QQ 群，2026-12-04）：
>
> 1. 「今天真是倒霉到家了，这个 1.8.8 突然就把无障碍权限关了，自己手动打开，它还给你关了，不停的开启开闭，最后我受不了换成 1.8.0，就好了」
> 2. 「@SYUNG 我试过一次自动关无障碍的，怎么弄都不行，差点弃用了，后了采用 shell 命令授权的方式搞好了」＋四条 `pm grant`（WRITE_SECURE_SETTINGS / READ_LOGS / DUMP / CHANGE_CONFIGURATION）。
>
> **本文只做分析：不动代码、不提交。**
> 两条反馈都没有机型 / ROM / 日志，下文的结论按「可证实的事实」与「待验证的推断」分开写。

---

## 0. 结论（先看这段）

1. **两条反馈是同一个环的两端**：系统侧（OEM 安全中心 / 反诈 / 省电管控）把 XGesture 从 `enabled_accessibility_services` 里摘掉，App 侧「辅助功能防被杀」又把它写回去。两边都在动时，用户看到的就是「手动打开 → 2 秒又被关 → 再开 → 再关」，即「不停的开启开闭」。
2. **1.80 → 1.88 的重绑 / 自愈代码一行没改**（`git diff` 为空，见 §2）。所以「1.88 特有的关闭者」不在这套代码里；1.88 真正新增的是**两个整屏无障碍窗**（移动屏幕的冻结帧、长截图的整图预览），而这类窗口在 Oplus 15+/16 上已被本项目 issue #42 用 logcat 证实会触发反诈「黑屏浮窗」规则、**开启后约 2 秒被强摘**。这是目前最可疑的新触发源。
3. **第二位用户的四条 `pm grant` 只有两条有效**：`WRITE_SECURE_SETTINGS`、`READ_LOGS` 是 manifest 声明过的；`DUMP`、`CHANGE_CONFIGURATION` 全仓库没有任何 manifest 声明，`pm grant` 会因「has not requested permission」直接失败。所谓「搞好了」= 让 App 能在被摘后立刻写回，**症状被掩盖，不是修复**；在 Oplus 这类 ROM 上它反而会把「偶发被摘」变成「2 秒级开闭循环」（issue #42 的原话）。
4. 顺带查出两个**与版本无关**的真实缺陷（§5）：开关没开也会静默改写条目、并自动借 Shizuku 补授权；`nudge` 的「删 → 睡 2.5s → 写回」不是崩溃安全的，一旦在窗口期被打断就永久丢条目，**而且之后 App 自己拒绝再补**。

---

## 1. 版本与时间线

| 版本 | versionCode | 日期 | 备注 |
|---|---|---|---|
| v1.80.0 | 90 | 2026-11-23 | 用户说「换成 1.8.0 就好了」的那版 |
| v1.86.0 | 92 | 2026-11-28 | 首次出现 `feedbackSpoken`（见 §2） |
| v1.88.0 | 93 | 2026-12-02 | 用户说的「1.8.8」；275 个提交、465 个文件 |

「1.8.8 / 1.8.0」按版本号去掉末尾零理解，即 1.88.0 / 1.80.0（仓库不存在 1.8.x 这种两段式 tag）。

---

## 2. 版本差异核查：自愈链没有改动

对下列文件做 `git diff v1.80.0 v1.88.0`，结果为空：

- `app/.../util/SecureSettingsHelper.kt`（抖动重绑的唯一实现）
- `app/.../service/OverlayServiceLifecycle.kt`（恢复编排）
- `app/.../service/OverlayGuard.kt`、`OverlayWatchdogJobService.kt`（15 分钟巡检）
- `core/overlay-host/.../AccessibilityLink.kt`、`OverlayWindowGuard.kt`（掉线判定）
- `app/.../service/OverlayService.kt`、`AccessibilityRecoverNotifier.kt`

无障碍服务本体的 diff 都是功能增量（长截图入口、模块会话 sessionId、截屏时藏边缘窗、悬浮球位置预览等），没有任何改系统设置的代码。

**唯一改变「系统可见面」的是** `app/src/main/res/xml/accessibility_service_config.xml:4`：

```xml
- android:accessibilityFeedbackType="feedbackGeneric"
+ android:accessibilityFeedbackType="feedbackGeneric|feedbackSpoken"
```

来自 `d8fe93a49`（2026-11-27，v1.86.0 起才有，v1.80.0 没有）。它把服务归类成「朗读 / 读屏」类。是否会影响某些 ROM 的无障碍守护策略**未知**，但它是 1.80 与 1.88 之间唯一被系统读到的声明差异，A/B 成本极低（见 §9.6）。

另外 1.86 还给「覆盖安装后重绑」加了 8 秒预算（`049f622cd`）：它只会让恢复更早收手，不会制造「条目被删」——写回发生在阻塞的 IO 里，协程取消不会打断那次 `Thread.sleep`，写回照常执行。

---

## 3. 「关」是谁关的：三种来源在 UI 上完全一样

系统设置里那个开关的真实数据只有两项：`ACCESSIBILITY_ENABLED` 与 `ENABLED_ACCESSIBILITY_SERVICES`（`PermissionHelper.kt:114-133` 就是按这两项判定的）。下面三种写法都会让用户看到「关」：

| 来源 | 写法 | 证据 |
|---|---|---|
| 用户手动 | 系统设置页重写列表 | — |
| 系统 / 安全中心 | `AccessibilityUtils: put ENABLED_ACCESSIBILITY_SERVICES … without com.slideindex.app`，随后 `onUnbind: accessibility service unbound by system` | issue #42 的 logcat |
| **App 自己** | `nudgeAccessibilityRebindBlocking` 第一步就是**只删自己那一条**，2.5s 后再写回 | `SecureSettingsHelper.kt:121-141` |

App 没有 `disableSelf()`，也没有任何 `ACCESSIBILITY_ENABLED=0` 的写入——它只会在「删自己 → 写回」之间制造一次约 2.5 秒的「关」。**所以「手动打开后很快又被关」既可能是系统，也可能是 App 的自愈动作，光看现象区分不了。**

---

## 4. 两个最可能的现场

### 现场 A：系统先动手（OEM 反诈 / 安全扫描 / 省电管控）

Oplus 15+/16 的 `FraudBehaviorDetectManager` 会把「空闲常驻的整屏透明无障碍窗」判成「黑屏浮窗」：调用 `com.accessibility.FraudRiskProvider` → `com.oplus.safecenter:accessibility` 等 **2000ms** → 重写 `ENABLED_ACCESSIBILITY_SERVICES` 并杀进程（issue #42，本项目日志级证据，原帖带 `dumpsys window` 与 A/B 对照）。

这与反馈里「自己手动打开，它还给你关了」逐字吻合：用户重开 → 系统 2 秒后再摘 → 用户再开……**这个循环不需要 App 参与**。HyperOS 侧也有同类机制（安全中心扫描后自动关闭、force-stop 后系统摘除无障碍）。

### 现场 B：App 先动手（自愈与系统对打）

只要用户有 `WRITE_SECURE_SETTINGS`（Shizuku / root / adb 任一），下面任一路径都会写系统设置：

| 路径 | 前置 | 频率 |
|---|---|---|
| `recoverAccessibilityBinding` 第 2 步：`ensureAccessibilityEnabled` + `nudge` | 开了「辅助功能防被杀」 | 每次进程启动、Shizuku binder 到达、15 分钟巡检、掉线恢复 |
| 同函数第 4 步：`tryNudgeAccessibilityRebindThrottled` | **不需要开关**；缺权限时还会自动 `grantViaShizuku` | 同上（`OverlayServiceLifecycle.kt:152-160`、`:192-200`） |
| `OtpAccessibilitySettingsHelper.ensureAccessibilityEnabled` | 验证码自动填充入口 | 用户点相关入口时 |

触发点：`SlideIndexApp.kt:1624-1632`（每次 `Application.onCreate`）、`ShizukuInitializer.kt:32-53`（binder 到达）、`OverlayWatchdogJobService.kt:51`（15 分钟）、`EdgeOverlayHost.kt:844-848` + `:405-449`（15s 探活、2 次失败判掉线）、`NotificationBootReceiver`（开机 / 覆盖安装）。抖动本身由 `NudgeThrottle` 限到 **60 秒一次**（`NudgeThrottle.kt:27`）。

两个现场都会表现为「开→关→开」。区分只看日志：出现 `AccessibilityRisk` / `closeAccessibilityAndReport` / `FraudBehaviorDetectManager` 就是 A；出现 `recoverAccessibilityBinding: nudged` / `nudge` 且 2.5s 后条目恢复就是 B。

---

## 5. 两个真实缺陷（与版本无关，建议单独立项）

### 5.1 没开开关也会被静默改写

`recoverAccessibilityBinding` 第 2 步受 `settings.accessibilityKeepAliveEnabled` 保护，但第 4 步没有（`OverlayServiceLifecycle.kt:152`），并且第 4 步会先 `grantViaShizuku`（`:195-197`）。也就是说：**装了 Shizuku 的用户即使从没开过「辅助功能防被杀」，App 也会自动给自己补 `WRITE_SECURE_SETTINGS` 并改写系统无障碍列表。**「我没开这个开关」不能作为排除 App 的依据。

### 5.2 `nudge` 不是崩溃安全的

顺序是「读列表 → 删掉自己 → `Thread.sleep(2.5s)` → 写回 + `ACCESSIBILITY_ENABLED=1`」（`:121-141`）。若进程在这 2.5 秒内被杀（OEM 清理、崩溃、force-stop、升级），条目就**永久缺失**。更糟的是此后 `nudgeAccessibilityRebindBlocking` 第一行：

```kotlin
if (!PermissionHelper.isAccessibilityServiceEnabled(context)) return false   // :100
```

**条目缺失时它直接放弃**（开头的守卫就是这一行），App 永远不会再把自己补回去（只有开了「防被杀」的 `ensureAccessibilityEnabled`，或验证码入口的 `OtpAccessibilitySettingsHelper.ensureAccessibilityEnabled`，能补）。于是：用户手动开 → 若链路仍判「未连接」→ 下一次 nudge 又删 → 用户再开……这条路径可以独立解释「自己手动打开，它还给你关了」。

修法（下一轮）：先 `ensure` 再 nudge；把「待恢复」落盘，下次启动无条件补；条目缺失时走 `ensure` 而不是 `return false`；两次写之间不要用可被进程死亡打断的睡眠窗口。

---

## 6. 整屏无障碍窗清单（1.88 新增了两个，最可疑的新触发源）

| 窗口 | 尺寸 | 出现时机 | 代码 |
|---|---|---|---|
| 移动屏幕冻结帧 | `MATCH_PARENT × MATCH_PARENT`，整屏截图 | 使用「移动屏幕」动作期间（**1.88 新增**） | `MoveScreenOverlay.kt:352-365` |
| 长截图整图预览 | `fullScreen = true`，整屏图片 | 长截图完成后预览（**1.88 新增**） | `LongScreenshotOverlay.kt:175` + `OverlayComposeDialogHost.kt:40,318-338` |
| 悬浮球 display 层 | `MATCH_PARENT × MATCH_PARENT`，透明 | 悬浮球显示期间（既有） | `FloatBallOverlay.kt:1294`、`:1700-1702` |
| 侧边 presentation 宿主 | 整屏透明 | 空闲已按 ROM 摘除 | `SideOverlayWindowManager.kt:184-212`、`EdgeIdlePresentationPolicy.kt:20` |

issue #42 的结论是「**任何**空闲的 ~100% 屏 `TYPE_ACCESSIBILITY_OVERLAY` 都会触发这条反诈规则，补一个窗只是补一个洞」。1.88 恰好新增了两个「整屏 + 整屏图像」的窗：冻结帧比透明窗更接近「黑屏浮窗」的画像。若反馈者在这两天用过「移动屏幕」或看过长截图预览，这就有了完整的因果链。

需要注意：这条规则只在 Oplus 15+/16 上被证实；反馈者若不在 Oplus，则回到「HyperOS / ColorOS 类安全管控 + 用户手动重开」的现场 A，结论方向不变，只是触发源待定。

---

## 7. 第二位用户的方法逐条评估

```text
pm grant com.slideindex.app android.permission.WRITE_SECURE_SETTINGS   ✅ 已声明（AndroidManifest.xml:50-52）
pm grant com.slideindex.app android.permission.READ_LOGS               ✅ 已声明（:24），用于剪贴板监听与诊断日志，与无障碍无关
pm grant com.slideindex.app android.permission.DUMP                    ❌ 全仓库无声明，命令报 "has not requested permission"
pm grant com.slideindex.app android.permission.CHANGE_CONFIGURATION    ❌ 同上
```

- 真正起作用的只有第一条：它把 App 的「防被杀」从「只能发通知」变成「能静默写回」。所以「好了」的实质是**被摘掉的瞬间又被 App 写回去，用户看不见了**，不是不再被摘。
- 副作用正是本反馈的核心：在会主动摘无障碍的 ROM 上，写回 → 2 秒后再摘 → 再写回，就是「不停的开启开闭」（issue #42 已实测这个环）。
- 因此**不建议**把这份命令清单当作通用解法回复用户；它会让「偶发」升级成「循环」，还会让真正的原因更难查。

---

## 8. 需要向反馈者要的证据

1. 机型 / ROM 版本 / Android 版本（决定是否 Oplus 反诈、HyperOS 管控）。
2. 是否装过 Shizuku / root / 给过 `WRITE_SECURE_SETTINGS`；是否开过「后台与权限 → 辅助功能防被杀」。
3. 反馈前是否用过 1.88 的新动作：移动屏幕、长截图（含预览）。
4. logcat（复现时抓，过滤词见下）+ 出问题后立刻：
   ```text
   adb shell settings get secure enabled_accessibility_services
   adb shell dumpsys window windows | grep -E "ACCESSIBILITY_OVERLAY|com.slideindex"
   ```
5. App 内「设置 → 关于/诊断 → 复制诊断报告」全文（含「无障碍链路」小节）。

logcat 判据：

| 看到什么 | 结论 |
|---|---|
| `FraudBehaviorDetectManager` / `accessibility_black_screen_event` / `closeAccessibilityAndReport` / `AccessibilityRisk` | 系统侧强摘（现场 A）；再对窗口清单定位是哪个 `XG:*` 整屏窗 |
| `onUnbind: accessibility service unbound by system` + 2.5s 后列表恢复 | App 的 nudge（现场 B） |
| `recoverAccessibilityBinding: nudged` / `OverlayGuard` 的 `watchdog result=` | 自愈在工作，需看它为什么一直判「未连接」 |

---

## 9. 复现与二分（不改代码就能做）

1. **先确认「关」的施动方**：按 §8.4 在「被关」的一瞬间抓设置值与窗口清单。
2. **二分浮层**（issue #42 的 A/B 方法）：只留触钮 → 复测；再关悬浮球 → 复测；再禁用移动屏幕 / 长截图动作 → 复测。哪一项关掉后开关不再掉，触发源就是它。
3. **确认权限前提**：`adb shell dumpsys package com.slideindex.app | grep -E "WRITE_SECURE_SETTINGS|READ_LOGS"`，并检查「辅助功能防被杀」开关状态。
4. **区分「覆盖安装」与「版本回归」**：让反馈者做一次干净安装（卸载 → 装 1.88.0 → 重新授权）再复测。降到 1.80.0 在 UI 安装器上必须先卸载，本身就会清掉风险记录 / 残留窗口 / 旧的权限状态——「降级就好」不能直接证明是代码回归。
5. **关掉 Shizuku 特权复测**：若只有 App 侧在写，关掉特权后循环应该停止（App 无法再写回）。
6. **`feedbackSpoken` A/B**：出一个 `feedbackGeneric` 的 1.88.0 包（改一行 XML），同机同步骤复测。这是 1.80→1.88 唯一的声明面差异，成本最低的一个变量。

---

## 10. 修复建议（下一轮，本轮不动）

| 优先级 | 事项 | 理由 |
|---|---|---|
| P0 | `nudge` 崩溃安全：先 `ensure` 再抖动；「待恢复」落盘；条目缺失时走 `ensure` 而不是 `return false` | §5.2，能独立造成「永久被关 + 手动打开又被关」 |
| P0 | `onUnbind` 时读一次 `ENABLED_ACCESSIBILITY_SERVICES`：条目已被外部删掉 → 只通知、不对抗；条目还在但连接死 → 才 nudge | 现在两种情况都走同一套重绑，和系统守护对打 |
| P0 | 第 4 步也受「辅助功能防被杀」开关控制；未开开关时不要自动 `grantViaShizuku` | §5.1，用户明确关掉的能力不该静默生效 |
| P1 | 空闲态不保留任何整屏 a11y 窗：`XG:ball-display` 缩到内容/阈值以下或空闲摘除；新动作用完确认窗已摘 | issue #42：整屏窗是反诈规则的靶子，1.88 又多了两个 |
| P1 | 诊断报告记录 `ENABLED_ACCESSIBILITY_SERVICES` 的每次变更（旧值/新值/写入者/时间） | 现在只有次数，没有「谁写的」，这次反馈就卡在这里 |
| P2 | 「辅助功能防被杀」的说明改成「会改写系统无障碍列表」并给出风险提示 | 现在的描述只说明「自动恢复」，用户不知道它会删条目 |

---

## 11. 不建议做的事

- 把四条 `pm grant` 当修复发给用户（§7）。
- 在没有 logcat / 窗口清单的情况下直接判定「1.88 代码回归」并大改重绑逻辑（§2：这套代码没改）。
- 依据「降级到 1.8.0 就好了」下结论——UI 安装器上降级要先卸载重装（§9.4）。
- 用「关掉防被杀开关」来排除 App 侧：第 4 步不看这个开关（§5.1）。

---

## 12. 参考

- 本项目 issue #42：OxygenOS 16 Safe Center 反诈强摘无障碍（含 `dumpsys window`、A/B 对照与「WRITE_SECURE_SETTINGS + keep-alive 造成 2 秒循环」的实测）：<https://github.com/qpst4/XGesture/issues/42>
- 第三方（非本项目）HyperOS force-stop 摘除无障碍的记录，仅作「系统侧会主动摘」的旁证：<https://github.com/chkndrp/hyperos-accessibility-fix>
- `docs/a11y-regression-checklist.md`（无障碍链路回归清单，§3 掉线场景）
- `docs/multiprocess_refactor_plan.md`（历史「主进程误判掉线」的教训）

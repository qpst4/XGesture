# 真机验证清单：A3 / A4 / A5（2026-12-14）

> 这三条修复都有单测，但**触发条件在 JVM 里造不出来**，所以必须真机走一遍。
> 配套工具：[scripts/verify-device-fixes.ps1](../scripts/verify-device-fixes.ps1)（抓日志 + 按特征判定）。
> 设备：`adb devices` 里任一 `device` 条目即可（无线调试也行，2026-12-14 实测可用）。

## 0. 一次性准备

```powershell
pwsh scripts/verify-device-fixes.ps1 -Action start
```

它会清空 logcat 缓冲并记下开始时间。**接下来做动作，做完再 `-Action stop`**。
中途不要重启手机（重启会丢缓冲，重跑一次 start 即可）。

## 1. A4：快速工具面板在收起动画期内重开（最值钱，30 秒）

修复内容：`dismiss()` 先置 `visible=false`、延时一帧动画才拆窗；旧代码在这 180ms 内重开时
会 `attach` 一个还挂着的窗口，被重复挂载检查拒绝 → `show()` 返回 false → 动作失败。

**步骤**

1. 设置 → 手势 → 任一边缘手势 → 动作选 **「快速工具（悬浮窗）」**
2. 划开面板 → **点面板外收起** → **半秒内立刻再划一次**
3. 连做 3 次

**期望**：每次都能正常打开；**失败表现**：划了没反应（旧 bug）。

**日志判据**（`-Action stop` 自动判）：
- 出现 `OhoQuickToolsOverlay: show: reclaiming window from dismissing panel` → 修复生效
- 出现 `OhoQuickToolsOverlay: attach failed` → **失败**

## 2. A3：取词挡层被系统摘掉后能否补挂（ROM 相关，1 分钟）

修复内容：`reattachIfDetached` 复用同一个 `WindowAttachment` 调 `attach`，而 `attach` 在
`view != null` 时直接拒绝 —— 补挂**永远失败**，每 500ms 打一条 `re-attach failed`。

**步骤**

1. 绑一个手势到 **「区域截图&取词」**（或全屏截图取词）→ 触发，进入取词状态
2. **第二根手指**点屏幕别处（下层 App 的位置），多点几次

**期望**：第二指不会点开下面的 App。
**注意**：MEIZU 这类不摘窗的 ROM 可能全程没有 `guard detached`，此时只能证明"没变坏"。

**日志判据**：
- `PickTouchGuard: guard detached while session alive → re-attach` 出现且**没有** `re-attach failed` → 修复生效
- 出现 `re-attach failed` → **失败**

## 3. A5：贴边卡片按住时被移除（慢性问题，1 分钟）

修复内容：定时器在"按住"时自我重排前把 `entry.autoCollapse` 置空，句柄丢失；
`removeEntry` 又不复位 `interacting`，于是回调每 1.5s 唤醒主线程且永不停止，并强引用
`entry → View → Context`。

**步骤**

1. 消息样式设 **「贴边卡片」**，自动收起 **5 秒**，同时显示 **1 条**
2. 来一条通知 → 卡片展开 → **按住卡片不放 3 秒** → 松手（不应自己闪没，松手后 5 秒正常收起）
3. 再来 2 条通知，把旧卡挤掉（数量淘汰），观察有没有卡顿 / 残影

**期望**：卡片正常收起、无残留、无卡顿。
**日志判据**：这条**没有日志特征**（泄漏表现为循环重排），脚本只能统计 `autoCollapse armed`
次数供参考；结论靠眼睛。

## 4. 收尾

```powershell
pwsh scripts/verify-device-fixes.ps1 -Action stop
```

把打印出来的判定表贴回对话即可；日志落在 `.tmp/device-fixes-logcat.txt`（不进版本库）。
如果只想离线复算一份别人给的日志：

```powershell
pwsh scripts/verify-device-fixes.ps1 -Action stop -LogFile path\to\logcat.txt
```

## 5. 顺带确认（可选）

A2 取词选区修复（越界崩溃）没有专门的日志特征，但真机上最容易撞到越界 selection 的路径是：
**全屏截图取词 → 全选 → 立刻切到编辑模式 / 立刻点按钮**。看到崩溃即为回归。

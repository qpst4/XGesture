# 悬浮窗层级（Z-order）与常驻生命周期规范

> 起因：2026-12 修复「任务切换器面板显示在 Dock 主体上方、却被 Dock 快捷开关行与媒体行挡住」的夹心层 Bug（提交 `3d8bde5b8`）。

## 1. 核心原理

在 Android `WindowManager` 中，**同 `windowType` 的悬浮窗之间的上下层级（Z-order）完全由 `addView` 的先后顺序决定**（后 `addView` 压在先 `addView` 之上）：

- 只调用 `updateViewLayout(...)` 或切换根视图的 `View.VISIBLE` / `View.INVISIBLE` / `View.GONE`，**不会改变窗口在 WMS 中的 Z-order**。
- 调用 `removeView` / `removeViewImmediate` 摘除窗口后，下次再 `addView` 挂载，**会把该窗口推到同 `windowType` 所有现存窗口的最顶层**。

### 为什么会出现“夹心层”

任务切换器所在的 `presentationContainer`、Dock 主体（`XGestureDock:Visual` / `XGestureDock:Touch`）、Dock 快捷开关行（`XGestureDock:Toolbar`）与媒体/控制扩展小窗（`XGestureDock:ToolbarPopup`）均使用 `OverlayWindowTypes.overlayWindowType(...)`（无障碍开启时同为 `TYPE_ACCESSIBILITY_OVERLAY`）：

1. **Dock 主体**：常驻窗口，隐藏仅切 `View.INVISIBLE`，不拆窗。
2. **任务切换器（`presentationContainer`）**：常驻组合模式下同样不拆窗，打开面板仅走 `updateViewLayout`，不会重新 `addView` 置顶（见 `SideOverlayWindowManager.kt`）。
3. **快捷开关行与媒体/控制小窗**：此前每次折叠、按下 Dock 或收起时都会 `removeViewImmediate`，下次显示或点开媒体行再 `addView`，导致其 Z-order 被反复推到 `presentationContainer` 之上，形成：
   `Dock 主体 < 任务切换器 < 快捷开关行 / 媒体行` 的夹心层。

## 2. 硬性规范

1. **禁止用“拆窗 + 重建”代替常规显隐**：
   - 凡需位于内容面板（如任务切换器、快速启动器、索引）下方的附属悬浮窗（如 Dock 主体、`Toolbar`、`ToolbarPopup`），常规隐藏必须保持窗口常驻，仅将根视图设为 `View.GONE` / `View.INVISIBLE` 并通过状态开关卸载内部 Compose UI。
   - 若组内存在按触发才展开的子小窗（如 `XGestureDock:ToolbarPopup`），应在主窗首次挂载时一并预挂载（初始 `View.GONE`），避免首次展开时 `addView` 窜层。
   - 仅在功能彻底关闭、服务停止或组件 `destroy()` 时调用 `removeViewImmediate` 释放窗口。
2. **确实需要置顶的 chrome**：
   - 只有明确设计为“压在面板上方”的交互层（如边缘触钮、悬浮球），才允许通过显式的 `chromeZOrderFront` 状态 + `remove+add` 机制拉回最前。

## 3. 排查口诀

遇到“某悬浮窗莫名压在全屏面板上方，但它的主窗口却在面板下方”时：

1. 先核对两者 `windowType` 是否相同（`OverlayWindowTypes`）。
2. 全局搜索该浮窗的 `addView` / `removeView`，排查是否在常规显隐/触摸交互中发生了拆窗重建。

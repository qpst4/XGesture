# 悬浮窗模糊规范（硬规则）

> 适用范围：应用内通过 `ViewRootImpl.createBackgroundBlurDrawable()` / `setupBackgroundBlur()`
> 创建的系统 View 级模糊（`android.graphics.drawable.BackgroundBlurDrawable`），Android 12+。
> 窗口级 `FLAG_BLUR_BEHIND` + `setBlurBehindRadius()` 走 SurfaceFlinger 原生合成，不受本文的
> `BackgroundBlurDrawable` 约束，但同样要遵守「能否模糊统一问 `OverlayBlurGate`、失败回落实色」。
>
> 起因：
> - 2026-12 剪贴板浮窗 / 屏幕翻译控制条关闭时，`removeView()` 先销毁硬件渲染器、窗口稍后才
>   detach，同帧重绘走 `ViewRootImpl.drawSoftware()`，把 `BackgroundBlurDrawable` 画到软件
>   Canvas 上触发 `IllegalArgumentException: Software rendering doesn't support drawRenderNode`。
> - 快速启动器打开文件夹后，面板与文件夹共用同一个 `LocalFrostedGlassDrawable`；第二块模糊的
>   bounds 覆盖第一块，导致外层面板失去模糊、文件夹有模糊。

## 1. 何时允许模糊

1. 唯一的决策入口是 `OverlayBlurGate`（用户开关 × 系统跨窗模糊能力）以及
   `canBlurInOverlay()`（再加窗口是否硬件加速）。不要在业务层自己拼条件。
2. 任何一项不成立都退回**不透明实色底**（`solidFallbackColor`），**禁止**塌成半透明 tint 或
   完全透明。
3. 调用 `setupBackgroundBlur(...)` 等可能失败的入口必须消费返回值；失败后把内容侧
   的“有模糊”标记（如 `LocalComponentFloatWindowBlur`）置 false，并铺回实色底。
4. 组件浮窗的窗口级模糊受 `spec.isWidgetPanelCardBlurEnabled` 门控
   （`widgetPanelBlurModeId` 为 2/3 才挂）；默认 1 时本身就是实色兜底。测试时必须先切到对应档位。

## 2. View 背景的硬约束

1. **禁止把裸 `BackgroundBlurDrawable` 直接设为 `view.background`。**
   一律走 `setupBackgroundBlur()` / `RegionBlurBackdrop`（内部统一包成
   `HardwareOnlyBackgroundBlurDrawable`）。直接拿到系统 drawable 的地方（如页面滚动控制条）
   也必须自行包装后再使用。
2. 包装类的职责：
   - 硬件 Canvas：原样转发给系统 `BackgroundBlurDrawable`，模糊行为不变；
   - 软件 Canvas：不调用系统 `draw`，改画同圆角纯色底（颜色取 `setColor` 的 tint，
     透明度再乘 `setAlpha` 记录的值）；
   - 通过 `DrawableWrapper` 转发 bounds / callback / state / outline 等，保证模糊矩形正确。
3. 类型判断统一用 `isBackgroundBlurDrawable(drawable)`（识别包装类、裸系统 drawable 以及
   `LayerDrawable` 中的模糊层）。**禁止**再写
   `javaClass.name.contains("BackgroundBlurDrawable")` 这类字符串判断。
4. 包装类的方法（`setBlurRadius` / `setCornerRadius` / `setColor`）用强类型调用。不要对这些
   方法做字符串反射，否则 release 开启 R8 混淆后会 `NoSuchMethodException`。系统 drawable 的
   反射只允许发生在系统类本身上。
5. 绘制期判断用 `canvas.isHardwareAccelerated`，不要用 `View.isHardwareAccelerated` 代替：
   后者在硬件渲染器已被销毁但 `mAttachInfo` 尚未清空时仍可能是 true。

## 3. 一张 drawable 只能画一个矩形

1. `LocalFrostedGlassDrawable` 每个实例只持有**一张**系统 `BackgroundBlurDrawable`，
   对应**一个** RenderNode / 一个矩形。
2. 同一帧需要多个不同区域（如快速启动器面板 + 文件夹、快捷轮盘的羽化多层）时，必须
   **每层各建一个 `LocalFrostedGlassDrawable` 实例**，各自 setBounds / draw。
3. 本帧不再使用的层必须调用 `clear()`（把内部 alpha 置 0），否则上一帧的模糊区域会继续
   留在合成里。参考实现：`QuickLauncherRenderer` 的 `frostedGlassDrawable` /
   `folderFrostedGlassDrawable`，以及 `QuickWheelBackdropDim` 的 `blurLayers`。
4. 不要在运行时修改同一个 drawable 的 radius / color 后在多个位置复用；如需不同外观，
   拆成不同实例。

## 4. 窗口关闭 / 重挂的生命周期

1. 普通 `WindowManager.removeView(view)` 对应的 `ViewRootImpl.die(false)` 会**先同步销毁
   硬件渲染器**并 `mAttachInfo.mHardwareAccelerated = false`，然后才通过 `MSG_DIE` 异步
   detach。中间同帧的 traversal 会走 `drawSoftware()`。
2. 因此，**关闭带模糊的浮窗前**：
   - 先用 `isBackgroundBlurDrawable(view.background)` 判断并摘掉模糊背景（或替换为纯色/置 null）；
   - 优先使用 `removeViewImmediate(view)`；通过 `WindowAttachment` 时用
     `detach(immediate = true)`。
   两步都要做：即使 `removeViewImmediate()` 在 traversal 中退回异步路径，绘制期包装也接得住。
3. 挂载时 `setupBackgroundBlur` 里的 `isAttachedToWindow && !isHardwareAccelerated` 检查只能
   拦截“一开始就是软件窗口”，不能拦截“挂上后渲染器被销毁/窗口转软件”。**绘制期包装是最终
   防线，任何关闭路径都不能省。**
4. 窗口被系统摘掉再重挂（`ViewRootImpl` 更换）时，旧 drawable 已失效：
   - `setupBackgroundBlur` 用 `blurViewRoots` 校验当前 `ViewRootImpl` 后重建；
   - `LocalFrostedGlassDrawable` 用 `lastViewRootImpl` 校验后重建；
   - 调用方在 attach / 重组 / 重试路径上要重新触发 `setupBackgroundBlur`。

## 5. 代码入口速查

| 位置 | 职责 |
|---|---|
| `core/overlay-host/.../OverlayBlurGate.kt` | 用户开关 × 系统跨窗模糊的唯一决策点 |
| `core/overlay-host/.../LocalFrostedGlassBackdrop.kt` | `HardwareOnlyBackgroundBlurDrawable`、`isBackgroundBlurDrawable()`、`setupBackgroundBlur()`、`LocalFrostedGlassDrawable`（含 `clear()` / Canvas 路径） |
| `core/overlay-host/.../WindowAttachment.kt` | 浮窗挂载/拆卸；关闭用 `detach(immediate = true)` |
| `app/.../widget/component/RegionBlurBackdrop.kt` | 区域模糊（包装后设为 `view.background`，失败回调调用方铺实色） |
| `app/.../widget/component/ComponentFloatOverlayWindow.kt` | 组件浮窗：`blurVisible` 消费 `setupBackgroundBlur` 返回值；`dismiss()` 清模糊 + `removeViewImmediate` |
| `app/.../pagescroll/PageScrollControlBar.kt` | 直接 `createBlurDrawable` 的包装示例（`LayerDrawable` 里放包装类） |
| `app/.../translate/overlay/ScreenTranslationOverlayManager.kt` | 屏幕翻译控制条：`detachControlBar()` 清模糊 + `detach(immediate = true)` |
| `app/.../overlay/QuickLauncherRenderer.kt` | 多区域模糊的每层独立 drawable 示例（面板 / 文件夹） |
| `feature/overlay-panels/.../quickwheel/QuickWheelBackdropDim.kt` | 羽化多层模糊的每层独立 drawable 示例 |

## 6. 回归验证清单

- 设备/系统：Android 12+，系统开启跨窗模糊（部分 ROM 省电模式会关闭）；关掉全局模糊时
  所有路径必须回退实色，不能出现半透明无底。
- 组件浮窗需把 `widgetPanelBlurModeId` 调到 2 或 3（卡片 / 全部）。
- 逐条验证关闭方式：上滑小横条、关闭按钮、点窗外、自动关闭、输入法收起、切换组件。
- 屏幕翻译控制条：翻译后点关闭按钮。
- 快速启动器：进入文件夹时面板与文件夹**同时**有模糊；关闭文件夹后不得残留文件夹模糊区域；
  面板隐藏 / 重开、窗口重挂后仍正常。
- 带模糊的 ComposeView 路径需在 **release（R8 minify）** 包上再验证一次，确认
   `BackgroundBlurDrawable` 的 `setBlurRadius` / `setCornerRadius` / `setColor` 反射没有被混淆破坏。
- 编译检查：`.\gradlew.bat :app:compileFullDebugKotlin --offline`；必要时补充
  `:app:compileFullReleaseKotlin --offline`。

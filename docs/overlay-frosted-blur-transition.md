# 毛玻璃悬浮窗面板：展示与退场动效范本

> 姊妹篇：[blur-strategies.md](blur-strategies.md)（模糊技术选型）。
> 本范本沉淀自 **搜索面板（`SearchPanelOverlayWindow` / `SearchPanelScreen` / `SearchPanelChrome`）** 的真机实战调优，作为所有基于 `ComposeView` + `LocalFrostedGlassBackdrop` 的悬浮窗面板在**展示、跟手、退场**时的标准做法。

---

## 1. 为什么毛玻璃悬浮窗容易「穿帮」？

`LocalFrostedGlassBackdrop`（`core/overlay-host/.../LocalFrostedGlassBackdrop.kt`）底层是通过 `AndroidView` 嵌入原生 `FrameLayout`，再挂载系统级 `BackgroundBlurDrawable`（由 SurfaceFlinger 直接按该 View 的屏幕圆角矩形做后方模糊）。

它与 Compose 绘制管线存在一个硬边界：

- **Compose 外层的 `AnimatedVisibility(fadeIn / fadeOut)` 和 `Modifier.graphicsLayer { alpha = ... }` 只作用于 Compose Canvas，管不住内嵌 `AndroidView` 的系统级模糊层。**

如果不做显式同步，真机必然出现两类穿帮：

1. **入场穿帮**：当内容层为了等待键盘或异步状态把 `alpha` 设为 `0f` 时，文字、图标和底色确实隐身了，但屏幕上会**提前露出一块对应卡片形状的毛玻璃模糊轮廓**。
2. **退场残留**：点击空白处或按返回键关闭时，Compose 的 `fadeOut` 把文字与底色淡没了，但毛玻璃模糊块依然满模糊停在原地，直到退场延迟结束窗口 `View.GONE` 那一帧才**突然“啪”一下消失**。

---

## 2. 卡片毛玻璃的标准处理范式（4 条规则）

### 规则 1：始终铺一层同色系半透明磨砂底色垫底
卡片底层先画一层受 Compose `alpha` 控制的 `fallbackColor`（与模糊 tint 同色系），再在其上按条件挂载 `LocalFrostedGlassBackdrop`。这样在退场瞬间撤掉原生模糊层时，卡片视觉不会突然变透明或变黑，而是由半透明磨砂底色承接平滑 `fadeOut`。

### 规则 2：用 `CompositionLocal` 下发内容显隐透明度
不要层层透传参数，直接在面板 Chrome 模块定义一个内部 `CompositionLocal`（默认值 `1f`），由面板根层统一注入：

```kotlin
internal val LocalPanelContentRevealAlpha = compositionLocalOf { 1f }
```

### 规则 3：入场同步挂载模糊层与阴影
卡片内读取 `revealAlpha`，**仅在 `revealAlpha > 0.01f` 时才挂载 `LocalFrostedGlassBackdrop` 和 `Modifier.shadow(...)`**（避免隐身阶段连投影一起露出来）：

```kotlin
val revealAlpha = LocalPanelContentRevealAlpha.current
val renderNativeCardBlur = cardBlurActive && revealAlpha > 0.01f

Box(
    modifier = modifier
        .fillMaxWidth()
        .then(
            if (revealAlpha > 0.01f) {
                Modifier.shadow(elevation = cardElevation, shape = cardShape, clip = false)
            } else {
                Modifier
            },
        )
        .clip(cardShape)
) {
    Box(modifier = Modifier.matchParentSize()) {
        Box(modifier = Modifier.matchParentSize().background(fallbackColor))
        if (renderNativeCardBlur) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = cornerPx,
            )
        }
    }
    // 卡片内容...
}
```

### 规则 4：退场首帧立刻撤掉原生模糊层
在面板根层计算提供给 `CompositionLocal` 的值时，**只要进入退场（`!visibilityState.targetState`）就立刻置为 `0f`**；同时外层 `graphicsLayer { alpha = contentRevealAlpha }` 保持原值，交给 `AnimatedVisibility` 完成 `fadeOut`：

```kotlin
val cardNativeBlurAlpha = if (visibilityState.targetState) contentRevealAlpha else 0f
CompositionLocalProvider(LocalPanelContentRevealAlpha provides cardNativeBlurAlpha) {
    // 面板内容...
}
```

**视觉效果**：点空白处或返回关闭的瞬间，原生模糊层立即退出，半透明磨砂底色 + 文字 + 图标随 `fadeOut(140ms)` 同步丝滑消失，彻底消灭“面板没了模糊还留着”的拖尾。

---

## 3. 原生 View 悬浮窗（`View.background` / 投影）规范

当悬浮窗直接使用原生 `FrameLayout` + `setupBackgroundBlur(view, ...)` 时，同样适用上述规则，外加投影与退场约束：

1. **退场立刻切换为半透明纯色底**：在开始 `ViewPropertyAnimator.alpha(0f)` 退场动画前，立即将 `view.background`（`BackgroundBlurDrawable`）替换为同圆角、同 `tintColor` 的 `GradientDrawable`（并阻止 `post` 异步兜底回写），让底色随 `view.alpha` 同步淡出。
2. **用外层 `ShadowHost` 缓冲 + 子视图原生 `elevation`**：不要把 `elevation` 直接设在贴着 `WindowManager` 窗口边界的根视图上（易被窗口裁切或触发部分 ROM 的异常黑框）；应由外层透明宿主留出 `10~12dp` padding 并设置 `clipChildren = false / clipToPadding = false`，内部面板子视图再设 `elevation`（配合 `Outline` 提供标准双层硬件阴影，且原生跟随 `panel.alpha` 同步退场，不垫在毛玻璃底下）。

---

## 4. 窗口级整屏模糊（`FLAG_BLUR_BEHIND`）的配合

如果面板同时支持窗口级整屏模糊（`WindowManager.LayoutParams.FLAG_BLUR_BEHIND`）：

1. **合并进单次 `updateViewLayout`**：在 `applyPanelShellActive()` / `applyPanelShellPassive()` 时把 `FLAG_BLUR_BEHIND` 与 `blurBehindRadius` 一起写进 `layoutParams`，不要等 Compose 首帧组合完再在 `LaunchedEffect` 里补打一次 `updateViewLayout`。
2. **仅在真实变化时更新**：记录已应用的 `appliedBlurRadiusPx` 与标志位状态，参数未变时跳过 `wm.updateViewLayout`，减少主线程 IPC。

---

## 5. 呼出速度与带输入框面板的键盘同步范式

如果毛玻璃浮层面板同时承担**高频呼出**或**自动弹键盘**职责，配套遵循以下 4 点：

1. **窗口复用 + 空闲预热**：
   - 无障碍服务就绪后延迟 3~4 秒空闲预热隐藏壳（`GONE` + `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`）；
   - `dismiss()` 退场动画结束后只退回 passive 隐藏态，**不拆窗口**（仅在语言切换、需抢 z-order、或服务 `onUnbind`/`onDestroy` 时销毁）；
   - 退场时必须完整复位会话级 UI 状态（菜单、展开态、模式切换等），避免复用残留。
2. **延后非首帧重活**：全量刷新数据、建索引等操作延后 ~280ms 执行，首帧直接消费内存缓存，避免与入场动画抢 CPU 或在中途触发二次重组。
3. **单一数据源逐帧 IME 跟手**：
   - 窗口 `softInputMode` 使用 `SOFT_INPUT_ADJUST_NOTHING`（不要与手动 `padding(bottom = ...)` 同时混用 `SOFT_INPUT_ADJUST_RESIZE`）；
   - 在窗口根 `FrameLayout` 上挂 `OnApplyWindowInsetsListener` + `WindowInsetsAnimationCompat.Callback`，向 Compose 暴露逐帧 `imeBottomPx`，底部留白直接取 `maxOf(liveImeBottomPx, liveNavBottomPx)`，**禁止混用“猜测预占位高度”和 `animateIntAsState` 双轨切换**（会造成下坠 + 回弹两下抖动）。
4. **底栏文本模式同步键盘显隐**：
   - `TextField` 在 `t = 0` 即进入组合抢焦点拉起键盘，避免卡死；
   - 内容透明度按键盘真实升起高度 `imeLiftPx / 140.dp` 从 `0 → 1` 逐帧同步淡入，**达到 `1f` 后立一次性锁**（防止后续用户手动收起键盘时面板跟着隐身），外加 `280ms` 兜底超时兼容外接物理键盘。

---

## 6. 反例与正例速查

| 做法 | 结果 | 结论 |
|---|---|---|
| 直接把 `LocalFrostedGlassBackdrop` 放进 `AnimatedVisibility(fadeIn/fadeOut)`，不做显隐同步 | 键盘前底部先露模糊轮廓；关闭时内容先淡没、模糊块最后突然消失 | **禁止** |
| 为避免底部干等键盘，先按历史键盘高度悬空预占位 + `animateIntAsState` 双轨补间 | 面板先悬在屏幕中央，键盘一动先暴跌再爬升，结束时又回缩再弹回（抖动两下） | **禁止** |
| 每次 `dismiss()` 都 `destroyWindow()` 重建 `ComposeView` | 每次呼出都是冷建窗 + 冷组合，明显卡顿 | **禁止**（高频面板） |
| `LocalPanelContentRevealAlpha` 控制模糊层与阴影挂载 + 退场首帧置 `0f` + 单一数据源 IME 跟手 + 复用预热壳 | 入场无穿帮、贴键盘顺滑升起、退场无模糊残留、热呼出秒开 | **推荐范本** |

---

## 7. 参考实现

- 窗口复用、参数合并与逐帧 IME 跟踪：`feature/overlay-panels/src/main/java/com/slideindex/app/overlay/searchpanel/SearchPanelOverlayWindow.kt`
- 键盘同步显隐、退场撤模糊与重活延后：`feature/overlay-panels/src/main/java/com/slideindex/app/overlay/searchpanel/SearchPanelScreen.kt`
- 卡片毛玻璃与阴影显隐同步：`feature/overlay-panels/src/main/java/com/slideindex/app/overlay/searchpanel/SearchPanelChrome.kt`
- 空闲预热与服务退出清理：`app/src/main/java/com/slideindex/app/service/SlideIndexAccessibilityService.kt`

- 触控板退场撤模糊与挖空自绘投影：`app/src/main/java/com/slideindex/app/screencontrol/ScreenControlShadowHost.kt`、`app/src/main/java/com/slideindex/app/screencontrol/ScreenControlPanelView.kt`、`app/src/main/java/com/slideindex/app/screencontrol/ScreenControlOverlay.kt`
- 微件浮窗退场撤模糊：`app/src/main/java/com/slideindex/app/widget/component/ComponentFloatOverlayWindow.kt`
- 拖拽流转栏与预览气泡退/入场同步：`feature/overlay-panels/src/main/java/com/slideindex/app/overlay/dragdrop/DragDropFlowBarCompose.kt`

---

## 8. 真机验收清单

新增或改造毛玻璃悬浮窗面板时，真机至少逐项确认：

- [ ] **入场**：触发后键盘冒头前（或内容未显形前），屏幕上**不出现**孤立的毛玻璃矩形块或灰色阴影。
- [ ] **跟手**（带输入框底栏）：键盘升起过程中面板单调平滑上升，无悬空、无下坠、无到位回弹。
- [ ] **收键盘**：面板已打开时手动按返回键或滑动列表收起键盘，面板保持完全不透明并平滑落回底部。
- [ ] **退场**：点击空白处或按返回键关闭，内容与底色同步淡出，**不残留**孤立的模糊块最后突兀消失。
- [ ] **连续复用**：连续开关 3 次以上，热呼出无明显卡顿，且上次打开的临时菜单/展开态/模式不残留。

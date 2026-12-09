# 悬浮窗模糊：可选方案与取舍

> 起因：通知聚合浮窗要还原参考应用「一墨」的**分体式玻璃**（两张卡各自毛玻璃、中间缝隙清晰）。
> 结论：Android 上能拿到的模糊能力不止一种，作用域与兼容性差别很大，别默认只用一种。

## 1. 窗口级模糊（公开 API，当前默认）

- API：`WindowManager.LayoutParams.setBlurBehindRadius(int)`、`Window.setBackgroundBlurRadius(int)`、`FLAG_BLUR_BEHIND`（均 Android 12+ 公开）。
- 作用域：**整个窗口矩形**。
- 特点：系统合成、实时、兼容性最好；**缝隙也会被糊**，做不出“卡片分开”的观感。
- 本仓库位置：
  - `core/overlay-host/.../LocalFrostedGlassBackdrop.kt:224` —— `setupBackgroundBlur(...)`；
  - `app/.../widget/component/ComponentFloatOverlayWindow.kt` —— `show(..., windowBlur = true)` 时给整窗挂模糊。

适用：单块卡片、弹窗、面板底板等“整块玻璃”的场景。

## 2. View 级模糊 Drawable（隐藏 API，一墨的做法）

- 调用链（反射，隐藏 API）：
  ```java
  Method m1 = View.class.getDeclaredMethod("getViewRootImpl");
  Object root = m1.invoke(view);
  Method m2 = root.getClass().getDeclaredMethod("createBackgroundBlurDrawable");
  Drawable blur = (Drawable) m2.invoke(root);   // 返回实时背景模糊 Drawable
  view.setBackground(blur);
  // 再反射：setBlurRadius(int) / setCornerRadius(float) / setColor(int) / setAlpha(int)
  ```
- 作用域：**该 View 的矩形**，按区域实时模糊。
- 特点：能做出“两张卡各自模糊、缝隙清晰”；依赖隐藏 API，可能被 hiddenapi 策略拦截，不同 ROM 表现不一。
- 本仓库位置：`app/.../widget/component/RegionBlurBackdrop.kt`（失败自动回退半透明填充）。
- 参考应用（一墨 2.0.10_7）实现要点：
  - `ui.components.GlassBlurHost` 提供 `AndroidView` 宿主 → `BlurHostHolder` → 自定义 Drawable；
  - 实际逻辑在 `defpackage.t13`：反射 `getViewRootImpl`、`createBackgroundBlurDrawable`，并缓存 6 个 `Method` 做半径/圆角/颜色/刷新；
  - 日志 tag `GlassRegionBlur`，Android 12 以下、软件渲染、宿主祖先处于软件层时直接放弃。

适用：需要“卡片各自玻璃、缝隙通透”的浮窗。前提是设备放行隐藏 API。

## 3. 自绘 / 截图模糊（未采用）

- 做法：`AccessibilityService.takeScreenshot` 或 MediaProjection 取一帧 → 模糊 → 按卡片形状裁剪绘制。
- 特点：全兼容、能任意形状；但**是静态快照**，背后画面变化不更新，首帧有延迟。
- 适用：不需要实时、且拿得到截图权限的场景。

## 4. 多窗口拼接（备选，最稳）

- 做法：每块卡各开一个 overlay window，各自 `windowBlur = true`；缝隙不属任何窗口 → 天然清晰。
- 特点：不依赖隐藏 API、跨设备可用；代价是位置/尺寸/拖动要联动，窗口数 +1，同步不好会有瞬移。
- 本仓库现状：未实现，`ComponentFloatOverlayWindow` 仍是单窗口。

适用：隐藏 API 不可用、又不能接受“整窗糊”的时候。

## 5. 决策表

| 需求 | 首选 |
|---|---|
| 就要一块玻璃，不拆 | 1（窗口级） |
| 卡片分体、缝隙清晰、设备放行隐藏 API | 2（View 级 Drawable） |
| 卡片分体但隐藏 API 不可用 | 4（多窗口） |
| 任意形状、可接受静态 | 3（自绘/截图） |

## 6. 当前落地

- 通知聚合浮窗：**方案 1（整窗模糊）**——`windowBlur = true` + `splitCards = false`；
  方案 2 的 `RegionBlurBackdrop` 实现已保留但**未启用**（需要“卡片分体、缝隙清晰”时可切回）。
- 热点资讯浮窗：同样是方案 1。

## 7. 注意事项

1. 隐藏 API 反射要做**进程级失败缓存**，不要在每帧重试；
2. `setAlpha` 在 AOSP 里控制的是模糊强度，tint 要用 `setColor`，且颜色自带 alpha；
3. 宿主 View 挂 `OnPreDrawListener` 同步区域与 alpha，否则拖动/缩放时会错位；
4. 祖先 View 若处于软件渲染层（`LAYER_TYPE_SOFTWARE`），区域模糊不生效，需要把模糊宿主移出该层。

# FV 长截图移植（`longshot/fv`）设计方案

> 分支：`feat/long-screenshot`（独立 worktree：`D:\AndroidDev\Projects\cebian-long-screenshot`）
> 规格来源：`D:\AndroidDev\Projects\cebian\.tmp\fv-re\docs\FV-长截图-逆向规格.md`（2114 行，FV 1.7.0 逆向）
> 目标：在**不破坏现有 `longshot/port`（Dachshund 移植）** 的前提下，按 FV 规格实现第二套长截图，
> 以独立手势动作（`LongScreenshotFv`）入口试跑，稳定后再决定是否替换旧实现。

## 1. 为什么另起一套，而不是改现有的

现有实现（`app/src/main/java/com/slideindex/app/longshot/port/*`）是 Dachshund 的移植：
全屏截图 → 抖动判定 → 逐页存 PNG → 拼接页 → 编辑页。它的能力边界：

| 能力 | 现有 Dachshund 版 | FV 规格 |
|---|---|---|
| 区域选择 | ✘（只按状态栏/导航栏 insets 裁） | ✔ 全屏框选 + 4 角/4 边/整体拖动、最小 25dp |
| 形状裁剪 | ✘ | ✔ 方/圆/三角/心/星 5 种，按 Path 裁 |
| 拼接方向 | ✘（仅纵向） | ✔ 竖拼/横拼（横拼禁用自动） |
| 节奏模式 | 半自动（工具条 Start + 手动翻页/暂停） | ✔ 手动 / 半自动 / 全自动（自动滚屏、点屏停止） |
| 拼接算法 | `Joiner`/`CutModel`（按行 sketch 求重叠） | `ImageStitcher`：行签名 + 头/尾/重叠 + 无障碍位移补偿 |
| 页数据 | 页文件列表 | 页高/页宽数组（`L/M`），用于结果页分页显示 |
| 结果页 | `EditActivity`（裁剪/拼接/保存） | 整图 + 分页网格（逐页裁剪/删除/重排/合成） |

两者算法与交互差异大，硬改旧实现会同时动 `CaptureSession`、`Joiner`、`EditActivity` 三个大件，
风险远高于新增一套。**结论：新增 `longshot/fv` 包，旧实现原样保留。**

## 2. 包结构与阶段性

```
app/src/main/java/com/slideindex/app/longshot/fv/
├── FvRegion.kt          # 区域几何：默认框、四角/四边/整体调整、最小 25dp、边界钳制   [Phase 0 ✅]
├── FvRowSignature.kt    # 行签名：x∈[min(150,w), w-w/4) 的 Σ(R+G+B)                [Phase 0 ✅]
├── FvImageStitcher.kt   # 拼接内核：头/尾/重叠检测、提交（严格照抄 f.java 常量）      [Phase 0 ✅]
├── FvLimits.kt          # 长度/页数上限：单页 720|1280，总长 30×，横竖/拼向分支      [Phase 0 ✅]
├── FvLongShotMode.kt    # 手动/半自动/全自动 + 偏好键 + 判定规则                     [Phase 0 ✅]
├── FvCapturePlanner.kt  # 采集节奏：下一步做截图/滚动/结束（不含 Android）           [Phase 1]
├── FvOverlayPanel.kt    # 悬浮层：框选 + 工具条（复用 OverlayComposeDialogHost）      [Phase 1]
├── FvCapture.kt         # 取帧：全屏截图 → 按区域裁剪；自动滚动经无障碍              [Phase 2]
└── FvResultPages.kt     # 结果页：分页网格 + 逐页裁剪/删除/重排 + 合成               [Phase 3]
```

- **Phase 0（本次）**：纯算法内核 + 单元测试，不接 Android UI/服务，不改任何现有文件。
- **Phase 1**：悬浮层 UI（框选/形状/拼向/模式对话框），可用调试入口打开；仍不采集。
- **Phase 2**：接 `SlideIndexAccessibilityService.captureDisplayBitmap` + `dispatchPointerDragNoFling`，
  打通"框选 → 开始 → 自动滚屏 → 拼接 → 预览"。
- **Phase 3**：分页结果页（`L/M` 数组驱动），逐页裁剪/删除/重排/合成。
- **Phase 4**：入口收敛（`GestureAction.LongScreenshotFv` + 动作目录/搜索/设置备份登记）、
  与旧实现二选一的开关。

## 3. 与现有基础设施的复用点

| 需求 | 复用 |
|---|---|
| 取帧 | `SlideIndexAccessibilityService.captureDisplayBitmap { outcome -> }`（已有节流/失败类型）|
| 滚动 | `SlideIndexAccessibilityService.dispatchPointerDragNoFling(...)`（已有，避让 fling）|
| 悬浮 UI 宿主 | `OverlayComposeDialogHost`（现有长截图/面板都用它，支持 `suspendFromWindow/restoreToWindow`）|
| 主题 | `OverlayAwareModuleTheme`（与现有浮层一致）|
| 保存/分享 | `ScreenshotStorage.saveToGallery/createShareUri/share` |
| 页文件 | 复用 `longshot/port/storage/CaptureFiles` + `port/image/PngWriter`（Phase 2 起）|
| 文案 | `app/src/main/res/values/strings.xml` 中已有一批 `long_screenshot_*`，按需新增 |

**不新增**：静态钩子（AGENTS.md §4.1）、独立存储（Phase 4 如需偏好项，按 §8 登记备份覆盖）。

## 4. FV 语义的移植口径（关键取舍）

1. **区域 `N` 用"整屏坐标"**（与 FV 一致），取帧后 `Bitmap.createBitmap(full, left, top, w, h)` 裁剪。
2. **行签名**严格照 FV：`left = w/4`、`startX = 150`（FV 的常量，不是 dp），`sig[y] = Σ_{x∈[150, w-left)}(R+G+B)`。
3. **`same()` 阈值 4000** 照抄（FV 用它容忍渐变/AntiAlias 造成的行差），不要改成小阈值，否则重叠检测会失效。
4. **头/尾/重叠检测常量**照抄：最小 15 行、`20dp` 保护、`0.03` 精修容差、`0.2` 行不匹配容忍、二次搜索偏移 50。
5. **自动位移补偿**（FV 用无障碍节点 top 差投票）：Phase 2 实现，取不到就退回纯图像重叠检测。
6. **上限**：单页最长边（竖屏竖拼 720 / 其余 1280，或屏宽/屏高），总长 = 基础长度 × 30。
7. **横拼禁用自动**：与 FV 一致，横拼时 `semiAuto/fullAuto` 强制 false。

## 5. 验证计划

- **Phase 0（本次）**：`FvImageStitcherTest` / `FvRegionTest` / `FvLimitsTest`（纯 JVM，无需 Robolectric）：
  - 滚动 300 行 → overlay 恰为 700；
  - 未滚动 → overlay == 页高（触发"同一张图"判定）；
  - 强制头部 200 行 → headerLen=200 且不误判；
  - 区域：默认框=去状态栏、四边调整最小 25dp、整体移动不越界；
  - 上限：1080×2400 竖屏 720P → 单页 720 / 总长 38400；横拼 → 720×30。
- **Phase 1/2**：调试入口手动跑「框选→开始→自动滚屏 5 页→预览」；对比旧实现同一页面的拼接结果。
- **编译**：`.\gradlew.bat :app:compileFullDebugKotlin --offline`（必须在没有其它会话构建时跑）。
- **单测**：`.\gradlew.bat :app:testFullDebugUnitTest --offline --tests "com.slideindex.app.longshot.fv.*"`。

## 6. 风险与规避

| 风险 | 规避 |
|---|---|
| 与其它会话的 Gradle/文件锁冲突 | 独立 worktree；构建前检查 `java.exe` 是否有 `:app:` 任务在跑；不与其他会话并发构建 |
| 与现有长截图行为混淆 | 独立包 + 独立动作；`longshot/port` 一行不改 |
| FV 常量在 dt 屏上"过拟合" | 全部常量集中在 `FvImageStitcher` 顶部，附来源注释与可调参数 |
| 全屏截图含浮层 | 复用现有 `suppressForScreenshotCapture/restoreAfterScreenshotCapture` 与 `suspendFromWindow` |
| 大图 OOM | 与 FV 一致：超长边等比缩放 + 每页处理后 `System.gc()` 式节流（Kotlin 侧改为及时 recycle） |

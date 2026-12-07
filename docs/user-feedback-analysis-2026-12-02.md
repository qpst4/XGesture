# 用户反馈分析（2026-12-02）

> 面向版本：1.86.0（versionCode 92，`app/build.gradle.kts:42-43`）。
> 本轮只有 1 条反馈。**本文只做分析：不动代码、不提交。**
> 反馈原文：「群主您好。在这状态下，能否增加另一手点击屏幕，实现"提取文字"与"转图片"的切换。」
> 反馈没有附图，也没说明具体机型/入口；下面按引用里的两个**原文按钮名**定位到唯一功能。

---

## 0. 一句话结论

**技术上能做，但只在全局长按强行拖放（Shizuku）这条链路里成立**：那里本来就有一层全屏可触摸的挡层
（`BackgroundTouchBlocker`），第二根手指的按下事件现成可拿。

但在写代码之前，有三个问题比"怎么做"更要紧：

1. **用户要的"切换"是哪一种**——就地反向转换一次，还是仅切换高亮、松手才执行？
2. **来回切是否允许有损**——图片→文字→图片，现在的第二条是"用 OCR 结果重新渲染长图"，不是原图。
3. **这个诉求更像"不可发现"，不是"没有能力"**：手指停住其实能切回，但必须先移开再移回
   （`conversionLockedUntilExit`），用户大概率没发现这条隐藏路径。

体量：**S~M**（不加设置开关约 0.5~1 天，加开关 1~2 天）。优先级 **P2**（可用性增强，受众=开了 Shizuku 强行拖放的子集）。

---

## 1. 先定位「这状态」是哪一态

引用里的「提取文字 / 转图片」是全仓库唯一的两个按钮名
（`app/src/main/res/values-zh/strings_drag_drop_flow.xml:65-66`），只出现在**全局拖拽流转**里。
而这两项是否出现，由起拖通道决定：

| 起拖通道 | 谁在拖 | 转换项 | 证据 |
|---|---|---|---|
| 系统原生 Drag & Drop | 其它 App / 本应用面板长按拖起 | **不出现** | `DragDropFlowOverlay.kt:504-515`（`allowConvert = false`），注释在 `:481-482` |
| 全局长按强行拖放（Shizuku） | `GlobalPressDragSource` 掐断源应用后自建拖拽 | **出现，且在收起态第一位** | `DragDropFlowOverlay.kt:214-225`（`allowConvert = true`）、`:931-950` |
| 转换完成后的同一次拖拽 | 同上 | 出现，但图标/文案已反向 | `:868-871`、`:890-893` |

所以「这状态」= **长按强行拖起后、手指还按着、流转栏已滑出的那一态**。
原生拖拽链路里连转换按钮都没有，讨论"切换"没有意义。

**补充**：转换项在收起态里排第一位，`dragDropFlowActionsInline` 打开时也排第一（`:939-950`、`:959-979`），
用户不需要展开「操作」枢纽才能看到它——这一点排除了"找不到按钮"的解释。

---

## 2. 现状：图文互转到底怎么用，卡在哪

### 2.1 只有一个触发方式：把拖拽手指停上去 500ms

`handleConversionHover`（`DragDropFlowOverlay.kt:827-849`）在 `onHoverChanged` 命中
`convert_to_image` / `convert_to_text` 后起一个 500ms 的定时器，到点才调
`performContentConversion`（`:851-903`）。这是**悬停**，不是点击：

- 整个 `dragdrop` 包里没有任何 `Modifier.clickable` / `onClick`；
- `onSelectTarget` 被显式写成空实现（`DragDropFlowOverlay.kt:348`），因为松手由 `ACTION_DROP` 处理；
- 拖拽期间主指的事件来自 Shizuku 的 evdev 流（`GlobalPressDragSource.kt:136-177`），
  系统不会把它作为普通 touch 派发给浮层，所以主指**点不了**自己浮层上的按钮。

### 2.2 切回去要多一步「移出再移入」

转换成功后会置 `conversionLockedUntilExit = true`（`:842`），只有手指移到**非转换项**上才会解锁
（`:827-835`）。所以"原地再等等"是没有反应的。

用户看到的现象因此是：**图标是双向箭头（`ic_text_image_convert_24.xml` 本身就是 T↔图 的双向箭头），
文案在转换后也确实变反了，但手指停在原地怎么等都不切回去。** 这和反馈里"想拿另一只手点一下来切换"
的动机高度吻合——他未必知道要先把手指挪开。

### 2.3 转换过程没有任何可见反馈

- 转换是静默的：`performContentConversion` 全程只有完成后的 toast + 一次 50ms 震动（`:851-914`）；
- 两条"正在识别/正在转换"的字符串**从未被引用**
  （`strings_drag_drop_flow.xml:67-68`，全仓库 `.kt` 里 0 命中）；
- `conversionCooldownUntil` 只被赋值和清零，**没有任何读取点**（`:156`、`:867`、`:889`），
  等于防抖只有 `isConverting` 一层。

用户点下去之后如果 OCR 慢，屏幕上什么都不会变，很容易以为是"没点到"而反复操作。

### 2.4 松手在转换项上是另一套行为

`ACTION_DROP` 命中 `convert_to_text` / `convert_to_image` 时走 `processDrop` 的独立分支
（`:1245-1276`）：转文字会真的写剪贴板，转图片会直接拉分享面板。
这和"悬停就地转换、继续拖着"不是同一件事，但 UI 上是同一个格子——这本身就是一个容易误解的点。

### 2.5 顺带发现：转文字的 toast 文案与行为不一致

悬停转换的 `convert_to_text` 分支最后 toast 的是 `drag_drop_flow_toast_text_copied`
（"已复制文字到剪贴板"，`:895`），但这条分支**没有**调用 `copyText`
（全包只有 `:1182`、`:1268` 两处真的复制）。实际只是把拖拽内容换成了文字。
如果用户按提示去粘贴，会扑空——这条和本次反馈无直接关系，但属于同一块体验的硬伤，建议一并修。

### 2.6 边界：转换失败是静默的

- 文字为空 → `return`（`:862`）；
- 图片没有 `uri`（部分 App 用纯文本描述图片）→ `return`（`:878`）；
- 解码失败 / OCR 失败 → `return`，不会走 `handleImageDecodeFailure` 的权限重试
  （`DragDropFlowOverlay.kt:1492-1497` 那条只挂在松手路径上，悬停路径没接）。

第二指点击能把触发频率放大，这些静默返回就会从"偶发"变成"点了没反应"，必须一起处理。

---

## 3. 用户为什么会提这个

按可能性排序：

1. **大屏单手够不到**：流转栏贴在底边/侧边，转换项在第一格；拇指拖着内容时还要精确停在格子上 0.5 秒，
   姿势很别扭。另一只手本来就空着，点一下屏幕是更自然的动作。
2. **原地切不回去**（§2.2）：这是最可能直接触发反馈的一条。
3. **图标暗示可以来回切**，文案也确实反向，但实际要"移出再移入"。
4. **转换没有进度**（§2.3），用户不确定"停够没有"，于是希望改成"点一下 = 立即执行"这种确定性操作。

> 说明：以上是从代码行为反推的用户路径，反馈本身没有描述操作步骤，属于推断而非结论。

---

## 4. 技术可行性：第二根手指的点击事件在哪

拖拽期间会同时存在这些窗口/通道：

| 通道 | 覆盖范围 | 触摸行为 | 第二根手指能不能拿到 |
|---|---|---|---|
| 流转栏窗口 | 底边 175dp / 侧边 120dp / 环形全屏 | `FLAG_NOT_FOCUSABLE`，可触摸 | 点在栏内可以；点屏幕中间不行（`:399-456`） |
| 拖拽预览气泡 | 跟随手指的小卡片 | `FLAG_NOT_TOUCHABLE`（`DragContentPreview.kt:105-117`） | 不行 |
| **BackgroundTouchBlocker** | **全屏** | 全屏可触摸，`setOnTouchListener { _, _ -> true }` 全部吞掉（`BackgroundTouchBlocker.kt:27-54`） | **能，且点哪里都能** |
| evdev 特权触摸流 | 全局 | 自建解析器，只跟主指 | 事件能收到，但当前被**静默丢弃** |

关键细节：

- 挡层是在 `beginPanel` 起拖之后才 `addView` 的（`GlobalPressDragSource.kt:354`），
  主指从未进入这个窗口；所以第二指按下时，挡层大概率拿到的是 **`ACTION_DOWN` + `pointerCount=1`**。
  这和取词那边 `PickTouchGuard` 的做法是同一套机制——它的注释就是"收到 `ACTION_DOWN` 即回调一次：
  这一下不可能是主指"（`PickTouchGuard.kt:13-36`、`:134-145`）。
  属于**有直接先例的推断，不是已验证结论**：动手前建议先用一行日志把
  `actionMasked` / `pointerCount` 打出来在目标机型上确认一次（OEM 的 InputDispatcher 行为可能有差异）。
- evdev 解析器是**单指设计**：`emitFrame` 里手势进行中只上报 `primarySlot` 的 MOVE，
  第二指加入时只更新 slot，不产生任何事件（`EvdevTouchParser.java:189-255`）；
  非手势状态下 `activeCount > 1` 直接 `ignoreUntilAllPointersUp`（`:252-254`）。
  想从这里拿第二指，要改解析器。

### 4.1 三个候选方案

| 方案 | 做法 | 改动量 | 可靠性 | 失效模式 |
|---|---|---|---|---|
| **A. 挡层接 tap**（推荐） | `BackgroundTouchBlocker` 的 listener 加 `GestureDetector`/手写 tap 判定，回调给 `GlobalPressDragSource` → `ContentDragTarget` 新方法 → controller 反向转换 | S | 高 | OEM 拒绝挡层时一起失效（已有日志 `Shield attach rejected`） |
| B. evdev 第二指 | 解析器增加第二 slot 的 down/up 回调 | M | 高（和强行拖放同源） | 解析器是移植代码，改动面更大，需防误判主指 |
| C. 点按钮命中测试 | 挡层把 tap 坐标映射到浮层的转换项矩形，命中才转 | M | 中 | 需要把 Compose 的 `itemBounds` 回传给 controller；挡层之下浮层收不到触摸，必须靠转发 |

A 和 B 可以叠加：A 失效时用 B 兜底；但首版建议只做 A，少一个变量。

### 4.2 原生拖拽链路不支持，也不建议支持

- 那条链路里**没有**转换按钮（`allowConvert = false`），没有挡层，也拿不到全局触摸；
- 要支持就得再挂一层全屏可触摸窗去吞下层应用的触摸——为一个不存在的按钮付这个代价，不值得。

### 4.3 必须先处理的并发与语义问题

1. **点击路径与悬停路径共用状态**：`performContentConversion` 内部只有 `isConverting` 兜底，
   必须在点击入口再判一次，并且转换后同样置 `conversionLockedUntilExit`，
   否则主指恰好停在转换项上时，点击转换完 500ms 会被悬停逻辑立刻转回去。
2. **连点**：把现在这份死变量 `conversionCooldownUntil` 真正用起来（建议 400~650ms），
   或者显式加一个"转换中忽略"的闸门。
3. **误触**：第二指可能是扶着手机时碰到的。建议 tap 判定收紧（时长 <250~300ms、位移 <8~16dp），
   并给震动 + toast 反馈；是否加开关见 §5。
4. **有损**：见 §5 的问题 3。

---

## 5. 拍板问题（建议先回答这 5 个再动手）

| # | 问题 | 选项 | 影响 |
|---|---|---|---|
| 1 | "另一手点击屏幕"点哪里？ | ① 任意位置；② 只有点中转换项才生效；③ 只有点流转栏空白才生效 | 决定要不要做坐标命中（方案 A vs C） |
| 2 | "切换"是什么语义？ | ① 立即反向转换一次（继续拖着）；② 仅切换选中/高亮，松手才执行 | ②与现有"松手即执行"重叠，收益不大 |
| 3 | 来回切允许有损吗？ | ① 每次重新转换（现状语义，图片→文字→图片是 OCR 后再渲染，越转越差）；② 缓存原始内容，切回原类型时恢复原图/原文 | ②更符合"切换"直觉，但要新增"原内容"会话缓存 |
| 4 | 要不要设置开关？ | ① 不做开关，固定行为；② 加开关（照 `drag_drop_flow_*` 现有偏好项的链路补齐：`AppSettingsSlices` / 键 / 快照 / 桥接 / Mutator / Repository / 设置页 / 多语言字符串，10+ 文件） | 影响体量（S → M~L）与误触投诉的处理方式 |
| 5 | 原生拖拽要不要一起支持？ | ① 不支持（推荐）；② 支持 | ②要额外全屏吞触摸层，风险高 |

---

## 6. 如果要做：建议的最小形态

**交互定义（按推荐选项）**：拖拽中，第二根手指轻点屏幕任意位置 → 对当前内容执行一次反向转换；
转换中忽略；完成后 500ms 内忽略；每次触发一次 40~50ms 震动；完成 toast 说明"已转为文字/图片"。

**改动清单**（不含设置开关）：

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/slideindex/app/dragpress/BackgroundTouchBlocker.kt` | `start(stillCurrent, onExtraTap)`；listener 内做 tap 判定（`GestureDetector` 或手写 DOWN/UP 时长+位移），命中回调一次，其余仍然吞掉 |
| `app/src/main/java/com/slideindex/app/dragpress/GlobalPressDragSource.kt:354` | 传入回调，转发给 `panel()?.toggleContentConversion()` |
| `app/src/main/java/com/slideindex/app/dragpress/ContentDragTarget.kt` | 新增 `fun toggleContentConversion(): Boolean = false`（默认实现，避免破坏唯一实现类之外的调用） |
| `app/src/main/java/com/slideindex/app/overlay/EdgeOverlayHost.kt:175-196` | 适配器把新方法转给 controller |
| `feature/overlay-panels/.../DragDropFlowOverlay.kt` | 新增 `toggleContentConversion()`：按 `internalDragClip` 的 mime 选方向 → 判 `visibleState`/`isConverting`/冷却 → `conversionLockedUntilExit = true` → `performContentConversion(target)`；补齐 §2.6 的静默失败提示 |

**单测**：tap 判定建议抽成纯函数（时长/位移/是否在转换中/方向是否可判定），
比 `DragDropFlowLayoutPolicy` 那种纯策略更容易守；`DragDropFlowLayoutPolicyTest` 已有先例。

**真机验收**（都是必须项，不能只看编译）：

- 拖动图片 → 另一手轻点 → 变文字；再轻点 → 变回图片（确认是原图还是重新渲染，取决于问题 3）
- 拖动文字 → 轻点 → 长图；再轻点 → 文字
- 第二指长按 / 滑动 / 转换中连点 → 不触发
- 第二指点击不会漏到下层应用（挡层仍然吞触摸）
- 挡住转换项的悬停路径仍然可用（不能把老路径改坏）
- 挡层被 OEM 拒绝时（看 `Shield attach rejected` 日志）功能应当不崩、不误吞

---

## 7. 更便宜的三条替代（建议至少先做 1+2）

在加手势之前，这三条能解决相当一部分"切不回去"的抱怨：

1. **把隐藏路径显性化**：转换完成后在转换项上给一个"再停一下可切回"的提示/动画；
   或者干脆允许原地再悬停（去掉"必须移出"的限制，改为 1.2s 冷却防无限来回）。**S**
2. **缩短悬停时间**：500ms → 350ms，并给悬停进度反馈（现在 `FlowItemCard` 的 hover 只有缩放+高亮，
   见 `DragDropFlowBarCompose.kt:1023-1128`）。**S**
3. **补上转换中的加载态**：把已经存在但没人用的
   `drag_drop_flow_converting_to_text` / `drag_drop_flow_converting_to_image`
   （`strings_drag_drop_flow.xml:67-68`）接到 UI 上，避免 OCR 期间"看起来没反应"。**S**

---

## 8. 不建议的做法

- **把转换项改成 `Modifier.clickable`**：拖拽期间主指的事件不在浮层窗口里，
  且强行拖放时浮层被挡层整个盖住，加了也点不到——会得到一个"代码看起来改了、真机没变化"的假修复。
- **去掉 `conversionLockedUntilExit` 让原地自动转换**：按钮会随转换反向，等于每 500ms 自动来回转，
  有损转换会被无限放大，还会一直 toast/震动。
- **用双指下滑/捏合等复杂手势**：与环形的角度命中、主指的 hover 判定都会打架，收益也不比轻点大。

---

## 9. 判定与建议

| 项 | 判定 |
|---|---|
| 反馈性质 | 交互增强诉求，**不是缺陷/崩溃**；当前能力存在但不可发现 |
| 技术可行性 | 可行，且**仅在 Shizuku 强行拖放链路**；现成入口是 `BackgroundTouchBlocker` |
| 体量 | S~M（不含设置开关） |
| 建议 | 先做 §7 的 1+2（S，解决"切不回去"的根因），再按 §5 拍板结果决定是否加"第二指轻点"手势；若加，采用方案 A + 严格 tap 判定 + 冷却 + 震动反馈 |
| 风险 | 误触、OEM 拦挡层、转换耗时/有损、与悬停路径并发 |

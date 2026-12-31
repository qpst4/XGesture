# AGENTS.md — 本仓库协作红线（每次开工先读）

> 这份文件是给所有 AI 工具 / 协作者看的**硬规则**，不是建议。
> 起因：曾发生过"一次推送把计划外的提交一并发布"的情况，因此把提交范围与推送授权写成硬约束。

## 一、Git 红线（最重要）

1. **提交范围只许是用户点名的那几个文件。**
   - `git add` 必须逐个写出路径；**禁止** `git add -A`、`git add .`、`git commit -a`。
2. **禁止自行 push。**
   - 默认只 `commit`，不 `push`。push 必须由用户**当次明确**要求推送（说"推"、"push"，或"commit&push"这类组合指令都算）。
   - 仓库装了 pre-push 门锁（`scripts/git-hooks/pre-push`）：它**只拦 AI 进程**（靠 `DSH_SHELL` / `DSH_SESSION_ID` 判定）——
     AI 发起的推送必须带 `XG_ALLOW_PUSH=1`，否则一律拒绝；**用户自己在终端 / IDE 里推送不受影响**（只打印一份待推清单）。
   - 新克隆 / 换机器后执行一次：`git config core.hooksPath scripts/git-hooks`（这是本地 `.git/config` 配置，不进版本库）。
   - **AI 不得自行设置 `XG_ALLOW_PUSH=1`**，除非用户在当次对话里明确授权推送。
3. **动手前先看范围，越界就停下报告。**
   - 工作区里经常有用户自己的未提交改动（`git status` 里非本次任务的文件一律不动）。
   - 若本地领先 `origin/main`（含用户自己的提交），**先把"将要推上去的清单"报给用户**，由用户决定推什么；不要替用户判断"反正迟早要推"。
4. **禁止整文件还原。**
   - 用户常在同一个文件里有未提交改动，`git checkout -- <file>` / `git restore <file>` 会把他的活儿一起清掉。撤销只能撤销自己改的那几行。
5. **行尾保持 LF，并当场自检（AI 工具尤其容易踩）。**
   - 本仓库存在"HEAD 存 LF、工作区是 CRLF"的文件（`core.autocrlf=false`）；Windows 上部分 AI 编辑工具还会把**整个文件**重写成 CRLF，"只改了几行"也会产出整文件假 diff。
   - 工具：改完立即跑 `python scripts/normalize-eol.py --check <改过的文件>`，报"需要规范化"就用 `--write` 修回来（只删多余 CR，不动编码 / BOM / 逻辑）。
   - 判据：再跑 `git diff --numstat -- <文件>`，**删除行数必须等于实际改动行数**；出现"整文件行数"即说明被翻了行尾。
   - 还原行尾只能删 CR：**禁止** `git checkout -- <file>` / `git restore <file>` 从 HEAD 恢复（会丢掉用户改动）。
   - 汇报时附上该文件的行尾自检结果（改动行数 vs `git diff` 行数）。

## 二、构建与验证

- 用 `.\gradlew.bat`（Wrapper）；**禁止**直接调用系统 `gradle`。
- 轻量编译检查：`.\gradlew.bat :app:compileFullDebugKotlin --offline`。
- **先确认没有别人的 Gradle 构建在跑**（用户常在 IDE 里构建）。并发构建会让 KSP 互相踩生成目录，报
  `NoSuchFileException: app\build\generated\ksp\...` —— 那不是代码错误，别乱改代码。
- 只改一两个文件时，可绕开 Gradle：用 Kotlin 编译器 + SDK 的 `android.jar` 单独编译该文件（`.tmp/volcheck/` 里有现成做法与桩；该目录未入库，只在本机有效，换机器需自备）。

## 三、沟通

- 强制中文。
- 用户标注"**仅问答**"时，只回答，不要顺手动代码。
- 不确定就停下来问，**不要替用户决定范围**。

## 四、架构红线（2026-11-09 起冻结）

overlay 迁移已完成到"可维护"的程度，**不再启动项目级重构**。此后只做增量。
（曾列过的阶段 C 收根目录、`:app` 压到 20 万行等指标，经实测已判定不值得继续，不要把它们当待办。）

冻结不等于不改代码：bug 修复、功能开发、单测补充照常；只是不再有"第 N 阶段迁移"这种工程。
理由与证据见 `docs/overlay-migration-final-status.md`。

### 4.1 新代码禁止新增静态钩子

`PanelRuntimeHooks` / `*Hooks` / `*Access` 这类 `@Volatile var` 槽位的问题是**隐藏依赖 + 生命周期靠人脑 + 测试无法替换**。
需要跨模块能力时走构造注入或 Hilt。

**唯一例外**：跨进程 / 跨服务边界（无障碍服务 ↔ 浮层 ↔ 独立进程）Hilt 图走不过去时，允许静态入口，
但必须是**不可变接口引用 + 显式 attach/detach 生命周期**，不能是可随意覆盖的 `@Volatile var`。

临时过渡必须在注释里写明"迁移到哪个接口、何时删"。

### 4.2 新增模块默认落 `:core:*` / `:feature:*`

`:app` 只放宿主、装配与 manifest 组件。

但模块化有成本（每模块一份 build 脚本、一套 KSP、一层边界摩擦），**新模块必须能说清三件事**：

1. 谁会复用它；
2. 它是否需要独立编译；
3. 它要禁止依赖谁。

说不清就放 `:app` 的独立包，不要为"看起来分层"建模块。

### 4.3 顺手改小，但必须独立提交

碰到 3k 行级文件里的函数需要改动时，优先搬到已拆出的职责类，而不是继续往主文件里加。

**前提**：该重构提交**不改行为**（编译通过、测试结果不变），且与 bug 修复 / 功能改动**分开提交**。
混在一起的后果：review 看不出行为变化、`revert` 会把修复一起退掉、`git bisect` 失效。

### 4.4 端口退役必须有机制

原则：**随改动进行，禁止集中清理**（集中改上百个调用点必炸）。
但"随改动"没有度量就等于"永远不动"，因此加两条硬约束：

1. **数量只许减不许增**：`PanelRuntimeHooks` 的 `@Volatile` 槽位数不得增加；新增即违规。
   零引用的槽位发现即删（例：2026-11-09 删掉 `showPickResultPanel`）。
2. **季度盘点**：每季度扫一次"零引用钩子"并删除。

---

## 五、UI 卡片体系与边距对齐（硬规则）

> 起因：
> 1. 2026-11-15 在"点击与长按"卡片里加长按滑条，复用了 `MiuixInsetCardComponentMargin`（横向 0），文字贴边。
> 2. 2026-11-20 全工程卡片重构发现大量老旧手拼 `Card { ... }` 破坏 Lazy 虚拟化；且存在 BottomSheet 内部双重缩进、页面表单 Column 写死 16dp 导致与 12dp 卡片边缘上下错位。

### 5.1 卡片容器选型（严禁业务层直接调用 `Card(`）
1. **常规设置列表项**：必须使用 `groupedCardItems` / `MiuixListSettingsCard`。自动按索引将每一行拆分成独立虚拟化 item，首段自动切顶圆角，尾段切底圆角。
2. **带 Tab 切换的分组卡片**：必须使用 `MiuixGroupedTabSettingsCard`。TabRow 自动作为首段大圆角，各子项挂为后续 CardSegment，严禁把几十个槽位硬塞在单一 `item { Card }` 里。
3. **弹窗选项与特殊独立表单**：使用 `CardSegment`（`isFirst = true, isLast = true`）。
4. **禁止**在 `:app` / `:feature` 业务界面直接 `import top.yukonga.miuix.kmp.basic.Card` 或手写 `Card(...)` 构造。

### 5.2 垂直基准线与边距对齐（全页统一 12dp 基线）
1. **页面级统一外边距**：设置页所有卡片以及外部表单 Column 的左右外边距基线必须统一为 **12dp**（`padding(horizontal = 12.dp)`）。**严禁**在外层手写 16dp 导致上下卡片呈现阶梯状错位。
2. **弹窗脱外边距**：在 `MiuixBottomSheet` / 底部弹窗内使用 `CardSegment` 时，由于 Sheet 自身已内置 `insideMargin`，必须显式指定 `outerHorizontalPadding = 0.dp`，**严禁双重缩进**。
3. **卡片行内部边距**：卡片行自身的 `insideMargin` 必须用 `BasicComponentDefaults.InsideMargin`（左右 16dp，水波纹撑满切角），**严禁**使用横向为 0 的 `MiuixInsetCardComponentMargin`（父容器已提供横向内边距的除外，如弹窗、浮层面板内部；此时必须确认不会出现双重缩进）。

### 5.3 页面结构先映射，再写代码

新增/重做页面前，先在实现说明里列出：

```text
页面区域 → 组件 → 理由
```

映射必须满足：

1. **跳转型行**必须用 `SettingNavigationRow`：必须有 title、subtitle 和标准 Miuix 箭头。
2. **行内控制型行**才用 `BasicComponent + miuixGroupedCardItem`；必须提供有意义的 summary，不能写空字符串。
3. **空状态**必须放进 `groupedCardItems` 或完整宽度卡片，不能裸 `Card + Text` 贴边。
4. **保存/主操作**必须用标准 Miuix 行或按钮，不能拿普通 `BasicComponent` 冒充。
5. 映射里出现裸 `Card(`、空 summary 的导航行、手写 `Row + Text`，直接驳回。

### 5.4 页面导航硬约束

1. 页面跳转必须走 `AppNavKey` + 现有 Miuix NavHost。
2. **禁止**用 `AnimatedContent`、`Dialog`、全屏 `Surface` 冒充页面导航。仅用于页内局部内容切换、不改变页面路由的 `AnimatedContent` 可以保留，但必须在调用处用 `// ui-patterns-ignore: local-transition` 标注并在同一行或上一行说明用途；该标记只豁免本处调用。
3. 进入、返回必须使用 Miuix 页面转场和真实返回栈。
4. 选择器类页面（选择操作类型、选择应用、选择快捷方式）必须复用现有页面，不能自建精简列表。

### 5.5 保存/列表刷新硬约束

1. 保存页禁止只依赖局部 `remember(revision)` 刷新列表。
2. 列表必须订阅 Store/Repository 的可观察数据，或在 `ON_RESUME` / `LifecycleResumeEffect` 重新加载。
3. 保存成功必须有明确结果：列表出现新项、toast 或返回后刷新；没有结果不许说“已保存”。

### 5.6 UI 提交前验收

每次 UI 改动必须完成：

1. `.\gradlew.bat :app:compileFullDebugKotlin --offline`
2. 搜索并确认没有新增：
   - `summary = ""` 的导航行
   - 业务页面里用于页面导航的 `AnimatedContent`（局部内容切换须就地标注 `// ui-patterns-ignore: local-transition`）
   - 用 `Dialog` 当页面
   - 裸 `Card(`
   - 只靠 `remember(revision)` 刷新列表
3. 真机截图/操作验证：
   - 进入页面
   - 返回页面
   - 添加项
   - 保存后列表刷新
4. 对照 `docs/ui-page-review-checklist.md` 逐项打勾；没有验证截图不许声称完成。

### 5.7 边距唯一负责人

页面、卡片组、卡片行、弹窗、BottomSheet、Preference 组件只能有一层负责边距。

1. 自带 `insideMargin` 的组件（`MiuixSliderRow`、`SliderPreference`、`ArrowPreference` 等）禁止再外包带横向边距的 `Card` / `GlassCard` / `Column`。
2. 弹窗/BottomSheet 内容区已经负责边距时，内部禁止再手写 `padding(horizontal = 12.dp)`；卡片必须铺满内容区。
3. 页面级 12dp 只能由页面容器提供；卡片组、卡片行不得重复加 12dp。
4. 需要 glass 分组时用 `GlassCard`，不要用普通 `Card` 盖住玻璃；`GlassCard` 与内部 Preference 只能有一层 `insideMargin`。
5. 卡片边距验收必须用 `uiautomator` bounds 核对左右边界，不能只看截图。

### 5.8 对话框选型与按钮材质（硬规则）

> 起因：2026-12-14 圆环「选择同步方式」把两个**动作**改成了 Picker 选项行，
> 结果在玻璃对话框里塞进实心卡片、说明文字与选项行三级缩进、按钮也不是玻璃件。

1. **壳**：弹窗一律从 `MiuixAdaptiveDialog`（或基于它的 `MiuixConfirmDialog` / `MiuixFormDialog`）出发；
   禁止裸 `WindowDialog` / 裸 `GlassDialog`。玻璃与否由 `LocalMiuixPageBackdrop` 决定，调用方不判断。
2. **动作按钮**：统一走 `MiuixDialogActionsRow` / `MiuixDialogActionButton`（玻璃面自动换 `GlassDialogButton`），
   禁止裸 `TextButton` / 裸 `GlassDialogButton`。需要多行就**多次调用** `MiuixDialogActionsRow`
   ——每颗 `weight(1f)`，单颗即整宽横跨；中文标签长的动作不要在同一行并排（`maxLines = 1` 会截断）。
3. **动作 ≠ 选项**：`MiuixPickerDialog` / `Md3PickerListRow` 只用于"从一列值里选一个"；
   **Picker 行禁止放进 `GlassDialog`**（实心 `surfaceContainer` 与玻璃材质冲突）。
   判断标准：会"立刻做一件事"的是动作，会"改变某个字段的值"的才是选项。
4. **说明文字**：用对话框自己的 `summary` 参数，不要在 content 里手写说明 `Text` 再加横向 padding。
5. **危险操作**：用 `MiuixDialogAction(destructive = true)`（玻璃面 `Destructive` 角色、非玻璃面 error 文字），
   不要自己拼红字按钮；该角色缺失就补设计系统，不要在业务层绕。
6. 验收：真机截图 + `uiautomator` 核对标题与按钮左边界一致（与 5.7 同一标准）。

## 六、多入口功能排查（硬规则）

> 起因：修小组件面板图标时，只凭 grep 命中的 `launchCreateShortcut` 就当成入口改了两轮，实际执行的是页面内 `createLauncher`，改动一次都没跑过。

1. **入口先枚举，再动手**：同一功能在多个入口表现不一致时，先把所有入口列成清单（每个调用点、触发条件、哪条实际会执行），写不出清单不许改代码。**禁止**把 grep 命中的某个调用点直接当成入口。改完按清单逐项确认：入口要么共用了被改代码，要么单独修复并验证；共用组件的改动要列出受益入口，不能默认“应该都好了”。
2. **先证明“别的入口为什么能行”，再谈系统限制**：判断某能力“系统不允许 / 无解”之前，必须先解释其它入口是怎么做到的；如果别的入口正常，那就是本入口没接上，不是限制。
3. **新增可配置动作必须接全入口**：新增需要二次配置弹窗的动作（打开链接、运行宏、组合动作、Shell 命令等）时，必须接全所有“可添加动作”的入口。**入口以 `grep -rl 'GestureActionPickerScreen\|GestureActionPickerLazyItems'` 的实际结果为准**——不要依赖一份写死的名单（名单一定会过期，照它接必漏）；凡复用共享选择器的入口自动受益，独立实现的入口逐个接并验证。优先放共享组件。

4. **「入口在哪」的结论只认三种证据**，缺一不许下结论：
   - 导航表：`app/src/main/java/com/slideindex/app/ui/search/SettingsSearchIndex.kt` 里的
     `page(R.string.标题, MainBottomNavDestination.X, AppNavKey.Y, parent = Z)`；
   - 写入点：`python scripts/ui-entry-check.py <Name> --state <state>` 能找到 `state = true`
     的写入处（只有 `false` / dismiss = 不可达）；
   - 真机：实际点进去一次，并把路径写出来。
   **禁止**从摘要/描述文案（如「…· 提取 ·…」）、函数是否存在、注释是否提到，推断某入口可达。
5. **动 UI 之前先判死活**：`python scripts/ui-entry-check.py <Name>`；无调用点、或无
   `= true` 写入点的代码就是死代码，只能登记后删除，**禁止顺手迁移或美化**。
   （2026-12 曾把废弃的 `LinkExtractsBottomSheet` + `ExtractPatternAccordionItem` 当活代码迁了一轮。）
6. **写 app 内路径必须给完整层级**：底部 Tab → 分区标题 → 页面标题 → 页内区块，每层附
   string 资源名；用 `python scripts/ui-path.py <string资源名>` 反查。只写到页面级视为未完成。


## 七、排序/拖拽列表（硬规则）

> 起因：边角轮盘二级菜单多次手写 `detectDragGesturesAfterLongPress + translationY`，出现拖一格就落盘、原位置空白、拖动卡片被遮挡、卡片背景丢失、与下方卡片贴死。项目已有完整 reorderable 实现，禁止再从零写半套。

1. **优先使用 `sh.calvin.reorderable`**
   - 依赖：`libs.reorderable`（2.5.1）
   - 参考：`QuickLauncherListScreen`、`QuickWheelListScreen`
   - 使用 `rememberReorderableLazyListState` + `ReorderableItem` + `longPressDraggableHandle`。
   - 禁止手写 `detectDragGesturesAfterLongPress` + `translationY` 的排序实现。

2. **卡片行必须保留分段信息**
   ```kotlin
   BasicComponent(
       modifier = dragModifier.miuixGroupedCardItem(segmentIndex, segmentCount),
       ...
   )
   ```
   禁止用 `SettingsCardScopeContent` / `SettingNavigationRow` 包一层后丢掉 `segmentIndex/segmentCount`，否则没有卡片背景和分段圆角。

3. **组间距必须是 12dp**
   - Miuix 的组与组之间是 12dp；`pickerListSegmentedGap()` 是列表内分段间距，不是组间距。
   - 排序列表与下一个 `groupedCardItems` 之间必须显式：
     `Spacer(Modifier.height(12.dp))`
     或给组尾 `outerBottomPadding = 12.dp`。
   - 禁止用 `pickerListSegmentedGap()` 代替组间距。

4. **拖动视觉必须完整**
   - 原 item 隐藏/浮层置顶由 reorderable 处理
   - 不允许只平移原卡片
   - 不允许拖动中提前落盘，松手再提交

5. **验收**
   - 原位置无空白
   - 拖动卡片始终在最上层
   - 其他项实时让位
   - 可连续拖多格
   - 松手才提交顺序
   - 组间距 12dp

6. **修改排序组件前先列入口**
   `grep -rl 'SettingsVerticalReorderList\|detectDragGesturesAfterLongPress\|rememberReorderableLazyListState'`
   共享组件改动要列出所有受益入口；独立实现逐个接。

7. **长按拖拽必须有触感反馈**
   - `longPressDraggableHandle` 的 `onDragStarted` 触发一次
     `HapticFeedbackType.LongPress` / `GestureThresholdActivate`
   - 拖过目标格可用 `SegmentTick`
   - 松手用 `GestureEnd`
   - 一次拖拽只触发一次阈值震动，不能每帧重复

## 八、备份登记（硬规则）

> 起因：2026-12 审计发现「移动屏幕 / 亮度调节面板 / 快捷轮盘上方提示」三个独立
> `SharedPreferences` 没进备份，恢复后设置直接丢；它们的 KDoc 还写着“不参与设置备份”、
> “和放大镜/页面滚动保持一致”——而后者早已在备份清单里。注释承担了它不该承担的职责。

1. **新增任何持久化存储必须同一提交登记**：
   - 可备份的 → `SettingsBackupExternalStore`（`id` / `module` / `storageName`），并在
     `SettingsBackupExternalStores` 接上 encode/apply；
   - 不备份的 → `SettingsStorageAudit`，写**可验证**理由（设备相关 / 可重建 / 运行态 /
     已由分区覆盖），禁止写“和 X 保持一致”；
   - `filesDir` 目录 → `SettingsBackupPaths` + `SettingsModuleRegistry.DIRECTORY_MODULES`。
2. **KDoc 不得断言备份范围**。备份与否是登记表的数据，不是注释；注释只解释“为什么用独立
   存储”这类技术取舍。
3. **守卫**：`python scripts/check-backup-coverage.py` 扫源码比对两张表，未登记即 CI 红；
   pre-commit 同样会跑。没有“临时例外名单”。
4. **季度动作**：扫一遍 `SettingsStorageAudit` 的 `NEVER` 名单，确认理由仍然成立；
   理由过期的要么转正进备份，要么改成新的可验证理由。

## 九、悬浮窗层级与生命周期（硬规则）

> 起因：2026-12 Dock 快捷开关行/媒体行在隐藏时 `removeViewImmediate`、显示时重新 `addView`，导致同为 `overlayWindowType` 的窗口每次重建都压在常驻任务切换器上方（详情见 `docs/overlay-window-zorder.md`）。

1. **禁止用拆窗/重建代替常规显隐**：同 `windowType` 悬浮窗的 Z-order 完全由 `addView` 先后决定；需位于内容面板下方的附属/常驻浮窗（如 Dock 主体、快捷开关行、媒体/控制小窗），常规隐藏一律切 `View.GONE` / `View.INVISIBLE` 并卸载内部 Compose 状态，**禁止**高频 `removeView` + `addView`。
2. **联动子窗预挂载**：与主浮窗同层且按交互展开的子小窗（如 `XGestureDock:ToolbarPopup`），应在主窗首次 `addView` 时一并预挂载（初始 `View.GONE`），仅在彻底关闭/销毁时调用 `removeViewImmediate`。
3. **显式置顶白名单**：只有明确需压在内容面板之上的交互层（如边缘触钮、悬浮球），才允许走 `chromeZOrderFront` 机制按需 `remove+add` 置顶。

## 十、悬浮窗模糊（硬规则）

> 起因：2026-12 剪贴板浮窗/屏幕翻译控制条关闭时软件 Canvas 绘制 `BackgroundBlurDrawable` 崩溃；快速启动器打开文件夹后外层面板失去模糊。完整规则、代码入口与回归清单见 `docs/overlay-blur-rules.md`。

1. **不得把裸 `BackgroundBlurDrawable` 设为 `view.background`**：统一走 `setupBackgroundBlur` / `RegionBlurBackdrop`（内部包装 `HardwareOnlyBackgroundBlurDrawable`，软件 Canvas 回退纯色）；类型判断一律用 `isBackgroundBlurDrawable()`，禁止再查类名字符串。
2. **一张 `LocalFrostedGlassDrawable` 一帧只能画一个矩形**：同一帧多块模糊必须每层各建一个实例，本帧不用的层必须 `clear()`。
3. **关闭带模糊的浮窗前先摘掉模糊背景并优先 `removeViewImmediate`**（`WindowAttachment.detach(immediate = true)`）；挂载时的 `isHardwareAccelerated` 检查不能代替绘制期兜底。
4. **模糊失败必须回落实色底**：`setupBackgroundBlur` 返回 false 时不得继续按有模糊铺半透明 tint；模糊判定统一走 `OverlayBlurGate`，并消费 `setupBackgroundBlur` 返回值。

### 十.补　Compose 面板的玻璃（与上面的原生 View 规则分开）

> 起因：2026-12-30 取词面板把玻璃从内容层挪到外层 `drawBehind`（位于缩放 / Offscreen 的 `graphicsLayer` 之外），
> 面板里多出独立的直角模糊矩形；同时模糊比面板先出现、后消失。

原生 View（微件悬浮窗等）走 `setupBackgroundBlur`；Compose 面板用下面的做法，不要硬凑成一套：

1. **玻璃必须放在内容层里**，作为铺满的子层（`Box(Modifier.matchParentSize().drawBehind { … })`）绘制；
   **禁止**画在会缩放 / `alpha` / `Offscreen` 的 `graphicsLayer` 外面的 `drawBehind`。
2. **透明度直接传面板自己的显隐进度**（如 `visibility`）：等待期为 0，入退场同步，最后一帧 `clear()`。
3. 一张 `LocalFrostedGlassDrawable` 一帧只画一个矩形（同第十条第 2 点）。
4. `draw` 返回 false 必须回落实色底并 `clear()`，不得留透明。

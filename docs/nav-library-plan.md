# 底栏改造：消息 tab → 库 tab，消息并入扩展

> 来源：2026-11-30 的一次设计讨论（用户主导方案，AI 只做核对与实现规格）。
> 状态：**未施工**，本文是施工前的实现说明；施工按 §8 的提交顺序走。
> 硬前提：所有 UI 名称以 `app/src/main/res/values-zh/strings*.xml` 为准（strings 按功能拆在多个文件里，不许只查 `strings.xml`）。

---

## 0. 一句话结论

**把底栏第 4 格「消息」换成「库」（内置动作目录 + 启动与面板置顶），消息提醒 / 通知滤盒 / 验证码三行并入扩展页；扩展里「启动与面板」整张卡和「内置动作」行全部消失。**

---

## 1. 目标结构

| Tab | 根页 | 内容 |
| :--- | :--- | :--- |
| 首页 | `AppNavKey.HomeMain` | 不动 |
| 晃动 | `AppNavKey.ShakeGestures` | 不动 |
| **库**（新，占原消息格） | 复用 `AppNavKey.ActionCenter` | 启动与面板 8 项置顶 + 内置动作目录 |
| 扩展 | `AppNavKey.ExtensionHub` | 动作 2 + 消息 3 + 工具 5 + 快捷操作 2 + 维护 6 = 18 行 |

枚举改造：`MainBottomNavDestination.Notification` **改名 `Library`**（代码名跟语义走）。
恢复处加兜底，避免旧存档炸：

```kotlin
// MainNavHost.kt 的 savedBottomNavTab 初始化
runCatching { MainBottomNavDestination.valueOf(saved) }
    .getOrDefault(if (saved == "Notification") MainBottomNavDestination.Library else MainBottomNavDestination.Home)
```

---

## 2. 已定死的决策（含被否掉的方案）

| 议题 | 决定 | 否掉的方案 / 原因 |
| :--- | :--- | :--- |
| tab 数量 | 保持 4 格 | 加第 5 格：一个只读目录不值得占永久入口，且 4 种底栏/侧栏都要重排 |
| 消息页去向 | 并入扩展，降为二级页 | 留在底栏：那三行撑不满一屏的现状不变 |
| 扩展保留哪些行 | 只删「内置动作」和「启动与面板」 | 把「应用内直达」「快捷方式」也挪走：用户没要求，属于越权改动 |
| 库页放什么 | 面板 8 项 + 内置动作目录 | 再塞快捷动作 / 图标库：库会变成第二个扩展 |
| 面板位置 | 库页第一段，不带段标题 | 留在扩展里只删标题：等于没搬 |
| 段标题「内置动作」 | 保留 | 去掉：面板段与动作网格两块之间没有任何分隔 |
| 扩展页「动作」段 | 保留，只剩 2 行 | 整段删：`应用内直达`、`快捷方式` 会失去唯一入口 |

---

## 3. 库页规格

### 3.1 页面区域 → 组件 → 理由（AGENTS 5.3 要求的实现说明）

| 区域 | 组件 | 理由 |
| :--- | :--- | :--- |
| 顶栏「库」大标题，无返回箭头 | `MiuixHubScaffold` | 与首页 / 晃动 / 扩展三个根同构 |
| 搜索 | 列表首行常驻搜索框 | 只作用于动作段；不引入第二个 `BackHandler` |
| 启动与面板 8 项（无段标题） | `SettingGrid2Row` × 4 行 | 现成组件，已有 `gestureActive` 置灰逻辑 |
| 段标题「内置动作」 | `settingsLazySmallTitle` | 与扩展页分段同款 |
| 筛选（全部 / 启动面板 / 可配置） | `GlassTabRow` | 复用动作中心现有实现与 `contentUnderBar` 逻辑 |
| 动作网格 | `LazyColumn` 每行 4 格 | 保持虚拟化，沿用 `actionCenterRows` / `ActionGridCell` |
| 动作详情 | `ActionDetailScreen` | 复用现有页面，禁止自建精简列表（AGENTS 5.4） |

### 3.2 页面从上到下

1. 顶栏：大标题「库」；右上角搜索图标，展开后过滤动作段。
2. 第一块（无段标题）：8 个面板，2 列 × 4 行，沿用现有 `SettingGrid2Row` 四行；前 6 格在手势服务未启用时置灰，后两格（快捷轮盘 / Shell 命令面板）不受限——保持现有行为。
3. 第二块：段标题「内置动作」+ 筛选条（全部 / 启动面板 / 可配置）+ 7 段网格（导航与系统、开关与调节、截屏与识别、面板与启动、指针与高级、仅特定入口、其他），每格 58dp 圆角图标 + 两行名称；右上小圆点 = 需要参数，左上角标 = 仅特定入口。
4. 点格子进 `ActionDetailScreen`，返回回到库根。

### 3.3 交互与状态

- 面板段滚出屏幕后，筛选条才吸附到顶栏下（复用 `LocalMiuixContentUnderBar` + `GlassTabRow`，不新做悬浮条）。
- 搜索激活时收起面板块与筛选条，只显示动作结果。
- 重按库 tab 回顶（`bottomNavReselectCount`）。
- 根页不拦截系统返回，按现有规则回首页 tab。
- `gestureActive`（`settings.serviceEnabled && accessibilityGranted && notificationGranted`）的判定从 `ExtensionHubScreen` 搬到库根，面板前 6 格的置灰行为不变。
- 列数：手机 4 列；宽屏按 `((maxWidth - 24.dp) / 80.dp).toInt().coerceIn(3, 8)` 自适应。**只在本页计算，不改共享常量 `ACTION_GRID_COLUMNS`**（它同时供动作选择器使用）。

### 3.4 文案与图标

| 用途 | 值 | 出处 |
| :--- | :--- | :--- |
| tab 标签 + 页标题 | 库（六语种新增） | 新增 `main_nav_library` |
| 无障碍描述 | 库 | 新增 `cdBottomNavLibrary()` |
| 第一个面板 | 应用索引 | `layout_settings_entry_title` |
| 面板 | 快速启动器 | `quick_launcher_editor_title` |
| 面板 | 蜂窝启动器 | `honeycomb_launcher_editor_title` |
| 面板 | 圆环启动器 | `fv_ring_launcher_entry_title` |
| 面板 | 全息启动器 | `holographic_launcher_entry_title` |
| 面板 | 小组件面板 | `widget_panel_settings_title` |
| 面板 | 快捷轮盘 | `extension_quick_wheel_entry_title` |
| 面板 | Shell 命令面板 | `shell_panel_entry_title` |
| 段标题 | 内置动作 | `extension_action_center_title` |
| 筛选 | 全部 / 启动面板 / 可配置 | `action_center_filter_all` / `action_center_filter_panel` / `action_center_filter_configurable` |

- 原 `extension_action_center_subtitle`（「查看、配置并试运行每个动作」）**不进根页**：tab 根上不挂引导卡。
- 图标：底栏用 `Apps`（`MaterialSymbolVectors.paths` 已有描边），**必须在 `filledPaths` 补一条 FILL=1 的 `Apps`**，否则经典底栏选中态走 `classicNavFilledSymbol()` 会在 `requireNotNull` 上抛异常；侧栏用 `MiuixIcons.Glass.GridView`（miuix `0.9.5-beta03` 的 glass 图标集实测 512 个里存在）。字形来源不可用时，退路是让 `classicNavFilledSymbol` 缺字形时回落描边版（2 行）。

---

## 4. 扩展页规格（5 段 18 行）

| 段 | 行 | key |
| :--- | :--- | :--- |
| 动作 | 应用内直达 | `activity_shortcut_entry_title` |
| 动作 | 快捷方式 | `extension_shortcut_test_title` |
| 消息 | 消息提醒 | `message_reminder_title` |
| 消息 | 通知滤盒 | `notification_history_title` |
| 消息 | 验证码 | `otp_hub_entry_title` |
| 工具 | 拖拽流转 / 链接调度 / 随手剪贴板 / 冻结 / 宏 | 不变 |
| 快捷操作 | 外部调用 / 分享面板 | 不变 |
| 维护 | 图标主题 / 图标库 / 设置备份 / 引擎包 / 诊断 / 关于 | 不变 |

- 「消息」段填在「启动与面板」腾出的位置（第二位）。
- 另外：`extension_shortcut_test_title` 的中文目前是「快捷方式」，英文 `Shortcuts`、ru「Тест ярлыков」、ja「ショートカットをテスト」都带“测试”语义，中文漏了两个字，应补成「快捷方式测试」（独立提交）。

---

## 5. 消息搬迁

1. `NotificationHubScreen`：从 `MiuixHubScaffold` 换成带 `onBack` 的 `SettingsLazyScreenScaffold`，标题继续用 `main_nav_notification`（「消息」）；3 张卡与 `groupedCardItems` 不变。
2. 三件落栈改动：
   - `savedBottomNavTab` 初始化与 `LaunchedEffect` 改为落扩展 tab，栈为 `[ExtensionHub, NotificationHub, NotificationHistory]`；
   - 删掉 `notificationBackStack`，并入扩展栈；
   - `NotificationHub` 从 `AppNavKey.isRootDestination()` 移除。
3. 外部入口的落点不变：桌面快捷方式「通知滤盒」、`PATH_NOTIFICATION_HISTORY` app link、外部调用条目、设置搜索——都仍然指向 `NotificationHub`，只是栈底从 tab 根变成扩展根。
4. 顺手清 `AppNavKey.isNotificationBranch()`（只有测试在用）。

---

## 6. 接线与清理

- 一个 tab 的名字/图标在 **5 处**手写，必须一次改全，漏一处就是“经典底栏写库、玻璃底栏还写消息”：
  1. `app/src/main/java/com/slideindex/app/ui/MainBottomNav.kt`（经典底栏 + 玻璃侧栏，两份手写 item）
  2. `app/src/main/java/com/slideindex/app/ui/MainMiuixBottomNav.kt`（图标 `when` + 文案 `when`）
  3. `app/src/main/java/com/slideindex/app/ui/MainMiuixNavigationRail.kt`（`items` 列表）
  4. `app/src/main/java/com/slideindex/app/ui/MainMiuixFloatingNavBar.kt`（文案 `when`）
  5. `app/src/main/java/com/slideindex/app/ui/a11y/A11yDescriptions.kt`（`cdBottomNavNotification` → `cdBottomNavLibrary`）
- `MainNavHost.registerMainTabNavEntries` 的 `Library` 分支必须照 `ExtensionNavEntries.kt` 的超集注册（它已经把 `homeNavEntries`、各 launcher、`shellCommandNavEntries` 全量拉进来），否则面板入口与详情页「打开配置」会点到未注册的页面。
- 深链 `NAV_ROUTE_ACTION_DETAIL_PREFIX` 的初始栈从 `[ExtensionHub, ActionCenter, ActionDetail]` 改成 `[ActionCenter, ActionDetail]`。

---

## 7. 删除清单

- 扩展：「启动与面板」段标题 + 8 行、「内置动作」行。
- 导航：`NotificationHub` 的根身份、`notificationBackStack`、`AppNavKey.isNotificationBranch()`。
- 底栏：「消息」格的文案、图标、无障碍描述。

---

## 8. 提交顺序与验收

### 提交 1：`feat(nav): 消息并入扩展`

范围：`ExtensionHubScreen.kt`、`NotificationHubScreen.kt`、`ExtensionHubNavEntries.kt`、`NotificationNavEntries.kt`、`MainNavHost.kt`、`AppNavKey.kt`、相关 strings。
中间态会在扩展与旧 tab 各出现一次消息入口，仅供本机验证，不发布。

### 提交 2：`feat(nav): 库 tab 替换消息 tab`

范围：`ActionCenterScreen.kt`、`MainBottomNav.kt`、`MainMiuixBottomNav.kt`、`MainMiuixNavigationRail.kt`、`MainMiuixFloatingNavBar.kt`、`A11yDescriptions.kt`、`MaterialSymbolVectors.kt`、`MainNavHost.kt`、`AppNavKey.kt`、六语种 strings。
完成后 `NotificationHub` 不再是根。

### 提交 3：`fix(strings): 快捷方式测试 文案补全`

范围：`values-zh/strings_shortcut_test.xml`。纯文案，与上面两刀分开。

### 每刀验收

1. `.\gradlew.bat :app:compileFullDebugKotlin --offline`（先确认没有别人的 Gradle 在跑）。
2. grep 确认没有新增：裸 `Card(`、`summary = ""` 的导航行、用 `AnimatedContent` / `Dialog` 冒充页面。
3. 真机截图：库页默认态 / 滚到动作段 / 搜索态；扩展页；消息子页（含返回）；快捷方式与 app link 落点。
4. 每个改动文件跑 `python scripts/normalize-eol.py --check`，再跑 `git diff --numstat -- <文件>`：删除行数必须等于实际改动行数。
5. `git add` 逐个文件写路径，禁止 `-A` / `.`；默认不 push。

---

## 9. 明确不做

- 不加第 5 个 tab。
- 应用内直达、快捷方式、图标库不搬出扩展。
- 不给 `ActionCenter` 另存一份只读副本。
- 不夹带 5 处 bar 的列表化重构（要做得单开一刀，且不改行为）。
- 不动首页与晃动两个 tab。

---

## 10. 施工前需要现场确认的两点

1. `Apps` 的 FILL=1 字形能否从现有生成流程产出；不能就走回落描边。
2. 库页宽屏列数在侧栏模式下实机看一次（3 列最窄时每格名称会不会挤成两行省略号）。

---

## 11. 实现记录

分支 `feat/nav-library`（worktree `D:\AndroidDev\Projects\cebian-nav-library`），基于 `2b7166ecb`。三个提交：

| 提交 | 内容 |
| :--- | :--- |
| `48c3fe3ca` | `feat(nav)`: 消息并入扩展 + 库 tab（22 文件） |
| `18a1b81a9` | `fix(i18n)`: 快捷方式测试页中文补全 |
| `303af695a` | `docs(nav)`: 本文 |

### 与原计划的三处偏差

1. **筛选条改为段内滚动项**，不再吸附顶栏下。原因：面板段在上面，把筛选条钉在顶栏等于暗示它会筛选那 8 个面板；仓库里也没有 `stickyHeader` 的既有样式可复用。搜索条仍在顶栏，滚动到任何位置都能用。要改成吸附，需要新写一个带实色背景的 sticky 头，建议单独一刀。
2. **`Apps` 不新增 FILL=1 字形**：它本身是点阵图标，Material Symbols 的 FILL=0/1 几何一致；改成 `classicNavFilledSymbol` 缺字形时回落描边（2 行），不再为单图标维护一份 path。
3. **两刀合并成一刀**：`MainNavHost.kt` 里"消息落栈"和"库 tab 落栈"改动交织，按 hunk 拆会产出不编译的中间提交；因此只保留独立的两刀（功能 / 文案）加一刀文档。

### 验证状态

- `.\gradlew.bat :app:compileFullDebugKotlin --offline` 通过（每次构建前确认没有别人的 Gradle 在跑；构建缓存目录 `D:\DevCache\.gradle` 与他人共享，遇到 `build-cache-1.lock` 超时重跑即可）。
- `:app:testFullDebugUnitTest --tests ...AppNavBackStackIntegrationTest` 通过。
- 改动文件全部 LF（`normalize-eol --check` 无告警），`git diff --numstat` 删除行数均为真实改动，无整文件假 diff。
- **未上机验证**：库页三态（默认 / 滚到动作段 / 搜索态）、扩展页、消息子页返回、快捷方式与 app link 落点的截图都还没做，需在真机上按 §8 验收。


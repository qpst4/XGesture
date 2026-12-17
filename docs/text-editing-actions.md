# 文本编辑动作接入与验收

## 实现映射

| 区域 | 组件 | 理由 |
|---|---|---|
| 动作选择 | 现有共享动作网格，文本编辑分组 | 沿用目录、搜索与各入口过滤策略 |
| 光标配置（Activity） | MiuixAdaptiveDialog + BasicComponent | 选择参数，不新增页面 |
| 光标配置（悬浮宿主） | CursorMovementInlinePicker | 在原浮层内选值，避免 Activity Dialog token 问题 |
| 编辑工具栏 | 服务持有的不抢焦点窗口，接入悬浮窗材质与模糊；顶部拖动把手/标题/关闭，两行编辑按钮 | 共用执行器，常规隐藏保留挂载顺序 |

## 源码入口清单

下列为源码调用点，不代表每个宿主均已做真机可达性验收。消息专用 MessageAction 选择器不属于 GestureAction；Scaffold 中的同名引用只是注释。

| 文件与调用行 | 共享组件 |
|---|---|
| `app/src/main/java/com/slideindex/app/service/ExpandPanelSlotEditActivity.kt:138` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/CornerGestureSlotEditorHost.kt:252` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/CornerGestureSlotEditorHost.kt:325` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/FvCustomGestureScreen.kt:265` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/GestureActionPickerScreen.kt:473` | `actionPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/navigation/CornerGestureSlotNavEntries.kt:58` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/DockNavEntries.kt:85` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/ExtensionHubNavEntries.kt:194` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/FloatBallNavEntries.kt:1257` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/FloatingPointerNavEntries.kt:189` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/FloatingPointerNavEntries.kt:414` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/HomeNavEntries.kt:635` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/HomeNavEntries.kt:1042` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/HomeNavEntries.kt:1135` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/MultiTouchNavEntries.kt:155` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/PhysicalKeyNavEntries.kt:67` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/ShakeNavEntries.kt:110` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/navigation/ShakeNavEntries.kt:565` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/HoneycombLauncherAddPickerScreen.kt:234` | `quickLauncherAddPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/QuickLauncherAddOverlaySections.kt:710` | `quickLauncherAddPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/QuickLauncherAddPickerScreen.kt:265` | `quickLauncherAddPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/QuickLauncherAddPickerScreen.kt:559` | `quickLauncherAddPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/QuickWheelSlotEditorScreen.kt:397` | `GestureActionPickerScreen` |
| `app/src/main/java/com/slideindex/app/ui/ringlauncher/RingSlotPickScreen.kt:367` | `quickLauncherAddPickerActionItems` |
| `app/src/main/java/com/slideindex/app/ui/WidgetPickerScreen.kt:816` | `quickLauncherAddPickerActionItems` |

普通选择器：侧滑、角落、指尖环、悬浮球、悬浮指针、Dock、多指、物理键、晃动/背部轻敲、通知、组合动作、扩展槽位以及快捷轮盘编辑共用 actionPickerActionItems。触发条件为进入相应动作绑定页后点击“移动光标”；回传已配置的 GestureAction.MoveCursor。

启动器选择器：快捷启动器及其文件夹、蜂窝、圆环槽位、小组件面板共用 quickLauncherAddPickerActionItems。选择参数后编码成 QuickLauncherItem.action，再经宿主现有回调保存。

独立浮层适配：快捷启动器浮层及文件夹、小组件选择器通过 onRequestMoveCursor 在原浮层选值。Activity 宿主使用自适应对话框。音量槽位的实际链路为 ExpandPanelSlotEditActivity → GestureActionPickerScreen，已通过共享列表受益。旧 ExpandPanelSlotPicker 经 ui-entry-check 确认无调用点，本次未改动，登记为后续删除候选。

## 行为约定

- 段落以显式换行分界，自动折行不另算一段；全文首尾不使用页面移动粒度。
- 有选区时删除选区，无选区时向前删除；不通过重写全文模拟编辑。
- “粘贴”统一为旧 `CLIPBOARD_PASTE`（ID 86），使用系统当前剪贴板；`158` 仅作已保存 `TEXT_PASTE` 绑定的解码别名，映射回旧动作，不再有独立入口。
- 手势与工具栏共用 `TextEditingController.perform(ClipboardPaste)` → `ClipboardPasteCoordinator.pasteCurrentClipboard`。FV 多输入框模式只负责选目标，仍直接对目标输入框执行 `ACTION_PASTE`，不读取或回写剪贴板；普通模式只粘当前焦点输入框。
- Android 13+ 撤销、重做和删除使用无障碍输入连接；旧系统仅在现有特权通道可用时尝试按键，失败提示不支持。
- 撤销和重做由目标编辑器处理，异步输入 API 不提供编辑器接受结果；不报告“已撤销”等成功提示。
- 工具栏 Ctrl+左右按词移动，Ctrl+上下定位当前段首/段尾；Shift 扩展选区。焦点/窗口事件会清除跨输入目标的修饰键状态，点击前再做一次目标校验。
- 不新增持久化存储；参数沿用原动作绑定与备份链路。

## 验收记录

### 本次调整（统一粘贴 + 工具栏材质）

- `.\gradlew.bat :app:compileFullDebugKotlin --offline` 通过。
- `.\gradlew.bat :app:compileFullDebugAndroidTestKotlin --offline` 通过。
- `.\gradlew.bat :core:gesture:testDebugUnitTest --offline` 全部通过，含 158 旧绑定在普通解析、组合动作、槽位剪贴板文本中的兼容测试。
- `.\gradlew.bat :app:testFullDebugUnitTest --offline --tests "com.slideindex.app.ui.picker.*" --tests "com.slideindex.app.clipboardfloat.*"` 通过。
- **待真机复验**：当前 adb 没有连接设备。旧 `.tmp/text-editing-*.png` / `.xml` 是上一版动作栏截图，不代表本次材质和顶部行样式；新 UI、FV 红框点选、关闭/重挂后的模糊清理和 Android 16 设备测试尚未在真机复验。

### 上一版记录（保留备查）

- 已通过 FullDebug Kotlin 编译与 APK 构建。
- 已通过所选 17 项单元测试（边界 3、序列化 2、新目录 2、原动作中心 6、原分类 4）。
- 备份登记检查通过，无新增持久化存储。
- Android 16（API 36）真机 2 项集成测试通过，耗时 35.065 秒：
  - 临时原生 EditText：段首/段尾/全文首定位、字符移动、光标选词、复制、重新选择后剪切、系统剪贴板粘贴、撤销、重做、删除、全选；工具栏 Shift 扩选、保持输入焦点、跨输入框复位、重复显隐。
  - 普通共享列表、启动器共享列表：点击“移动光标”进入配置，选择“当前段落结尾”，回传 MoveCursor(PARAGRAPH_END)，配置关闭。
- 截图：`.tmp/text-editing-toolbar.png`、`.tmp/text-editing-picker-0.png`、`.tmp/text-editing-picker-1.png`；对应 XML 保存相同前缀。
- bounds：工具栏第一列两行左边界均为 56，末列两行右边界均为 1024；两个配置对话框标题与首个选项左边界均为 99。
- 使用 UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES 读取与 uiautomator 相同的 AccessibilityNodeInfo bounds。裸 uiautomator dump 会暂停无障碍服务，服务窗口因此销毁，不能用于此浮窗的在场验收。

### 对照 ui-page-review-checklist.md

- [x] 实现前列出区域 → 组件 → 理由。
- [x] 复用既有动作网格及其页面级 12dp；未新增裸 Card、空 summary、AnimatedContent 或 remember(revision) 刷新。
- [x] Activity 配置使用自适应对话框；悬浮宿主原地选择参数，不新增伪页面导航。
- [x] 标题/选项与工具栏两行边界使用节点 bounds 核对，截图留存。
- [x] 两套共享选择器回传具体参数；序列化往返测试验证参数不丢失。
- [x] 完成规定的 FullDebug Kotlin 编译。
- [ ] 未逐一进入全部宿主、保存真实用户绑定并检查持久化列表；本次通过共享组件调用链与全部槽位目录策略覆盖确认接线，没有改写宿主的保存机制。
- [ ] 未全面验证 WebView、Compose 和各第三方编辑器；撤销重做由目标编辑器支持。
- [ ] Android 12/12L 的特权回退尚未真机验证。


## LF 与差异复核

所有新增和修改文件均通过 normalize-eol.py --check。既有文件实际替换共 3 行：网格标签条件 1 行、无障碍 XML 2 行；git diff 的删除行数也为 3，没有整文件行尾翻转。

| 既有文件 | diff 新增 | 实际替换 / diff 删除 |
|---|---:|---:|
| `app/src/main/java/com/slideindex/app/gesture/ActionExecutor.kt` | 14 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/gesture/GestureSessionActionDispatch.kt` | 4 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/service/SlideIndexAccessibilityService.kt` | 12 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/ActionCenterCatalog.kt` | 13 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/WidgetPickerScreen.kt` | 16 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/gesturepicker/GestureActionPickerLazyItems.kt` | 6 | 1 / 1 |
| `app/src/main/java/com/slideindex/app/ui/gesturepicker/GestureActionPickerSearch.kt` | 43 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/picker/GestureActionCatalog.kt` | 23 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/picker/GestureActionConfigPolicy.kt` | 1 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/QuickLauncherAddOverlaySections.kt` | 14 | 0 / 0 |
| `app/src/main/java/com/slideindex/app/ui/quicklauncher/QuickLauncherEditorAddPickerLazyItems.kt` | 12 | 0 / 0 |
| `app/src/main/res/xml/accessibility_service_config.xml` | 2 | 2 / 2 |
| `core/design/src/main/java/com/slideindex/app/ui/GestureActionOutlinedIcons.kt` | 22 | 0 / 0 |
| `core/gesture/src/main/java/com/slideindex/app/gesture/GestureAction.kt` | 71 | 0 / 0 |

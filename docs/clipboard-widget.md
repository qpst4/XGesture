# 剪贴板内置微件 · 实现说明

> 代码位置：`app/src/main/java/com/slideindex/app/widget/component/`（`ClipboardCard.kt` 为主）
> 数据层：`core:clipboard` + `app/.../clipboard/ClipboardHistoryRepository.kt`

## 1. 结构

| 部分 | 实现 |
|---|---|
| 卡片 | `ClipboardCard`：单行 / 多行卡片两种布局（由「列表样式」切换）；顶部状态胶囊、搜索、多选；两列瀑布流（多行卡片）一条一卡 |
| 工具条 | `ClipboardActionBar`：细线图标、分割线相邻淡出、选中圆角底色、按 x 比例跟手选择、震动 |
| 菜单 | `ClipboardItemMenuOverlayWindow`：全屏透明无障碍浮层，菜单按锚点上下翻转/左右夹取，区域模糊 |
| 浮窗 | 复用 `ComponentFloatOverlayWindow`（`TYPE_CLIPBOARD`），支持透明度、钉住（默认开）、收起成球 |
| 预览 | `ClipboardPreviewOverlayWindow`：全屏图片预览，底部复用同一套 8 个动作 |

## 2. 数据

- `ClipboardEntry.pinned`（DB v5→v6 迁移，`ALTER TABLE ... ADD COLUMN pinned`），查询 `ORDER BY pinned DESC, created_at DESC`；
- keyset 分页（`queryPageBefore`），首屏 40 条、滚到底 `loadMore`；容量由 `ClipboardHistoryCapacity` 封顶；
- 收藏与当前 tab：`ClipboardWidgetPrefs`（`clipboard_widget`，已登记备份）。

## 3. 设置（「浮动剪贴板」页，共 6 项）

| 设置 | 接线点 |
|---|---|
| 启用 | `ComponentFloatOverlayWindow.show` 对 `TYPE_CLIPBOARD` 先读快照 |
| 键盘弹出显示 + 先显示入口 | `ClipboardFloatHost.showForIme` → 新组件，勾选时 `startCollapsed` |
| 列表样式 | `ClipboardCard` 读 `clipboardFloatListStyle` 切单行/多行 |
| 自动关闭秒数 | 外壳 `resetAutoClose`，钉住时跳过 |
| 失焦自动半透明 | `ACTION_OUTSIDE` 时 alpha×0.45，触摸恢复 |
| 应用黑名单 | `showForIme` 前台包名过滤 |

## 4. 动作

复制、粘贴（先收起浮层/菜单，延迟 200ms 后走 `ClipboardPasteCoordinator`）、系统分享/分享到当前 App（`queryIntentActivities` 按前台包过滤）、编辑（原图）、保存到相册、翻译、搜索、智能分词（图片走 MLKit OCR，带原图打开取词面板）。

## 5. 已知限制

- 菜单区域模糊依赖系统 `createBackgroundBlurDrawable`，不可用时退回 92% 纯色；
- 部分 App（自绘输入框/WebView）不接受模拟粘贴，会降级为“已复制”；
- 旧 `ClipboardFloatService` 已无入口，标 `@Deprecated`，待验证后删除。

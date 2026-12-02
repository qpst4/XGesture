# 设置备份覆盖说明（2026-12）

这份文档回答两个问题：**什么会进备份**、**什么不会**，以及恢复后哪些东西需要重启才生效。
代码侧的单一事实来源不是这份文档，而是两张登记表：

- `feature/settings/.../SettingsBackupExternalStore.kt`：可备份的独立存储（带物理名 `storageName`）。
- `feature/settings/.../SettingsStorageAudit.kt`：明确不备份 / 已由分区覆盖的存储（必须写理由）。
- `feature/settings/.../SettingsBackupPaths.kt`：`filesDir` 目录清单。

守卫：`python scripts/check-backup-coverage.py`（CI + pre-commit）。源码里出现一个没登记的
prefs / DataStore / SQLite / `filesDir` 目录，直接失败。

## 1. 备份分三层

| 层 | 内容 | 谁负责 |
|---|---|---|
| 主设置 | `slide_index_settings` DataStore 的全部键（775 个） | `settings.json` 的 `preferences`，键数快照测试兜底 |
| 独立存储 | 宏、图标、快捷方式、物理按键、链接分发、快捷菜单、页面滚动、放大镜、移动屏幕、亮度面板、快捷轮盘提示等 | `SettingsBackupExternalStore` + `SettingsBackupExternalStores` |
| 专用分区 / 文件 | 多指手势 JSON、通知过滤偏好、OTP/通知/Shell/搜索历史、云端 OCR 配置、`filesDir` 目录 | `SensitiveBackupSections` + `SettingsBackupPaths` |

敏感数据（验证码记录、通知历史、剪贴板、识图 OCR 历史、Shell 输出）只在勾选
「包含敏感记录与历史数据」时导出；`CLIPBOARD_HISTORY` / `LINK_DISPATCH_HISTORY` 等
`SENSITIVE_BACKUP_DIRS` 同理。

## 2. 不备份的东西（以及为什么）

- **设备相关**：多指手势的触摸协议 / 触摸设备路径、媒体投影授权、LSPosed 模块状态。
  换设备恢复只会把识别或授权打坏。
- **可重建**：服务开关 / 摇一摇 / 预测性返回的镜像、语言缓存、收纳提醒镜像、拖放文件镜像、
  图片编辑器上次工具状态、下载进度缓存。
- **可下载**：`ocr-models/`、`translate-models/`、`native-engine-packs/`（体积大且跟设备绑定）。
- **运行态**：临时免打扰计时、任务切换器锁列表、崩溃 / 诊断日志。

完整名单和逐条理由见 `SettingsStorageAudit`。

## 3. 多指手势（全局触控）的特殊约定

`multiTouchGestureJson` 备份：`enabled`、`keyboardBehavior`、`avoidTriggerEdges`、
`edgeAvoidWidthMm`、全部条目（区域 / 名称 / 启停 / 提示 / 排序 / 手绘轨迹）。

**不备份**：`touch_protocol`、`touch_device_path`。导入时保留当前值，不覆盖。

## 4. 恢复后需要手动重启 / 重新授权的东西

备份里有 ≠ 恢复后立刻生效。下面这些只读一次启动状态，恢复后要重启 App：

- 界面语言（`app_ui_language_tag`）：`AppLocaleApplier` 只在启动时和设置页修改时应用；
- 启动图标主题 / 动态图标组件启用状态：已由导入流程重放，个别 launcher 需重进桌面；
- 媒体投影授权、Shizuku / root 授权：属于系统状态，恢复后重新授权。

其余设置（边缘手势、宏、图标、快捷轮盘、多指手势、剪贴板等）由内存刷新或
`SettingsRepository` 快照流自动生效。

## 5. 新增设置时的检查清单

1. 存主 DataStore → 自动进备份；新键会触发 `SettingsModuleRegistryTest` 快照，确认模块归属。
2. 存独立 prefs / DataStore / SQLite → 进 `SettingsBackupExternalStore`，接 encode/apply。
3. 不备份 → 进 `SettingsStorageAudit`，写可验证理由；禁止“和 X 保持一致”。
4. 新增 `filesDir` 目录 → `SettingsBackupPaths` + `SettingsModuleRegistry.DIRECTORY_MODULES`。
5. 跑 `python scripts/check-backup-coverage.py`，并补一个导出→导入的 round-trip 测试
   （手写 JSON 的分区尤其需要）。

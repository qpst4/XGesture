# 静态质量门锁一览（2026-12）

> 这份清单只回答一件事：**哪些规则不会让编译失败、只会在真机上表现成 bug，因此必须有脚本兜底。**
> 新增门锁时同步改这里；不要只写进 PR 描述。

## 一条命令自检

```bash
python scripts/check-all.py            # 12 条全跑，约 1.5 分钟
python scripts/check-all.py --fast     # 跳过 hardcoded / guard-tests
python scripts/check-all.py --only translations,cards,search-index
python scripts/check-all.py --list
```

红的那条会打印末尾 20 行输出。单条脚本也可以直接跑，参数与 CI 一致。

## 清单

| 门锁 | 拦什么（不会编译失败的那类错） | CI | pre-commit | 红了怎么修 |
| :--- | :--- | :---: | :---: | :--- |
| `check-dialog-exit.py` | 弹窗被 `if` / `when` / `?.let` / `AnimatedVisibility` 条件组合，退场动画丢失 | ✅ | — | 保持弹窗常驻、用 `show = ...` 驱动；把数据清空挪到 `onDismissFinished` |
| `check-cards.py` | 业务页面直接 `import Card` / 手写 `Card(...)`（AGENTS 5.1） | ✅ | — | 用 `groupedCardItems` / `CardSegment` |
| `check-runtime-hooks.py` | `PanelRuntimeHooks` 等 `@Volatile` 槽位增加（AGENTS 4.4） | ✅ | 暂存含 `*Hooks/*Access` 时 | 删除旧槽位后 `--write-baseline`；新增槽位应改构造注入 |
| `check-translations.py` | 语言缺 key、values 结构坏、默认语言 GBK 乱码、**格式占位符跨语言不一致** | ✅ | 改了 `res/values*` 时 | 补译文；占位符按默认语言逐索引对齐（顺序可变、类型不可变） |
| `check-material-text-color.py` | miuix 容器里的 material3 `Text` 不传 color → 静默黑字 | ✅（`--max-warn 0`） | — | 补 `color = MiuixTheme.colorScheme...`；改规则前先看 `scripts/tests/test_check_material_text_color.py` |
| `scripts/tests/`（unittest，127 例） | 守卫脚本自身的规则写错：占位符 / `%%` / 裸 `%d`、`i18n-ignore` / baseline 双向、卡片漏判与误判、备份名字解析、GBK 乱码启发式、搜索索引抽取原语、声明文件行尾、UI 模式基线与 0 文件、material3 容器归属与嵌套、文档漂移解析、发布阈值单一来源、弹窗祖先块判定 | ✅ | — | 修规则或改期望，别删用例 |
| `check-hardcoded-strings.py` | Compose 新增中文字面量 | ✅ | — | 抽到 `strings*.xml`；确实是数据就 `// i18n-ignore` |
| `check-settings-search-index.py` | 设置搜索索引生成文件落后 / 页面零行未登记 | ✅ | ✅ | `python scripts/gen-settings-search-index.py` 后一起提交 |
| `check-backup-coverage.py` | 新开 prefs / DataStore / 目录没登记备份（AGENTS 八） | ✅ | ✅ | 可备份 → `SettingsBackupExternalStores`；不备份 → `SettingsStorageAudit` + 可验证理由 |
| `check-ui-patterns.py` | 空 summary 导航行、只靠 `remember(revision)` 刷新、假页面、直接 `import Card` | ✅（全树+基线） | ✅（仅暂存） | 按 `docs/ui-page-review-checklist.md` 改；修掉存量后 `--write-baseline` 收紧 `scripts/ui-patterns-baseline.txt`（现 22 条） |
| `check-notices-sync.py` | `THIRD_PARTY_NOTICES.md` 与 `assets/licenses/third_party_notices.md` 不一致 | ✅ | — | 两份同步改 |
| `check-docs-drift.py` | `docs/DEPENDENCY_AUDIT.md` 的版本号 / compileSdk / 模块清单与 gradle 脱节 | ✅ | — | 改文档或改配置，两者必须一致 |
| `check-material-text-color.py` | miuix 容器里的 material3 `Text` 不传 color → 静默黑字 | ✅（`--max-warn 0`） | — | 补 `color = MiuixTheme.colorScheme...`；改规则先看 `scripts/tests/test_check_material_text_color.py` |

**2026-12 修正（这条门锁之前是"统计工具"不是"门锁"）**：它原先输出 95 条 WARN、2 条 MEDIUM，
从未接 CI，理由是"进 CI 只是刷日志"。复算发现 **81/95 是规则自己的误报**——material3 的
`TextButton` / `Card` 被当成"会换色的容器"，而它们下发的是 material3 自己的
`LocalContentColor`，颜色本来就是对的；另有嵌套容器误判（material3 `OutlinedButton` 套在
miuix `Button` 的 lambda 里，`Surface` / Chip 族同理）。规则改对之后真正要修的只有 15 处
（13 处 `CardSegment` 内文案 + 1 处 miuix 按钮内标题 + 1 处面板标题），均已补显式 color，
门锁以 `--max-warn 0` 接入 CI。

教训：**"输出太多所以先不接 CI"往往是规则写错了**。先把分级和容器归属改对，再看阈值；
否则一条永远不红的门锁会一直显示"通过"。

## 新增一条门锁的步骤

1. 写 `scripts/check-xxx.py`，docstring 里写清**为什么存在**（贴真实事故：崩溃栈、机型、日期），
   并约定退出码（0 通过 / 1 失败）。
2. 输出前加 UTF-8 兜底，否则 Windows 的 cp936 会把 `print("✅")` 变成 `UnicodeEncodeError`：
   ```python
   sys.stdout.reconfigure(encoding="utf-8", errors="replace")
   ```
3. 接进 `.github/workflows/ci.yml`，并加到 `scripts/check-all.py` 的 `CHECKS`（标 `slow=True`
   表示不进 `--fast`）。
4. 规则有分支（例外、转义、多语言）时，在 `scripts/tests/` 补标准库 `unittest`，
   `python -m unittest discover -s scripts/tests -v` 要能跑。
5. 在本文件加一行。

## 这些规则对应的真实事故

| 门锁 | 事故 |
| :--- | :--- |
| 翻译占位符 | `feat/floating-browser` 分支 `UnknownFormatConversionException` 闪退；`values-zh/plurals.xml` 的 `%d` 与默认 `%1$d` 并存，是合法写法，规则必须放行 |
| 默认语言乱码 | `values/strings.xml` 里 `Toggle Wi鈥慒i`、`group鈥檚`——UTF-8 被当 GBK 写回，英文界面显示中文 |
| 备份登记 | 2026-12 审计：移动屏幕 / 亮度面板 / 快捷轮盘提示三个 prefs 没进备份，恢复后设置丢失 |
| 裸 Card | 2026-11-20 全工程卡片重构：手拼 `Card` 破坏 Lazy 虚拟化 |
| 钩子台账 | 121 个 `@Volatile` 槽位，依赖隐式、测试无法替换（AGENTS 4.4） |
| 搜索索引 | 2026-11-30 补 44 页；12-02 三个功能提交又各漏一次 |
| UI 模式门锁假绿 | 2026-12 审计：CI 里无参数运行 → 干净检出 0 文件 → 恒打印"通过"，全树实扫有 22 处存量命中；改为全树+基线后第一次上膛 |
| 依赖审计文档漂移 | 2026-12：`DEPENDENCY_AUDIT.md` 写 Hilt 2.60.1 / compileSdk 37.1 / 17 个模块（实际 2.61 / 37.2 / 26 个），还把已 include 的 `:baselineprofile` 写成"未 include" |
| 弹窗退场丢失 | 2026-12 屏幕绘制「文字背景色」弹窗无退场。旧规则只看"上一行代码"且只认 `if (`/`.let {`，`when`、`AnimatedVisibility`、`if` 里隔一层 `Box` 全漏检；基线 0 行 ⇒ 门锁从未真正生效。修正后一次扫出 9 条历史遗留并登记 |

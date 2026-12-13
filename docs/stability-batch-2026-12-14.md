# 稳定化批次（2026-12-14）：门锁上膛与四个真缺陷

> 来源：按「10 小时工作量」计划执行的一批**只做稳定化、不做新功能**的改动。
> 每一项都是独立提交、可单独 `git revert`；除 A6/A7 两条门锁外，全部有单测钉子。
> 施工顺序：先修门锁（否则后面每个提交的 CI 都是假绿），再修缺陷，最后收口。

## 0. 一句话结论

这一批没有搬模块、没有改架构，只做了两件事：**把两条"永远通过"的门锁变成会红的门锁**，
以及**修掉四个用户能感知、但编译与现有单测都不会报的缺陷**（历史丢失 / 取词崩 / 挡层漏指 /
面板点了没反应 / 贴边卡空转）。

## 1. 交付清单

| 提交 | 类型 | 内容 |
| :--- | :--- | :--- |
| `afe23d12f` | 门锁 | UI 模式门锁在 CI 里扫 0 个文件却恒绿 → 全树 + 基线 22 条 |
| `677af2665` | 修复 | 通知历史改原子写，坏档不再被当成空历史清空（数据丢失） |
| `37799d71f` | 重构 | 取词三态文本抽成纯函数（行为不变） |
| `9df09270a` | 修复 | 取词选区两端夹取，避免越界 selection 崩溃 |
| `95a222950` | 修复 | 系统摘窗后的补挂从未生效（`WindowAttachment.rebind`） |
| `7d6ddfb87` | 修复 | 快速工具面板在收起动画期内重开必然失败 |
| `6fa9392ec` | 修复 | 贴边卡自动收起定时器句柄丢失（永久空转 + 泄漏） |
| `1b98d7a40` | 修回归 | `check-ui-patterns` 兼容单测里的 `StringIO` |
| `fe6711bf8` | 修回归 | 显式传文件时也扣仓库基线（pre-commit 误报） |
| `afc03f5a0` | 门锁 | 颜色门锁从"统计工具"改成真门锁（95 WARN → 0，接 CI） |

## 2. 四个缺陷：证据与验证

### 2.1 通知历史会被一次断电清零

`mutateOnDisk` 的 `write` 用的是 `File.writeText`（先截断再写），而 `CrossProcessStore.mutate`
的契约明确要求原子写。更糟的是 `NotificationHistoryCodec.decode` 内部 `runCatching` 后返回
`emptyList`，于是"文件坏了"与"没有历史"读起来完全一样，下一次合并落盘以空为基准 → 永久丢失。

修法：`CrossProcessStore.writeAtomically`（临时文件 + `fsync` + `rename`）+ 新增
`NotificationHistoryStore`（`[]` 与空白算正常空历史，其余"解析出 0 条"判损坏并改名留档）。

验证：`NotificationHistoryStoreTest` 7 例，其中"截断文件 → 读 → 留档字节完整"是核心回归。

### 2.2 取词面板可能因越界 selection 崩溃

`SELECT` / `EDIT` 两处 `substring` 只夹了靠近长度的一端。IME 组合态瞬时给出越界 selection 时
会得到 `substring(5, 3)` → `StringIndexOutOfBoundsException`。同族的 `OverlaySelectionToolbar`
在 `a6f7298a8` 之后已统一改成两端 `coerceIn`，这两处是漏改。

修法：先抽 `pickResultActiveText`（行为不变，12 例单测），再单独提交两端夹取 + 5 例越界单测。

### 2.3 取词挡层"被摘后补挂"从未生效

`PickTouchGuard.reattachIfDetached` 复用同一个 `WindowAttachment` 调 `attach`，而 `attach`
在 `view != null` 时直接拒绝；`guardView` 又只在挂载成功后赋值 —— 走到补挂时账本必然非空，
于是每 500ms 打一条 `re-attach failed`，挡层永远补不回来。Oplus / 反诈 ROM 摘窗后，
取词中第二根手指会直接点到下层 App。

修法：`WindowAttachment.rebind` 先丢弃旧记账（`live` 减一、钳到 0）再 `add`；**不调**
`sink.remove`（对已消失的窗口 `removeView` 只会抛异常，还会让 `detachFailures` 涨、
`live` 计数不减，重挂后诊断显示"挂着两份"）。新增 `rebindCount()` 供诊断观察。

### 2.4 快速工具面板：收起动画期内重开必然失败

`isShowing` 的定义是"窗口存在且 `visible == true`"，而 `dismiss()` 先置 `visible = false`、
延时一帧动画才真正拆窗。旧代码在这段窗口期落进 `if (isShowing)` 的第二个分支——该分支条件
恒真，`cleanup()` 是不可达死代码——接着去 `attach` 一个还挂着的窗口 → 被重复挂载拒绝 →
`show()` 返回 false → `ActionExecutor` 把动作判为失败。

修法：抽 `ohoShowAction(isShowing, hasAttachedView)` 三态（REUSE / RECLAIM / CREATE），
RECLAIM 先拆残留；延时清理改成持有 `Runnable` 句柄，`dismiss` 挂起、`show`/`cleanup` 取消。

### 2.5 贴边卡自动收起定时器永久空转

Runnable 在"正被按住"时把自己重新 `post` 一次，但重排前先执行了 `entry.autoCollapse = null`
—— 句柄丢失，`cancelAutoCollapse` 再也抓不到它；`interacting` 又只在 UP/CANCEL 复位，
卡片在按住期间被移除（淘汰 / 熄屏 / 撤回）后永久为 true，于是每 1.5s 唤醒主线程一次并强引用
`entry → View → Context`。

修法：`AutoCollapseGate`（发号器 + 当前有效号）取代"靠句柄取消"；`removeEntry` 复位
`interacting`。注意不能用"计数器加一"作废——作废后的值可能与已发 token 撞号，单测已钉住。

## 3. 两条门锁：从"永远通过"到会红

### 3.1 UI 模式门锁在 CI 里扫 0 个文件

CI 里这条 step 是无参数调用，而无参数走 `git status --porcelain`——干净检出恒为 0 文件，
于是每天打印"通过"。全树实扫当时有 **22 处存量命中**（`summary = ""` 1、`AnimatedContent` 5、
`remember(revision)` 1、`import Card` 15）。

修法：0 文件时打印"跳过"；新增 `--all`、`--baseline` / `--write-baseline`（`路径\t模式`，
路径统一正斜杠）；CI 改 `--all --baseline ... --strict`；`check-all` 同步（否则本地也是假绿）。

### 3.2 颜色门锁：95 条 WARN 里 81 条是规则误报

旧规则把 material3 的 `TextButton` / `Card` 当成"会换色的容器"，但它们下发的是 material3
自己的 `LocalContentColor`，颜色本来就对；容器归属又取"任意祖先"，于是 material3
`OutlinedButton` 套在 miuix `Button` 的 lambda 里也被算成 miuix 容器。

修法：分级改为 `HIGH > INHERITED > MEDIUM > WARN > LOW`，容器取最内层，material3 容器
（按钮族 / `Card` / `Surface` / Chip 族）单列 `INHERITED`。规则改对后真正要修的只有 **15 处**，
全部补显式 `color`；新增 `--max-warn N`，CI 以 `--max-warn 0` 接入。

教训写在 `docs/quality-gates.md`：**"输出太多所以先不接 CI"往往是规则写错了。**

## 4. 验收

```bash
.\gradlew.bat unitTests --offline            # 全量：:app(fullDebug) + 各库 debug 单测
python scripts/check-all.py                  # 11 条门锁
python -m unittest discover -s scripts/tests # 守卫自身单测 91 例
python scripts/normalize-eol.py --check <改过的文件>
```

结果（2026-12-14 实跑）：

| 验收项 | 结果 |
| :--- | :--- |
| `.\gradlew.bat unitTests --offline` | **BUILD SUCCESSFUL**（6m56s）：464 个测试套件 / **3,359 例** / 0 失败 0 错误 |
| `python scripts/check-all.py` | **11/11 全绿** |
| `python -m unittest discover -s scripts/tests` | **91/91**（新增颜色门锁 11 例） |
| `normalize-eol --check` | 所有改动文件均 LF |

> 注：`build/test-results` 里还留着 2026-11-24 的旧 XML（其中 113 条 failures 属历史运行），
> 统计本轮结果时按时间过滤，避免把旧账算到这次头上。

## 5. 未做（下一批候选）

1. **通知倒计时**：`docs/user-feedback-action-plan-2026-12-06.md` 批次 2 是唯一没落地的批次
   （`OngoingCountdownNotification` + 提醒倒计时 + 常亮倒计时），约 2 天。
2. **文档漂移守卫**：`docs/DEPENDENCY_AUDIT.md` 已把 Hilt 写成 2.60.1（实际 2.61）、
   compileSdk 37.1（实际 37.2）、模块清单少 9 个。
3. **发布链路对齐**：`.sh` 体积上限 40 MiB vs `.ps1` 35 MiB；tag 不校验 `versionName`；
   CHANGELOG 83 条只发了 24 条（`max_items_per_group` 截断且无日志）。
4. **`check-dialog-exit.py` 自身无单测**，且命中判定只看"上一行代码"（`when` / 隔一行的
   `Box(...) {` 会漏检）。
5. **真机验证**：`PickTouchGuard` 补挂、快速工具面板重开、贴边卡长按移除这三条建议在
   Oplus / MEIZU 上各走一次（本轮只做了单测与编译验证）。

## 6. 风险

| 风险 | 说明 | 回滚 |
| :--- | :--- | :--- |
| A1 隔离坏档 | 损坏历史被改名成 `.corrupt-<ts>`，UI 上表现为"历史清空"（但字节还在） | 单独 revert；或手工把 `.corrupt-*` 改回 `notification_history.json` |
| A3 重挂语义 | `rebind` 只允许同一份 view；换 view 仍拒绝 | 单独 revert |
| A5 代次闸门 | 若未来新增"重排但不 arm"的路径，可能出现"不收起" | 单独 revert；`AutoCollapseGate` 有 5 例单测 |
| A7 文字色 | 15 处显式 `color` 改变的是 token 来源，浅色主题下观感应一致 | 单独 revert（只影响文字色） |

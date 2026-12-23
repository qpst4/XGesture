# 贡献者致谢记录

本页记录已进入 `main`、但未以 GitHub merged PR 形式留下贡献者统计的外部贡献，供发版和后续协作查对。

> 发版时按 [`RELEASE.md`](../RELEASE.md) §1.1，把署名写在当版 `CHANGELOG.md` / `CHANGELOG.en.md` 的对应条目末尾，不另开设致谢分组；署名必须进入 GitHub Release 正文与 `update.json`。

## 待下一版发布致谢

| 贡献者 | 来源 | main 落地提交 | 发版处理 |
|---|---|---|---|
| [@fokgaho](https://github.com/fokgaho) | [PR #170](https://github.com/qpst4/XGesture/pull/170)、[PR #171](https://github.com/qpst4/XGesture/pull/171)（说明后关闭，未 merge） | `ff31882f5`、`b2a394350`、`6b3ddb750` | 下一版 `Fixed` 条目末尾写 `（感谢 @fokgaho）` / `(thanks @fokgaho)`；发布后关闭 [Issue #175](https://github.com/qpst4/XGesture/issues/175) |

### 贡献说明

- **PR #170**：指出组合动作保存时丢失「启动应用」的窗口形态，核心方案已按原思路落地到 `ff31882f5`，并补齐分身与旧数据回归测试；另在 `b2a394350` 修复了摇一摇每应用动作编码。
- **PR #171**：指出组合编辑器从子页返回时未保存步骤丢失；main 在 `6b3ddb750` 采用编辑器 Nav entry 级 ViewModel 改进落地，草稿随 entry 出栈自动清理，并补了单测。

### 发版检查

- [ ] 下一版 `CHANGELOG.md` 对应条目末尾包含 `（感谢 @fokgaho）`
- [ ] 下一版 `CHANGELOG.en.md` 对应条目末尾包含 `(thanks @fokgaho)`
- [ ] GitHub Release 正文与 `update.json` 的 `notes` / `notesEn` 包含署名
- [ ] 关闭 [Issue #175](https://github.com/qpst4/XGesture/issues/175) 并移除此待办记录

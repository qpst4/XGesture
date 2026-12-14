#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-dialog-exit.py` 的自己测试。

这条门锁此前是**空跑**的：`dialog-exit-baseline.txt` 是 0 行，规则又只回看"上一行代码"、
只认 `if (` 与 `.let {`。于是 `when`、`AnimatedVisibility`、以及 `if` 里隔一层 `Box` 的写法
全都漏检，而它照样每天打印 `[ok]`。这里把三种漏检钉成用例（修之前它们必须是红的），
再补上不该误报的几种（`show = 变量`、顶层调用、无条件的 Card 包裹）。
"""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-dialog-exit.py"
_spec = importlib.util.spec_from_file_location("check_dialog_exit", SCRIPT)
dialog_exit = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(dialog_exit)


class DialogExitRuleTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)

    def hits(self, source: str) -> list[tuple[int, str]]:
        path = Path(self.dir.name) / "Sample.kt"
        path.write_text(source, encoding="utf-8")
        return dialog_exit.find_hits(path)

    # ---- 应当命中 ----

    def test_dialog_inside_if_is_hit(self):
        hits = self.hits(
            "if (visible) {\n"
            "    MiuixConfirmDialog(show = true)\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    def test_dialog_inside_safe_call_let_is_hit(self):
        hits = self.hits(
            "pending?.let { item ->\n"
            "    MiuixConfirmDialog(message = item)\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    def test_dialog_inside_when_is_hit(self):
        # 旧规则漏检：上一行是 `when (state) {`，不匹配 if/let。
        hits = self.hits(
            "when (state) {\n"
            "    is UiState.Confirm -> MiuixConfirmDialog(show = true)\n"
            "    else -> Unit\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    def test_dialog_inside_animated_visibility_is_hit(self):
        hits = self.hits(
            "AnimatedVisibility(visible = expanded) {\n"
            "    MiuixFormDialog(show = true)\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    def test_dialog_inside_if_with_intervening_wrapper_is_hit(self):
        # 旧规则漏检：上一行是 `Box(...) {`，条件在两层之上。
        hits = self.hits(
            "if (hasData) {\n"
            "    Box(Modifier.fillMaxSize()) {\n"
            "        MiuixConfirmDialog(show = true)\n"
            "    }\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    def test_dialog_inside_else_branch_is_hit(self):
        hits = self.hits(
            "if (enabled) {\n"
            "    Unit\n"
            "} else {\n"
            "    MiuixConfirmDialog(show = true)\n"
            "}\n"
        )
        self.assertEqual(1, len(hits))

    # ---- 不应命中 ----

    def test_show_variable_means_visibility_is_driven_by_show(self):
        hits = self.hits(
            "if (visible) {\n"
            "    Box {\n"
            "        MiuixConfirmDialog(show = dialogState)\n"
            "    }\n"
            "}\n"
        )
        self.assertEqual([], hits)

    def test_top_level_dialog_is_not_hit(self):
        self.assertEqual([], self.hits("MiuixConfirmDialog(show = true)\n"))

    def test_dialog_in_plain_container_is_not_hit(self):
        hits = self.hits(
            "Card {\n"
            "    MiuixConfirmDialog(show = true)\n"
            "}\n"
        )
        self.assertEqual([], hits)

    def test_string_literal_braces_do_not_confuse_ancestors(self):
        # 字符串模板里的花括号若参与配对，会把 `if` 认错或漏掉。
        hits = self.hits(
            'if (visible) {\n'
            '    Text("${count} 项")\n'
            '    MiuixConfirmDialog(show = true)\n'
            '}\n'
        )
        self.assertEqual(1, len(hits))


class ConditionalHeadTest(unittest.TestCase):
    def test_conditional_heads(self):
        for head in (
            "if (x) {",
            "else {",
            "when (x) {",
            "pending?.let { item ->",
            "state.let {",
            "AnimatedVisibility(v) {",
            "AnimatedContent(targetState) {",
        ):
            self.assertTrue(dialog_exit.is_conditional_head(head), head)

    def test_non_conditional_heads(self):
        for head in ("Box(Modifier) {", "Card {", "LazyColumn {", "private fun Foo() {"):
            self.assertFalse(dialog_exit.is_conditional_head(head), head)


class BaselineTest(unittest.TestCase):
    """基线只许变短，且每条都要对得上真实文件与符号。

    这条门锁此前是空跑（基线 0 行）。现在登记了 9 条历史遗留（10 处调用），
    每条都要能定位到仍在的调用——文件改名/组件删除后基线不跟着改，就会变成新的假绿。
    """

    BASELINE = Path(__file__).resolve().parents[1] / "dialog-exit-baseline.txt"
    REPO = Path(__file__).resolve().parents[2]

    def entries(self) -> list[str]:
        return [
            line.strip()
            for line in self.BASELINE.read_text(encoding="utf-8").splitlines()
            if line.strip() and not line.startswith("#")
        ]

    def test_baseline_only_shrinks(self):
        entries = self.entries()
        self.assertLessEqual(len(entries), 9, "基线只许变短：修掉一处就重跑 --update")
        self.assertEqual(len(entries), len(set(entries)), "基线里不该有重复项")

    def test_every_entry_points_at_an_existing_symbol(self):
        for entry in self.entries():
            path, _, symbol = entry.partition("::")
            target = self.REPO / path
            self.assertTrue(target.is_file(), f"基线里的文件已不存在：{path}")
            self.assertIn(symbol, target.read_text(encoding="utf-8"), f"{path} 里找不到 {symbol}")


if __name__ == "__main__":
    unittest.main()

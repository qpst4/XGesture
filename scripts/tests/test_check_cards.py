#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-cards.py` 的自己测试。

卡片守卫的误判两个方向都痛：
- 漏判 → 业务页又出现裸 `Card(`（AGENTS 5.1 事故：手拼 Card 破坏 Lazy 虚拟化）；
- 误判 → `CardSegment` / material3 `Card` / 注释里的 import 被当成违规，CI 红得莫名其妙。

测试文件建在仓库根下的临时目录里：`check_file()` 需要 `path.relative_to(ROOT_DIR)`
才能算出报告用的相对路径，放到系统临时目录会直接抛异常。
"""

from __future__ import annotations

import importlib.util
import shutil
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-cards.py"
_spec = importlib.util.spec_from_file_location("check_cards", SCRIPT)
check_cards = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check_cards)


class CheckFileTest(unittest.TestCase):
    def setUp(self):
        self._tmp = Path(tempfile.mkdtemp(prefix=".tmp-guard-cards-", dir=check_cards.ROOT_DIR))
        self.addCleanup(shutil.rmtree, self._tmp, True)

    def write(self, name: str, text: str) -> Path:
        path = self._tmp / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path

    def test_miuix_card_import_is_rejected(self):
        path = self.write("Screen.kt", "import top.yukonga.miuix.kmp.basic.Card\n")
        errors = check_cards.check_file(path)
        self.assertEqual(1, len(errors))
        self.assertIn("违规导入", errors[0])
        self.assertIn("AGENTS.md", errors[0])

    def test_explicit_fully_qualified_call_is_rejected(self):
        # 尾巴 lambda 写法（`Card { }`）也算调用：只匹配 `Card(` 会漏掉最常见的 Compose 写法。
        for call in ("top.yukonga.miuix.kmp.basic.Card()", "top.yukonga.miuix.kmp.basic.Card { }"):
            path = self.write("Screen.kt", f"val c = {call}\n")
            errors = check_cards.check_file(path)
            self.assertEqual(1, len(errors), call)
            self.assertIn("违规直接构造", errors[0])

    def test_miuix_import_plus_bare_call_is_rejected(self):
        path = self.write(
            "Screen.kt",
            "import top.yukonga.miuix.kmp.basic.Card\n\nval c = Card { }\n",
        )
        errors = check_cards.check_file(path)
        self.assertEqual(2, len(errors))

    def test_card_segment_is_allowed(self):
        path = self.write("Screen.kt", "val c = CardSegment(isFirst = true, isLast = true) { }\n")
        self.assertEqual([], check_cards.check_file(path))

    def test_commented_import_is_ignored(self):
        path = self.write("Screen.kt", "// import top.yukonga.miuix.kmp.basic.Card\n")
        self.assertEqual([], check_cards.check_file(path))

    def test_material3_card_call_is_allowed(self):
        path = self.write(
            "Screen.kt",
            "import androidx.compose.material3.Card\n\nval c = Card { }\n",
        )
        self.assertEqual([], check_cards.check_file(path))

    def test_ambiguous_import_pair_does_not_flag_the_call(self):
        # 同时导入了两种 Card：`Card(` 无法判定归属，脚本按设计不报调用（只报 miuix import）。
        path = self.write(
            "Screen.kt",
            "import top.yukonga.miuix.kmp.basic.Card\n"
            "import androidx.compose.material3.Card\n\nval c = Card { }\n",
        )
        errors = check_cards.check_file(path)
        self.assertEqual(1, len(errors))
        self.assertIn("违规导入", errors[0])

    def test_whitelisted_infra_file_is_skipped(self):
        path = self.write("GroupedCardItems.kt", "val c = Card { }\n")
        rel = path.relative_to(check_cards.ROOT_DIR).as_posix()
        original = check_cards.INFRA_WHITELIST
        check_cards.INFRA_WHITELIST = set(original) | {rel}
        try:
            self.assertEqual([], check_cards.check_file(path))
        finally:
            check_cards.INFRA_WHITELIST = original


if __name__ == "__main__":
    unittest.main()

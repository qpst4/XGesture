#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-backup-coverage.py` 的名字解析。

备份守卫的整条链路都建在 `resolve()` 上：`getSharedPreferences(PREFS_NAME, …)` 里的
`PREFS_NAME` 必须被解析成真实文件名，守卫才可能对上登记表。解析失败不是崩溃，而是
**静默跳过**（记进 `unresolved` 计数），结果就是「新存储没登记也没人发现」——
2026-12 那三个漏登记的 prefs 就是这么出去的。

所以这里钉住三条规则：
1. 字符串字面量直接取；
2. 同文件 const 优先于全局同名 const；
3. 全局同名 const 有多个不同值 → 无法判定，返回 None（宁可计入 unresolved，也不猜）。
"""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-backup-coverage.py"
_spec = importlib.util.spec_from_file_location("check_backup_coverage", SCRIPT)
backup = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(backup)

FILE_A = Path("app/src/main/java/com/slideindex/app/A.kt")
FILE_B = Path("app/src/main/java/com/slideindex/app/B.kt")


class ResolveTest(unittest.TestCase):
    def test_string_literal(self):
        self.assertEqual("my_prefs", backup.resolve('"my_prefs"', FILE_A, {}, {}))

    def test_local_const_wins(self):
        per_file = {FILE_A: {"PREFS_NAME": "local_prefs"}}
        global_values = {"PREFS_NAME": {"local_prefs", "other_prefs"}}
        self.assertEqual("local_prefs", backup.resolve("PREFS_NAME", FILE_A, per_file, global_values))

    def test_unique_global_const(self):
        global_values = {"PREFS_NAME": {"shared_prefs"}}
        self.assertEqual("shared_prefs", backup.resolve("PREFS_NAME", FILE_A, {}, global_values))

    def test_ambiguous_global_const_is_unresolved(self):
        global_values = {"PREFS_NAME": {"first", "second"}}
        self.assertIsNone(backup.resolve("PREFS_NAME", FILE_A, {}, global_values))

    def test_qualified_const_uses_last_segment(self):
        per_file = {FILE_A: {"PREFS_NAME": "qualified_prefs"}}
        self.assertEqual(
            "qualified_prefs",
            backup.resolve("PrefsConstants.PREFS_NAME", FILE_A, per_file, {}),
        )

    def test_unknown_identifier_is_unresolved(self):
        self.assertIsNone(backup.resolve("NOPE", FILE_A, {}, {}))


class CollectConstsTest(unittest.TestCase):
    def test_per_file_and_global_views(self):
        sources = {
            FILE_A: 'private const val PREFS_NAME = "a_prefs"\nconst val DB_NAME: String = "a.db"\n',
            FILE_B: 'const val BACKUP_DIR = "clipboard"\n',
        }
        per_file, global_values = backup.collect_consts(sources)
        self.assertEqual("a_prefs", per_file[FILE_A]["PREFS_NAME"])
        self.assertEqual("a.db", per_file[FILE_A]["DB_NAME"])
        self.assertEqual("clipboard", per_file[FILE_B]["BACKUP_DIR"])
        self.assertEqual({"a_prefs"}, global_values["PREFS_NAME"])
        self.assertEqual({"a.db"}, global_values["DB_NAME"])

    def test_same_const_name_in_two_modules_keeps_both_values(self):
        sources = {
            FILE_A: 'const val PREFS_NAME = "one"\n',
            FILE_B: 'const val PREFS_NAME = "two"\n',
        }
        _, global_values = backup.collect_consts(sources)
        self.assertEqual({"one", "two"}, global_values["PREFS_NAME"])
        # 各自文件里仍然解析得到自己的值。
        per_file, global_values = backup.collect_consts(sources)
        self.assertEqual("one", backup.resolve("PREFS_NAME", FILE_A, per_file, global_values))
        self.assertEqual("two", backup.resolve("PREFS_NAME", FILE_B, per_file, global_values))


if __name__ == "__main__":
    unittest.main()

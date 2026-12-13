#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-hardcoded-strings.py` 的自己测试。

这条守卫有三个容易写错的豁免：
- `// i18n-ignore` 必须从**原始行**读（清理注释时会把标记一起删掉）；
- `// i18n-ignore-file` 只看前 5 行；
- 字符串里的 `//`（URL）不是行注释。

任何一条写反，结果都是"该红的没红"或"合法的数据词表把 CI 卡红"。
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-hardcoded-strings.py"
_spec = importlib.util.spec_from_file_location("check_hardcoded_strings", SCRIPT)
check_hardcoded = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check_hardcoded)


class CollectHitsTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.root = Path(self._tmp.name)

    def write(self, text: str, name: str = "Foo.kt") -> Path:
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path

    def test_finds_cjk_literal(self):
        path = self.write('val title = "设置"\n')
        self.assertEqual(
            [(1, '"设置"', 'val title = "设置"')],
            check_hardcoded.collect_hits(path),
        )

    def test_line_ignore_marker_exempts_that_line(self):
        path = self.write('val keyword = "验证码" // i18n-ignore\n')
        self.assertEqual([], check_hardcoded.collect_hits(path))

    def test_file_ignore_marker_in_first_five_lines(self):
        path = self.write('// i18n-ignore-file\nval a = "中文"\n')
        self.assertEqual([], check_hardcoded.collect_hits(path))

    def test_file_ignore_marker_after_five_lines_is_too_late(self):
        path = self.write("\n" * 5 + "// i18n-ignore-file\nval a = \"中文\"\n")
        self.assertEqual(1, len(check_hardcoded.collect_hits(path)))

    def test_log_calls_are_never_ui_text(self):
        path = self.write('Log.d("TAG", "中文日志")\n')
        self.assertEqual([], check_hardcoded.collect_hits(path))

    def test_block_comment_is_blanked(self):
        path = self.write('/* "中文" */\nval a = "english"\n')
        self.assertEqual([], check_hardcoded.collect_hits(path))

    def test_double_slash_inside_string_is_not_a_comment(self):
        line = 'val u = "https://例子.com"'
        self.assertEqual(line, check_hardcoded.strip_line_comment(line))
        path = self.write(line + "\n")
        hits = check_hardcoded.collect_hits(path)
        self.assertEqual(1, len(hits))
        self.assertIn("例子", hits[0][1])

    def test_escaped_quote_inside_literal(self):
        path = self.write('val a = "他说\\"你好\\""\n')
        self.assertEqual(1, len(check_hardcoded.collect_hits(path)))

    def test_test_sources_are_not_shipped_text(self):
        self.assertTrue(check_hardcoded.is_test_source(Path("app/src/test/java/Foo.kt")))
        self.assertTrue(check_hardcoded.is_test_source(Path("app/src/androidTest/java/Foo.kt")))
        self.assertFalse(check_hardcoded.is_test_source(Path("app/src/main/java/Foo.kt")))


class BaselineTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.root = Path(self._tmp.name)
        self.kt = self.root / "app" / "src" / "main" / "java" / "Foo.kt"
        self.kt.parent.mkdir(parents=True, exist_ok=True)
        self.baseline = self.root / "baseline.txt"

    def hits(self) -> dict[Path, list[tuple[int, str, str]]]:
        return {self.kt: check_hardcoded.collect_hits(self.kt)}

    def write_kt(self, text: str) -> None:
        self.kt.write_text(text, encoding="utf-8")

    def write_baseline(self, *entries: str) -> None:
        self.baseline.write_text("\n".join(entries) + "\n", encoding="utf-8")

    def run_baseline(self) -> int:
        """`check_baseline` 的结论走 stdout/stderr，测试里收起来，免得输出像 CI 真的红了。"""
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            return check_hardcoded.check_baseline(self.root, self.hits(), str(self.baseline))

    def test_matching_baseline_passes(self):
        self.write_kt('val a = "中文"\n')
        self.write_baseline('app/src/main/java/Foo.kt\t"中文"')
        self.assertEqual(0, self.run_baseline())

    def test_new_literal_fails(self):
        self.write_kt('val a = "中文"\nval b = "中文2"\n')
        self.write_baseline('app/src/main/java/Foo.kt\t"中文"')
        self.assertEqual(1, self.run_baseline())

    def test_stale_baseline_entry_fails(self):
        self.write_kt('val a = "中文"\n')
        self.write_baseline(
            'app/src/main/java/Foo.kt\t"中文"',
            'app/src/main/java/Foo.kt\t"早就删了"',
        )
        self.assertEqual(1, self.run_baseline())

    def test_unreadable_baseline_is_an_error_not_a_pass(self):
        self.write_kt('val a = "中文"\n')
        missing = self.root / "nope.txt"
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = check_hardcoded.check_baseline(self.root, self.hits(), str(missing))
        self.assertEqual(2, code)


if __name__ == "__main__":
    unittest.main()

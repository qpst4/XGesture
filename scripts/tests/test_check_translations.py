#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-translations.py` 的自己测试。

为什么需要：这条守卫现在决定 CI 红绿，而它的规则里有三处反直觉的取舍——
位置参数（`%1$s`）与非位置写法（`%d`）并存、`%%` 是字面量、带索引的 `%1$tY` 算 `t`。
写错任意一处，要么漏掉真实崩溃，要么把合法译文报成错误。用标准库 unittest，
不引 pytest：CI 里 `python -m unittest discover -s scripts/tests` 一行就够。

跑法：
    python -m unittest discover -s scripts/tests -v
"""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-translations.py"
_spec = importlib.util.spec_from_file_location("check_translations", SCRIPT)
check_translations = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check_translations)


class PositionalSpecsTest(unittest.TestCase):
    def test_reads_index_and_conversion(self):
        self.assertEqual({1: {"s"}, 2: {"d"}}, check_translations.positional_specs("%1$s / %2$d"))

    def test_flags_width_and_precision(self):
        self.assertEqual({1: {"s"}}, check_translations.positional_specs("%1$-10s"))
        self.assertEqual({1: {"f"}}, check_translations.positional_specs("%1$.2f"))
        self.assertEqual({3: {"x"}}, check_translations.positional_specs("%3$08X"))

    def test_date_time_counts_as_t(self):
        self.assertEqual({1: {"t"}}, check_translations.positional_specs("%1$tY"))

    def test_same_index_with_two_types_is_kept(self):
        self.assertEqual({1: {"s", "d"}}, check_translations.positional_specs("%1$s %1$d"))

    def test_percent_literals_are_not_specs(self):
        for text in ("85% 的屏幕", "60% of the screen", "100%", "%"):
            self.assertEqual({}, check_translations.positional_specs(text), text)


class FormatMismatchTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.root = Path(self._tmp.name)

    def write(self, body: str, locale: str | None = None) -> None:
        res = self.root / "app" / "src" / "main" / "res"
        directory = res / ("values" if locale is None else f"values-{locale}")
        directory.mkdir(parents=True, exist_ok=True)
        (directory / "strings.xml").write_text(
            f"<resources>{body}</resources>", encoding="utf-8",
        )

    def check(self) -> list[str]:
        res = self.root / "app" / "src" / "main" / "res"
        return check_translations.format_mismatches(
            res / "values" / "strings.xml",
            res / "values-ja" / "strings.xml",
            self.root,
        )

    def test_matching_placeholders_pass(self):
        self.write('<string name="a">%1$s of %2$d</string>')
        self.write('<string name="a">%1$s / %2$d</string>', locale="ja")
        self.assertEqual([], self.check())

    def test_argument_order_is_free(self):
        self.write('<string name="a">%1$s then %2$s</string>')
        self.write('<string name="a">%2$s の後に %1$s</string>', locale="ja")
        self.assertEqual([], self.check())

    def test_dropped_placeholder_is_reported(self):
        self.write('<string name="a">%1$s of %2$d</string>')
        self.write('<string name="a">%1$s</string>', locale="ja")
        problems = self.check()
        self.assertEqual(1, len(problems))
        self.assertIn("drops format placeholder(s) %2$", problems[0])

    def test_added_placeholder_is_reported(self):
        self.write('<string name="a">%1$s</string>')
        self.write('<string name="a">%1$s / %2$s</string>', locale="ja")
        problems = self.check()
        self.assertEqual(1, len(problems))
        self.assertIn("MissingFormatArgumentException", problems[0])

    def test_conversion_change_is_reported(self):
        self.write('<string name="a">%1$s</string>')
        self.write('<string name="a">%1$d</string>', locale="ja")
        problems = self.check()
        self.assertEqual(1, len(problems))
        self.assertIn("changes type s -> d", problems[0])
        self.assertIn("IllegalFormatConversionException", problems[0])

    def test_legacy_non_positional_translation_is_accepted(self):
        # values-zh/plurals.xml 一直写 `%d`，单参数下与 `%1$d` 等价，不能报错。
        self.write('<string name="a">%1$d items</string>')
        self.write('<string name="a">%d 项</string>', locale="ja")
        self.assertEqual([], self.check())

    def test_translatable_false_is_skipped(self):
        self.write('<string name="a" translatable="false">%1$s</string>')
        self.write('<string name="a">anything</string>', locale="ja")
        self.assertEqual([], self.check())

    def test_percentage_literal_does_not_mask_a_dropped_arg(self):
        # 译文同时有字面百分号与位置参数时仍要逐项比对，不能被 "%%" 骗过去。
        self.write('<string name="a">%1$s of 100%%</string>')
        self.write('<string name="a">100%% の %1$s</string>', locale="ja")
        self.assertEqual([], self.check())

    def test_missing_name_is_left_to_check_module(self):
        self.write('<string name="a">%1$s</string><string name="b">%2$s</string>')
        self.write('<string name="a">%1$s</string>', locale="ja")
        self.assertEqual([], self.check())


class LocaleDirTest(unittest.TestCase):
    def test_locale_dirs(self):
        self.assertTrue(check_translations.is_locale_dir("values-ja"))
        self.assertTrue(check_translations.is_locale_dir("values-zh-rCN"))
        self.assertTrue(check_translations.is_locale_dir("values-b+zh+Hans"))
        self.assertFalse(check_translations.is_locale_dir("values-night"))
        self.assertFalse(check_translations.is_locale_dir("values"))
        self.assertFalse(check_translations.is_locale_dir("values-v31"))


class MojibakeTest(unittest.TestCase):
    """GBK 乱码启发式。三个真值案例都来自 `values/strings.xml` 的历史事故。"""

    def test_known_mangled_strings_are_flagged(self):
        for text in ("Toggle Wi鈥慒i", "group鈥檚 settings", "px 路 Dot"):
            self.assertTrue(check_translations.looks_like_gbk_mojibake(text), text)

    def test_legit_multilingual_defaults_are_not_flagged(self):
        # 这是"合法性守卫"：原生多语言串里含 GBK 编不出来的字符，不该进往返判定。
        for text in (
            "简体中文 · العربية · 한국어 · XGesture",
            "plain ascii text",
            "设置",
            "中文",
            "Wi\u2011Fi",  # 非断行连字符
        ):
            self.assertFalse(check_translations.looks_like_gbk_mojibake(text), text)

    def test_already_damaged_text_is_skipped(self):
        self.assertFalse(check_translations.looks_like_gbk_mojibake("already \ufffd damaged"))


class FindMojibakeTest(unittest.TestCase):
    def test_error_names_the_resource(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            values = root / "app" / "src" / "main" / "res" / "values"
            values.mkdir(parents=True)
            path = values / "strings.xml"
            path.write_text(
                '<resources><string name="wifi_toggle">Toggle Wi鈥慒i</string></resources>',
                encoding="utf-8",
            )
            errors = list(check_translations.find_mojibake(path, root, "app"))
            self.assertEqual(1, len(errors))
            self.assertIn("wifi_toggle", errors[0])


if __name__ == "__main__":
    unittest.main()

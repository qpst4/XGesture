#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/settings_search_index_source.py` 的抽取原语。

这个模块是「设置搜索索引」生成器的地基：它在 Compose 源码里做括号配对、找行组件、
从 `title =` 里解析字符串资源。它出错不会编译失败，只会让某些页面的行**静默消失**
（用户搜不到），所以每一层原语都值得钉住。
"""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import settings_search_index_source as src  # noqa: E402


class MaskTest(unittest.TestCase):
    def test_strings_and_comments_are_blanked_without_moving_lines(self):
        text = 'val a = "中文" // 注释\nval b = /* 块注释 */ 1\n'
        masked = src.mask(text)
        self.assertEqual(len(text), len(masked), "长度必须不变，否则行号会漂")
        self.assertEqual(text.count("\n"), masked.count("\n"))
        self.assertNotIn("中文", masked)
        self.assertNotIn("注释", masked)
        self.assertIn("val b =", masked)

    def test_triple_quoted_string(self):
        masked = src.mask('val a = """多行\n文本"""\nval b = 2\n')
        self.assertNotIn("多行", masked)
        self.assertNotIn("文本", masked)
        self.assertIn("val b = 2", masked)

    def test_escaped_quote_does_not_end_the_string_early(self):
        masked = src.mask('val a = "他说\\"你好\\"" + 1\n')
        self.assertNotIn("你好", masked)
        self.assertIn("+ 1", masked)


class BracketPairsTest(unittest.TestCase):
    def test_nested_parens_are_matched_both_ways(self):
        masked = "f(a, (b))"
        pairs = src.bracket_pairs(masked)
        self.assertEqual(8, pairs[1])
        self.assertEqual(1, pairs[8])
        self.assertEqual(7, pairs[5])
        self.assertEqual(5, pairs[7])

    def test_braces_and_brackets(self):
        pairs = src.bracket_pairs("{ [x] }")
        self.assertEqual(6, pairs[0])
        self.assertEqual(4, pairs[2])


class CallNameTest(unittest.TestCase):
    def test_plain_call(self):
        self.assertEqual("FooRow", src.call_name_before("FooRow(", 6))

    def test_qualified_call_returns_last_segment(self):
        call = "com.example.FooRow("
        self.assertEqual("FooRow", src.call_name_before(call, len(call) - 1))

    def test_trailing_lambda_uses_the_parenthesised_call(self):
        masked = "MiuixBottomSheet(a) {"
        pairs = src.bracket_pairs(masked)
        self.assertEqual("MiuixBottomSheet", src.call_name_before(masked, 20, pairs))

    def test_non_call_position_returns_none(self):
        self.assertIsNone(src.call_name_before(" = {", 2))


class EnclosingCallsTest(unittest.TestCase):
    def test_innermost_first(self):
        masked = "Column {\n  item { FooRow(R.string.a) }\n}"
        pairs = src.bracket_pairs(masked)
        position = masked.index("R.string.a")
        self.assertEqual(["FooRow", "item", "Column"], src.enclosing_calls(masked, pairs, position))


class StringResourceTest(unittest.TestCase):
    def test_plain_string_resource(self):
        expr = "stringResource(R.string.foo)"
        self.assertEqual("foo", src._string_resource_of(expr, expr))

    def test_string_resource_with_extra_args_is_a_format_string(self):
        expr = "stringResource(R.string.foo, count)"
        self.assertIsNone(src._string_resource_of(expr, expr))

    def test_plural_resource_is_rejected(self):
        expr = "pluralStringResource(R.plurals.foo, 1, 1)"
        self.assertIsNone(src._string_resource_of(expr, expr))

    def test_bare_resource_reference(self):
        expr = "R.string.bar"
        self.assertEqual("bar", src._string_resource_of(expr, expr))

    def test_dynamic_expression(self):
        expr = "kind.displayName()"
        self.assertIsNone(src._string_resource_of(expr, expr))


class ResolveTitleTest(unittest.TestCase):
    def test_named_argument(self):
        expr = "title = stringResource(R.string.a)"
        self.assertEqual("a", src.resolve_title(expr, expr, {}))

    def test_alias_via_file_local_val(self):
        expr = "title = myTitle"
        self.assertEqual("b", src.resolve_title(expr, expr, {"myTitle": "b"}))

    def test_dynamic_title_is_none(self):
        expr = "title = kind.displayName()"
        self.assertIsNone(src.resolve_title(expr, expr, {}))


class RowComponentTest(unittest.TestCase):
    def test_conventional_names(self):
        self.assertTrue(src.is_row_component("SettingSwitchRow"))
        self.assertTrue(src.is_row_component("MyPreference"))
        self.assertTrue(src.is_row_component("BasicComponent"))

    def test_denied_containers(self):
        self.assertFalse(src.is_row_component("FlowRow"))
        self.assertFalse(src.is_row_component("TabRow"))

    def test_non_row_components(self):
        self.assertFalse(src.is_row_component("CardSegment"))
        self.assertFalse(src.is_row_component("SettingsLazyItems"))


class TopLevelArgsTest(unittest.TestCase):
    def test_splits_only_on_top_level_commas(self):
        masked = "F(a, g(b, c), d)"
        pairs = src.bracket_pairs(masked)
        spans = src.top_level_arg_spans(masked, pairs, 1)
        args = [masked[start:end].strip() for start, end in spans]
        self.assertEqual(["a", "g(b, c)", "d"], args)


if __name__ == "__main__":
    unittest.main()

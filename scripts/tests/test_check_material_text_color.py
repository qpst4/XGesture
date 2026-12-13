#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-material-text-color.py` 的自己测试。

这条守卫最容易写错的是「容器归属」：

- material3 自己的容器（`TextButton` / `Card` / `OutlineButton` / `Surface` / Chip 族）
  已经下发了 material3 的 `LocalContentColor`，颜色是对的，算成 WARN 就是误报
  （2026-12 审计：95 条 WARN 里 81 条属于这一类，规则不改就永远清不到可接 CI 的阈值）；
- 嵌套容器必须取**最内层**：`Button(...) { OutlinedButton { Text(...) } }` 里决定颜色的是
  离 Text 最近的容器；
- `MEDIUM`（样式是 miuix、颜色取 material3）不能排在 WARN 之后被降级。
"""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-material-text-color.py"
_spec = importlib.util.spec_from_file_location("check_material_text_color", SCRIPT)
color_check = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(color_check)

M3_IMPORT = "import androidx.compose.material3.Text\n"


def levels(text: str) -> list[str]:
    """把源码片段里每个未传 color 的 material3 Text 分级列出来。"""
    match = color_check.M3_TEXT_IMPORT.search(text)
    if match is None:
        return []
    name = match.group(1) or "Text"
    high, warn, inherited = color_check.build_containers(text)
    found: list[str] = []
    for start, end in color_check.find_call_spans(text, name):
        span = text[start:end + 1]
        if color_check.has_color_arg(span):
            continue
        found.append(color_check.classify(start, span, high, warn, inherited))
    return found


class ContainerClassificationTest(unittest.TestCase):
    def test_material3_container_is_inherited_not_warn(self):
        text = M3_IMPORT + "TextButton(onClick = {}) { Text(\"ok\") }\n"
        self.assertEqual(["INHERITED"], levels(text))

    def test_material3_surface_is_inherited(self):
        text = M3_IMPORT + "Surface(color = X) { Text(\"ok\") }\n"
        self.assertEqual(["INHERITED"], levels(text))

    def test_miuix_card_segment_is_warn(self):
        text = M3_IMPORT + "CardSegment(isFirst = true) { Text(\"hi\") }\n"
        self.assertEqual(["WARN"], levels(text))

    def test_miuix_glass_button_is_high(self):
        text = M3_IMPORT + "GlassDialogButton(text = \"x\", onClick = {}) { Text(\"hi\") }\n"
        self.assertEqual(["HIGH"], levels(text))

    def test_explicit_color_produces_no_hit(self):
        text = M3_IMPORT + "CardSegment { Text(\"hi\", color = MiuixTheme.colorScheme.onSurfaceContainer) }\n"
        self.assertEqual([], levels(text))

    def test_no_container_is_low(self):
        text = M3_IMPORT + "Column { Text(\"body\") }\n"
        self.assertEqual(["LOW"], levels(text))


class NestingTest(unittest.TestCase):
    def test_innermost_material3_button_wins_over_outer_miuix_button(self):
        text = (
            M3_IMPORT
            + "import top.yukonga.miuix.kmp.basic.Button\n"
            + "Button(onClick = {}) {\n"
            + "    OutlinedButton(onClick = {}) {\n"
            + "        Text(\"label\")\n"
            + "    }\n"
            + "}\n"
        )
        self.assertEqual(["INHERITED"], levels(text))

    def test_inner_miuix_card_segment_wins_over_outer_inherited(self):
        text = (
            M3_IMPORT
            + "Card {\n"
            + "    CardSegment(isFirst = true) {\n"
            + "        Text(\"inner\")\n"
            + "    }\n"
            + "}\n"
        )
        self.assertEqual(["WARN"], levels(text))


class MediumOrderingTest(unittest.TestCase):
    def test_miuix_styles_inside_miuix_container_is_medium(self):
        text = (
            M3_IMPORT
            + "CardSegment {\n"
            + "    Text(\"hi\", style = MiuixTheme.textStyles.body2)\n"
            + "}\n"
        )
        self.assertEqual(["MEDIUM"], levels(text))

    def test_miuix_styles_inside_material3_container_stays_inherited(self):
        # 颜色由 material3 容器给，是对的；样式混用不算「静默错色」。
        text = (
            M3_IMPORT
            + "TextButton(onClick = {}) {\n"
            + "    Text(\"hi\", style = MiuixTheme.textStyles.body2)\n"
            + "}\n"
        )
        self.assertEqual(["INHERITED"], levels(text))


class BudgetTest(unittest.TestCase):
    def test_max_warn_parsing(self):
        self.assertEqual(0, color_check.max_warn_budget(["x.py", "--max-warn", "0"]))
        self.assertEqual(3, color_check.max_warn_budget(["--max-warn=3"]))
        self.assertIsNone(color_check.max_warn_budget(["x.py"]))
        self.assertIsNone(color_check.max_warn_budget(["--max-warn", "abc"]))


if __name__ == "__main__":
    unittest.main()

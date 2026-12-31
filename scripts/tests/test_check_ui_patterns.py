#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-ui-patterns.py` 的自己测试。

这条守卫最容易写错的是 `AnimatedContent` 的例外：AGENTS 5.4 禁的是「业务页面用
AnimatedContent 冒充页面导航」，overlay 面板内部的模式转场是合法用法。例外写反，
要么把浮层动效误报成违规，要么让业务页面漏网。
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-ui-patterns.py"
_spec = importlib.util.spec_from_file_location("check_ui_patterns", SCRIPT)
ui_patterns = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(ui_patterns)

ROOT = Path(__file__).resolve().parents[2]


class IsOverlayPathTest(unittest.TestCase):
    def test_overlay_paths(self):
        self.assertTrue(ui_patterns.is_overlay_path(Path("app/src/main/java/com/x/overlay/Foo.kt")))
        self.assertTrue(
            ui_patterns.is_overlay_path(
                Path("feature/overlay-panels/src/main/java/com/x/panel/Bar.kt")
            )
        )

    def test_business_page_paths(self):
        self.assertFalse(ui_patterns.is_overlay_path(Path("app/src/main/java/com/x/ui/Settings.kt")))
        self.assertFalse(ui_patterns.is_overlay_path(Path("feature/settings/src/main/java/X.kt")))


class MainTest(unittest.TestCase):
    def setUp(self):
        self.dir = ROOT / ".tmp" / "guard-ui-patterns"
        self.dir.mkdir(parents=True, exist_ok=True)
        self.addCleanup(self._cleanup)

    def _cleanup(self):
        for path in self.dir.rglob("*.kt"):
            path.unlink()

    def write(self, relative: str, text: str) -> Path:
        path = self.dir / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path

    def run_main(self, *args: str) -> tuple[int, str]:
        buffer = io.StringIO()
        argv = ui_patterns.sys.argv
        ui_patterns.sys.argv = ["check-ui-patterns.py", *args]
        try:
            with contextlib.redirect_stdout(buffer):
                code = ui_patterns.main()
        finally:
            ui_patterns.sys.argv = argv
        return code, buffer.getvalue()

    def test_business_page_animated_content_is_reported_in_strict_mode(self):
        path = self.write("ui/Screen.kt", "AnimatedContent(targetState = 1) { }\n")
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(1, code)
        self.assertIn("AnimatedContent", out)

    def test_marked_local_transition_is_exempt(self):
        path = self.write(
            "ui/Screen.kt",
            "// ui-patterns-ignore: local-transition — 标题切换，不改变路由\n"
            "AnimatedContent(targetState = 1) { }\n",
        )
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(0, code)
        self.assertIn("通过", out)

    def test_inline_local_transition_marker_is_exempt(self):
        path = self.write(
            "ui/Screen.kt",
            "AnimatedContent(targetState = 1) { } // ui-patterns-ignore: local-transition\n",
        )
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(0, code)
        self.assertIn("通过", out)

    def test_marker_only_exempts_the_following_call(self):
        path = self.write(
            "ui/Screen.kt",
            "// ui-patterns-ignore: local-transition — 第一处是页内标题切换\n"
            "AnimatedContent(targetState = \"title\") { }\n"
            "AnimatedContent(targetState = \"page\") { }\n",
        )
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(1, code)
        self.assertIn("新增命中 1 处", out)

    def test_animated_content_import_alone_is_not_reported(self):
        path = self.write(
            "ui/Screen.kt",
            "import androidx.compose.animation.AnimatedContent\n",
        )
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(0, code)
        self.assertIn("通过", out)

    def test_overlay_animated_content_is_exempt(self):
        path = self.write("overlay/Panel.kt", "AnimatedContent(targetState = 1) { }\n")
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(0, code)
        self.assertIn("通过", out)

    def test_reports_without_strict_still_exits_zero(self):
        path = self.write("ui/EmptySummary.kt", 'summary = ""\n')
        code, out = self.run_main(str(path))
        self.assertEqual(0, code)
        self.assertIn("summary", out)

    def test_clean_file_passes(self):
        path = self.write("ui/Clean.kt", "SettingNavigationRow(title = t, subtitle = s)\n")
        code, out = self.run_main(str(path), "--strict")
        self.assertEqual(0, code)
        self.assertIn("通过", out)


if __name__ == "__main__":
    unittest.main()

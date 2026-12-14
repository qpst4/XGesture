#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""发布链路对齐的三条约束（2026-12）。

起因：同一个 lite APK 在 CI 与本地会得到相反结论，因为两个校验脚本各自写死了上限
（.sh 40 MiB / .ps1 35 MiB）。修法不是"把数字改成一样"，而是**只留一个来源**；
因此这里既检查 env 文件本身，也检查脚本里不许再出现写死的阈值。
另外两件：tag 必须等于 `v{versionName}`；更新说明被截断必须留日志。
"""

from __future__ import annotations

import contextlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LIMITS = ROOT / "scripts" / "release-limits.env"
SH_SCRIPT = ROOT / "scripts" / "verify-release-apk.sh"
PS1_SCRIPT = ROOT / "scripts" / "verify-release-apk.ps1"
RELEASE_YML = ROOT / ".github" / "workflows" / "release.yml"
MANIFEST = ROOT / "scripts" / "update-release-manifest.py"

_spec = importlib.util.spec_from_file_location("update_release_manifest", MANIFEST)
manifest = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(manifest)


def load_limits() -> dict[str, int]:
    limits: dict[str, int] = {}
    for line in LIMITS.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or "=" not in stripped:
            continue
        key, _, value = stripped.partition("=")
        limits[key.strip()] = int(value.strip())
    return limits


class LimitsFileTest(unittest.TestCase):
    def test_limits_file_declares_both_thresholds(self):
        limits = load_limits()
        self.assertIn("LITE_MAX_APK_BYTES", limits)
        self.assertIn("FULL_MIN_APK_BYTES", limits)

    def test_lite_ceiling_is_above_full_floor_and_sane(self):
        limits = load_limits()
        lite = limits["LITE_MAX_APK_BYTES"]
        self.assertGreater(lite, limits["FULL_MIN_APK_BYTES"])
        # 40 MiB 上下：写到 4 MB 或 40 GB 都说明单位/位数写错了。
        self.assertGreater(lite, 30 * 1024 * 1024)
        self.assertLess(lite, 80 * 1024 * 1024)


class SingleSourceTest(unittest.TestCase):
    def test_both_scripts_read_the_limits_file(self):
        self.assertIn("release-limits.env", SH_SCRIPT.read_text(encoding="utf-8"))
        self.assertIn("release-limits.env", PS1_SCRIPT.read_text(encoding="utf-8"))

    def test_scripts_no_longer_hardcode_thresholds(self):
        # 这两个数字是修之前各自的写死值：再出现说明有人把"唯一来源"改回去了。
        for path in (SH_SCRIPT, PS1_SCRIPT):
            text = path.read_text(encoding="utf-8")
            self.assertNotIn("36700160", text, f"{path.name} 又写死了 35 MiB 阈值")
            self.assertNotIn("41943040", text, f"{path.name} 又写死了 40 MiB 阈值")

    def test_sh_uses_env_values_from_the_file(self):
        text = SH_SCRIPT.read_text(encoding="utf-8")
        self.assertIn("$LITE_MAX_APK_BYTES", text)
        self.assertIn("$FULL_MIN_APK_BYTES", text)


class WorkflowTest(unittest.TestCase):
    def test_release_checks_tag_against_version_name(self):
        text = RELEASE_YML.read_text(encoding="utf-8")
        self.assertIn("--tag=${{ github.ref_name }}", text)

    def test_release_raises_notes_budget_to_20(self):
        text = RELEASE_YML.read_text(encoding="utf-8")
        self.assertIn("--max-items-per-group 20", text)


class NotesTruncationTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.changelog = Path(self.dir.name) / "CHANGELOG.md"
        self.changelog.write_text(
            "## [1.2.3]\n\n### added\n\n"
            + "".join(f"- 条目 {i}\n" for i in range(1, 6)),
            encoding="utf-8",
        )

    def notes(self, max_items: int) -> tuple[str, str]:
        stderr = io.StringIO()
        with contextlib.redirect_stderr(stderr):
            notes = manifest.get_changelog_bullet_notes(
                version="1.2.3",
                changelog_path=self.changelog,
                max_items_per_group=max_items,
            )
        return notes, stderr.getvalue()

    def test_truncation_keeps_budget_and_logs_what_was_dropped(self):
        notes, stderr = self.notes(2)
        self.assertEqual(2, notes.count("\n- "))
        self.assertIn("更新说明被截断", stderr)
        self.assertIn("保留 2 / 丢弃 3", stderr)

    def test_no_truncation_log_when_budget_is_enough(self):
        notes, stderr = self.notes(0)
        self.assertEqual(5, notes.count("\n- "))
        self.assertNotIn("更新说明被截断", stderr)


if __name__ == "__main__":
    unittest.main()

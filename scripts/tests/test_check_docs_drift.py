#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-docs-drift.py` 的自己测试。

这条门锁的价值全在"解析对不对"：文档是人写的表格与清单，解析器一旦把
`compileSdkMinor` 漏掉、或把 `- \\`:core:x\\`` 认成普通叙述，就会变成"永远一致"的假门锁
（和 2026-12 那条扫 0 个文件的 UI 门锁同一类错误）。所以这里逐条钉住解析原语与比对逻辑。
"""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-docs-drift.py"
_spec = importlib.util.spec_from_file_location("check_docs_drift", SCRIPT)
docs_drift = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(docs_drift)

DOC_SAMPLE = """# 审计

| 组件 | 当前 | 说明 |
|------|------|------|
| Gradle Wrapper | 9.7.1 | wrapper |
| AGP | 9.4.1 | toml |
| Kotlin | 2.4.20 | toml |
| KSP | 2.3.12 | toml |
| Hilt | 2.60.1 | toml |
| compileSdk / targetSdk | 37.1 / 37 | app |
| minSdk | 31 | toml |

## 模块

- `:app`
- `:core:common`

未 include 但存在目录：`baselineprofile`、`macrobenchmark`
"""

TOML_SAMPLE = """[versions]
agp = "9.4.1"
kotlin = "2.4.20"
ksp = "2.3.12"
hilt = "2.61"
minSdk = "31"

[libraries]
compose-ui = { group = "androidx.compose.ui", name = "ui" }
"""

APP_BUILD_SAMPLE = """android {
    compileSdk = 37

    compileSdkMinor = 2

    defaultConfig {
        targetSdk = 37
    }
}
"""


class ParseTest(unittest.TestCase):
    def test_versions_only_reads_versions_block(self):
        versions = docs_drift.parse_versions_toml(TOML_SAMPLE)
        self.assertEqual("2.61", versions["hilt"])
        self.assertNotIn("compose-ui", versions)

    def test_app_sdk_reads_minor(self):
        sdk = docs_drift.parse_app_sdk(APP_BUILD_SAMPLE)
        self.assertEqual({"compileSdk": "37", "compileSdkMinor": "2", "targetSdk": "37"}, sdk)

    def test_wrapper_version(self):
        text = "distributionUrl=https\\://services.gradle.org/distributions/gradle-9.7.1-bin.zip"
        self.assertEqual("9.7.1", docs_drift.parse_wrapper_version(text))

    def test_includes(self):
        text = 'include(":app")\ninclude(":core:common")\n'
        self.assertEqual([":app", ":core:common"], docs_drift.parse_includes(text))

    def test_parse_doc_extracts_table_and_modules(self):
        doc = docs_drift.parse_doc(DOC_SAMPLE)
        self.assertEqual("2.60.1", doc["hilt"])
        self.assertEqual("37.1", doc["compileSdk"])
        self.assertEqual("37", doc["targetSdk"])
        self.assertEqual("9.7.1", doc["wrapper"])
        self.assertEqual([":app", ":core:common"], doc["modules"])
        self.assertEqual(["baselineprofile", "macrobenchmark"], doc["notIncluded"])

    def test_parse_doc_without_table_returns_empty_keys(self):
        doc = docs_drift.parse_doc("# 只有正文\n")
        self.assertNotIn("hilt", doc)


class CompareTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.root = Path(self.dir.name)
        (self.root / "baselineprofile").mkdir()
        self.actual = {
            "agp": "9.4.1",
            "kotlin": "2.4.20",
            "ksp": "2.3.12",
            "hilt": "2.61",
            "minSdk": "31",
            "compileSdk": "37.2",
            "targetSdk": "37",
            "wrapper": "9.7.1",
            "modules": [":app", ":core:common"],
        }

    def test_matching_doc_has_no_problems(self):
        doc = {
            "agp": "9.4.1",
            "kotlin": "2.4.20",
            "ksp": "2.3.12",
            "hilt": "2.61",
            "minSdk": "31",
            "compileSdk": "37.2",
            "targetSdk": "37",
            "wrapper": "9.7.1",
            "modules": [":app", ":core:common"],
        }
        self.assertEqual([], docs_drift.compare(doc, self.actual, root=self.root))

    def test_version_drift_is_reported_with_both_values(self):
        doc = dict(self.actual, hilt="2.60.1")
        problems = docs_drift.compare(doc, self.actual, root=self.root)
        self.assertTrue(any("Hilt" in p and "2.60.1" in p and "2.61" in p for p in problems))

    def test_missing_module_is_reported(self):
        doc = dict(self.actual, modules=[":app"])
        problems = docs_drift.compare(doc, self.actual, root=self.root)
        self.assertTrue(any("少了 1 个" in p and ":core:common" in p for p in problems))

    def test_extra_module_is_reported(self):
        doc = dict(self.actual, modules=[":app", ":core:common", ":core:gone"])
        problems = docs_drift.compare(doc, self.actual, root=self.root)
        self.assertTrue(any("多了 1 个" in p and ":core:gone" in p for p in problems))

    def test_not_included_claim_is_reported_when_actually_included(self):
        # settings 里确实 include 了 :baselineprofile，文档却还写着"未 include"。
        actual = dict(self.actual, modules=[":app", ":core:common", ":baselineprofile"])
        doc = dict(actual)
        doc["notIncluded"] = ["baselineprofile"]
        problems = docs_drift.compare(doc, actual, root=self.root)
        self.assertTrue(any("baselineprofile" in p and "已 include" in p for p in problems))

    def test_missing_directory_claim_is_reported(self):
        doc = dict(self.actual)
        doc["notIncluded"] = ["macrobenchmark"]
        problems = docs_drift.compare(doc, self.actual, root=self.root)
        self.assertTrue(any("macrobenchmark" in p and "没有这个目录" in p for p in problems))

    def test_missing_table_row_is_reported(self):
        doc = {"modules": [":app", ":core:common"]}
        problems = docs_drift.compare(doc, self.actual, root=self.root)
        self.assertTrue(any("找不到 AGP" in p for p in problems))


if __name__ == "__main__":
    unittest.main()

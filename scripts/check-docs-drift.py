#!/usr/bin/env python3
"""检查 `docs/DEPENDENCY_AUDIT.md` 是否已经和真实构建配置脱节。

为什么需要它（2026-12）：这份文档是**手写**的依赖审计，写着 Hilt 2.60.1 / compileSdk 37.1 /
"17 个模块"。实际已经是 Hilt 2.61、compileSdk 37.2、26 个 include。它恰好是"判断要不要升级、
有没有漏洞版本"的依据——文档写错，升级决策就建立在假数据上，而且**不会有任何编译错误**。

所以这里把文档里那些"抄自构建配置的数字"逐条对账：
    文档表格 → gradle/libs.versions.toml / app/build.gradle.kts / gradle-wrapper.properties
    文档模块清单 → settings.gradle.kts 的 include
不读网络、不跑 Gradle，纯文本解析（<1 秒），可以进 CI。

用法:
    python scripts/check-docs-drift.py

退出码：0 = 全部一致；1 = 有漂移（逐条打印"文档写 X、实际 Y"）。
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOC = ROOT / "docs" / "DEPENDENCY_AUDIT.md"
VERSIONS = ROOT / "gradle" / "libs.versions.toml"
APP_BUILD = ROOT / "app" / "build.gradle.kts"
SETTINGS = ROOT / "settings.gradle.kts"
WRAPPER = ROOT / "gradle" / "wrapper" / "gradle-wrapper.properties"


def _read(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def parse_versions_toml(text: str) -> dict[str, str]:
    """`[versions]` 段里的 key = "value"。"""
    versions: dict[str, str] = {}
    in_versions = False
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("["):
            in_versions = stripped == "[versions]"
            continue
        if not in_versions or "=" not in stripped:
            continue
        key, _, value = stripped.partition("=")
        versions[key.strip()] = value.strip().strip('"')
    return versions


def parse_app_sdk(text: str) -> dict[str, str]:
    """从 `android {}` 里取 compileSdk / compileSdkMinor / targetSdk（只认第一次出现）。"""
    found: dict[str, str] = {}
    for key in ("compileSdkMinor", "compileSdk", "targetSdk"):
        match = re.search(rf"^\s*{key}\s*=\s*(\d+)\s*$", text, re.M)
        if match:
            found[key] = match.group(1)
    return found


def parse_wrapper_version(text: str) -> str:
    match = re.search(r"gradle-([0-9][0-9.]*)-(?:bin|all)\.zip", text)
    return match.group(1) if match else ""


def parse_includes(text: str) -> list[str]:
    """settings.gradle.kts 里 include(":a:b") 的模块路径。"""
    return re.findall(r'include\("([:0-9A-Za-z_.\-]+)"\)', text)


def parse_doc(text: str) -> dict[str, object]:
    """把文档里"可以机器对账"的事实抽出来。

    只认表格行与固定小节，避免把叙述性文字当事实：
      | Hilt | 2.60.1 | ...            → 版本表
      | compileSdk / targetSdk | 37.1 / 37 | → SDK 行
      - `:core:common`                → 模块清单（§2）
      未 include 但存在目录：`a`、`b`  → 声称未 include 的目录
    """
    facts: dict[str, object] = {}

    def table_value(label: str) -> str:
        match = re.search(rf"^\|\s*{re.escape(label)}\s*\|\s*([^|]+?)\s*\|", text, re.M)
        return match.group(1).strip() if match else ""

    for label, key in (
        ("AGP", "agp"),
        ("Kotlin", "kotlin"),
        ("KSP", "ksp"),
        ("Hilt", "hilt"),
        ("minSdk", "minSdk"),
        ("Gradle Wrapper", "wrapper"),
    ):
        value = table_value(label)
        if value:
            facts[key] = value

    sdk_line = table_value("compileSdk / targetSdk")
    if sdk_line:
        parts = [p.strip() for p in sdk_line.split("/")]
        facts["compileSdk"] = parts[0]
        if len(parts) > 1:
            facts["targetSdk"] = parts[1]

    modules = re.findall(r"^-\s+`(:[0-9A-Za-z_.\-:]+)`\s*$", text, re.M)
    facts["modules"] = modules

    missing = re.search(r"未 include 但存在目录[：:]\s*(.+)", text)
    if missing:
        facts["notIncluded"] = re.findall(r"`([^`]+)`", missing.group(1))
    return facts


def actual_facts() -> dict[str, object]:
    versions = parse_versions_toml(_read(VERSIONS))
    sdk = parse_app_sdk(_read(APP_BUILD))
    compile_sdk = sdk.get("compileSdk", "")
    minor = sdk.get("compileSdkMinor", "")
    return {
        "agp": versions.get("agp", ""),
        "kotlin": versions.get("kotlin", ""),
        "ksp": versions.get("ksp", ""),
        "hilt": versions.get("hilt", ""),
        "minSdk": versions.get("minSdk", ""),
        # compileSdkMinor 存在时，AGP 的实际语义是 "37.2"。
        "compileSdk": f"{compile_sdk}.{minor}" if compile_sdk and minor else compile_sdk,
        "targetSdk": sdk.get("targetSdk", ""),
        "wrapper": parse_wrapper_version(_read(WRAPPER)),
        "modules": parse_includes(_read(SETTINGS)),
    }


def compare(doc: dict[str, object], actual: dict[str, object], root: Path = ROOT) -> list[str]:
    """返回漂移说明（空列表 = 一致）。"""
    problems: list[str] = []

    for key, label in (
        ("agp", "AGP"),
        ("kotlin", "Kotlin"),
        ("ksp", "KSP"),
        ("hilt", "Hilt"),
        ("minSdk", "minSdk"),
        ("compileSdk", "compileSdk"),
        ("targetSdk", "targetSdk"),
        ("wrapper", "Gradle Wrapper"),
    ):
        claimed = str(doc.get(key) or "").strip()
        real = str(actual.get(key) or "").strip()
        if not claimed:
            problems.append(f"文档里找不到 {label}（表格行缺失，或写法改了导致解析不到）")
            continue
        if claimed != real:
            problems.append(f"{label}：文档写 {claimed}，实际 {real}")

    doc_modules = [str(m) for m in doc.get("modules", [])]
    real_modules = [str(m) for m in actual.get("modules", [])]
    missing = [m for m in real_modules if m not in doc_modules]
    extra = [m for m in doc_modules if m not in real_modules]
    if missing:
        problems.append(f"模块清单少了 {len(missing)} 个：" + "、".join(missing))
    if extra:
        problems.append(f"模块清单多了 {len(extra)} 个（settings 里已不存在）：" + "、".join(extra))

    for name in doc.get("notIncluded", []) or []:
        if f":{name}" in real_modules:
            problems.append(f"文档把 `{name}` 写成「未 include」，但 settings.gradle.kts 已 include")
        elif not (root / str(name)).is_dir():
            problems.append(f"文档说存在目录 `{name}`，实际仓库里没有这个目录")
    return problems


def main() -> int:
    # 单测会把 sys.stdout 换成 StringIO（没有 reconfigure），不能无条件调用。
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if not DOC.is_file():
        print(f"[check-docs-drift] 找不到 {DOC}（被删了还是改名了？）")
        return 1
    problems = compare(parse_doc(_read(DOC)), actual_facts())
    if not problems:
        print("[check-docs-drift] docs/DEPENDENCY_AUDIT.md 与构建配置一致。")
        return 0
    print("[check-docs-drift] 文档已过期（编译不会报，但审计结论会错）：")
    for problem in problems:
        print(f"  - {problem}")
    print("\n修文档或修配置都行，但两者必须一致；改完重跑本脚本。")
    return 1


if __name__ == "__main__":
    raise SystemExit(main())

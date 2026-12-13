#!/usr/bin/env python3
"""UI 页面静态检查：只检查本次改动/指定文件，避免历史存量噪声。

用法:
    python scripts/check-ui-patterns.py [file.kt ...]

不传文件时检查 git 工作区中已修改和未跟踪的 .kt 文件。
默认只报告，退出码始终为 0；加 --strict 时有命中则退出 1。
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

PATTERNS = [
    ('summary = ""', "导航行/控制行 summary 为空"),
    ("AnimatedContent", "业务页面用 AnimatedContent 冒充页面导航"),
    ("remember(revision)", "列表只靠本地 revision 刷新"),
    # 精确匹配「import Card」这一行：CardDefaults / CardSegment 是允许的，不能被前缀误判。
    (r"import top\.yukonga\.miuix\.kmp\.basic\.Card\s*(?:as\s+\w+)?$", "业务页面直接 import Card"),
]

# 以 `import ` 开头的模式按正则匹配（精确到符号名），其余按字面量包含判断。
_REGEX_PATTERNS = {pattern for pattern, _ in PATTERNS if pattern.startswith("import ")}


def is_overlay_path(path: Path) -> bool:
    """overlay 窗/面板模块（app/overlay、feature/overlay-panels 等）不是业务页面。"""
    parts = {p.lower() for p in path.parts}
    return "overlay" in parts or "overlay-panels" in parts


def git_changed_kotlin() -> list[Path]:
    try:
        out = subprocess.check_output(
            ["git", "status", "--porcelain"], text=True, encoding="utf-8"
        )
    except Exception:
        return []
    files: list[Path] = []
    for line in out.splitlines():
        path = line[3:].strip().strip('"')
        if path.endswith(".kt"):
            files.append(Path(path))
    return files


def main() -> int:
    strict = "--strict" in sys.argv
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    files = [Path(a) for a in args] if args else git_changed_kotlin()
    hits: list[str] = []
    for path in files:
        if not path.is_file() or path.suffix != ".kt":
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        for pattern, reason in PATTERNS:
            # AGENTS 5.4 约束的是「业务页面用 AnimatedContent 冒充页面导航」；
            # overlay 面板内部的模式转场（如扩展面板选择器）不是页面导航，不在该规则范围内。
            if pattern == "AnimatedContent" and is_overlay_path(path):
                continue
            if pattern in _REGEX_PATTERNS:
                hit = re.search(pattern, text, re.MULTILINE) is not None
            else:
                hit = pattern in text
            if hit:
                hits.append(f"{path}: {reason}  <{pattern}>")
    if hits:
        print("UI 模式检查命中：")
        for hit in hits:
            print("  -", hit)
        print("\n请对照 AGENTS.md 第 5 节和 docs/ui-page-review-checklist.md。")
    else:
        print("UI 模式检查通过。")
    return 1 if (strict and hits) else 0


if __name__ == "__main__":
    raise SystemExit(main())

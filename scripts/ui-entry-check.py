#!/usr/bin/env python3
"""检查一个 UI 入口是否可达：定义点、调用点、状态写入点。

用法（仓库根目录执行）：
    python scripts/ui-entry-check.py LinkExtractsBottomSheet
    python scripts/ui-entry-check.py ExtractPatternAccordionItem
    python scripts/ui-entry-check.py LinkExtractsBottomSheet --state showExtractsSheet

判定：
- 有定义、无调用 → 疑似死代码；
- 给了 --state 但全仓库没有 `state = true` → 不可达（只有 false/dismiss 不算入口）。
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main" / "java"


def scan(pattern: str) -> list[tuple[Path, int, str]]:
    hits: list[tuple[Path, int, str]] = []
    for file in sorted(SRC.rglob("*.kt")):
        try:
            text = file.read_text(encoding="utf-8")
        except (OSError, UnicodeDecodeError):
            continue
        for index, line in enumerate(text.splitlines(), 1):
            if re.search(pattern, line):
                hits.append((file, index, line.strip()))
    return hits


def main() -> int:
    parser = argparse.ArgumentParser(description="UI 入口可达性检查")
    parser.add_argument("name", help="Composable / Sheet / Screen 名称")
    parser.add_argument("--state", default=None, help="配套状态变量名，例如 showExtractsSheet")
    args = parser.parse_args()

    def_pattern = rf"fun\s+{re.escape(args.name)}\s*\("
    call_pattern = rf"(?<!fun )(?<!\.)\b{re.escape(args.name)}\s*\("

    definitions = scan(def_pattern)
    calls = [hit for hit in scan(call_pattern) if not re.search(def_pattern, hit[2])]

    print(f"== {args.name} ==")
    print(f"定义：{len(definitions)} 处")
    for file, line, _ in definitions:
        print(f"  {file.relative_to(ROOT)}:{line}")

    if calls:
        print(f"调用：{len(calls)} 处（有调用点）")
    else:
        print("调用：0 处（疑似死代码）")
    for file, line, text in calls:
        print(f"  {file.relative_to(ROOT)}:{line}: {text[:100]}")

    exit_code = 0
    if args.state:
        writes = scan(rf"\b{re.escape(args.state)}\s*=\s*true\b")
        print(f"状态 {args.state} 置 true：{len(writes)} 处")
        for file, line, text in writes:
            print(f"  {file.relative_to(ROOT)}:{line}: {text[:100]}")
        if not writes:
            print("  → 没有任何写入点：该状态/入口不可达（只有 false/dismiss 不算入口）")
            exit_code = 2

    return exit_code


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""全仓返回导航审计。

1. 统计 navigateBackTo 总数与分布；
2. 以 `hiltEntry<AppNavKey.X> { ... }` 为块，抽 `ctx.navigate(AppNavKey.Y)` 建 X→Y 入口边；
3. 逐页检查它自己的 `onBack`/`onExit`：`navigateBack()`（pop）还是 `navigateBackTo(目标)`；
4. 多入口页面 + 写死返回目标不在父入口里 → 疑似“顶栏返回失效”。

用法：python scripts/back-nav-audit.py [--verbose]
"""

from __future__ import annotations

import argparse
import re
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODULES = ["app", "feature", "core"]

ENTRY_RE = re.compile(r"hiltEntry<AppNavKey\.(?P<src>\w+)>")
NAVIGATE_RE = re.compile(r"ctx\.navigate\(AppNavKey\.(?P<dst>\w+)")
BACK_TO_RE = re.compile(r"navigateBackTo\(AppNavKey\.(?P<target>\w+)")
OWN_BACK_RE = re.compile(r"(?:onBack|onExit)\s*=\s*\{")
POP_RE = re.compile(r"ctx\.navigateBack\(\)")


def kotlin_files() -> list[Path]:
    files: list[Path] = []
    for module in MODULES:
        base = ROOT / module
        if base.exists():
            files.extend(sorted(base.rglob("*.kt")))
    return files


def split_entries(text: str) -> list[tuple[str, str]]:
    matches = list(ENTRY_RE.finditer(text))
    blocks: list[tuple[str, str]] = []
    for index, match in enumerate(matches):
        start = match.start()
        end = matches[index + 1].start() if index + 1 < len(matches) else len(text)
        blocks.append((match.group("src"), text[start:end]))
    return blocks


def own_back(block: str) -> tuple[str, str | None]:
    """返回 ('pop' | 'hard' | 'none', target)。"""
    match = OWN_BACK_RE.search(block)
    if not match:
        return "none", None
    window = block[match.start(): match.start() + 500]
    if POP_RE.search(window):
        return "pop", None
    target = BACK_TO_RE.search(window)
    if target:
        return "hard", target.group("target")
    return "none", None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()

    total_back = 0
    edges: dict[str, set[str]] = defaultdict(set)
    own: dict[str, tuple[str, str | None]] = {}
    entry_file: dict[str, str] = {}

    for file in kotlin_files():
        try:
            text = file.read_text(encoding="utf-8")
        except (OSError, UnicodeDecodeError):
            continue
        total_back += len(BACK_TO_RE.findall(text))
        for src, block in split_entries(text):
            entry_file.setdefault(src, str(file.relative_to(ROOT)))
            own[src] = own_back(block)
            for dst in NAVIGATE_RE.findall(block):
                edges[dst].add(src)

    multi = {child: sorted(parents) for child, parents in edges.items() if len(parents) >= 2}
    print(f"navigateBackTo 总数：{total_back}")
    print(f"有 ≥2 个父入口的页面：{len(multi)}")

    suspects: list[tuple[str, list[str], str]] = []
    for child, parents in sorted(multi.items()):
        mode, target = own.get(child, ("none", None))
        note = ""
        if mode == "hard" and target not in parents:
            note = "  <-- 返回目标不在父入口里（疑似顶栏返回失效）"
            suspects.append((child, parents, target or ""))
        elif mode == "hard":
            note = "  (返回目标就是父入口之一，OK)"
        elif mode == "pop":
            note = "  (pop 一层，OK)"
        print(f"  {child}: 父入口 {parents}；自身返回={mode} {target or ''}{note}")
        if args.verbose and child in entry_file:
            print(f"      {entry_file[child]}")

    print(f"\n疑似写死错误返回目标的多入口页面：{len(suspects)}")
    for child, parents, target in suspects:
        print(f"  {child} -> {target}（父入口：{parents}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())

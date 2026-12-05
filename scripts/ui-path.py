#!/usr/bin/env python3
"""从 SettingsSearchIndex 反查 app 内的中文路径。

用法（仓库根目录执行）：
    python scripts/ui-path.py link_extraction_rules_title
    python scripts/ui-path.py otp_match_rules_entry_title
    python scripts/ui-path.py --key LinkExtractionRules

输出示例：
    扩展 → 链接分发 → 分发规则 → 链接提取规则

数据来源：app/src/main/java/com/slideindex/app/ui/search/SettingsSearchIndex.kt
（每行 `page(R.string.标题, MainBottomNavDestination.Tab, AppNavKey.Key, parent = AppNavKey.Parent)`）。
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
INDEX = ROOT / "app/src/main/java/com/slideindex/app/ui/search/SettingsSearchIndex.kt"
RES_DIR = ROOT / "app/src/main/res/values-zh"

PAGE_RE = re.compile(
    r"page\(\s*R\.string\.(?P<res>[\w]+)\s*,\s*MainBottomNavDestination\.(?P<tab>[\w]+)"
    r"\s*,\s*AppNavKey\.(?P<key>[\w]+)\s*(?:,\s*parent\s*=\s*AppNavKey\.(?P<parent>[\w]+))?"
)

TAB_STRING = {
    "Home": "main_nav_home",
    "Shake": "main_nav_shake",
    "Library": "main_nav_library",
    "Extension": "main_nav_extension",
}


def load_strings() -> dict[str, str]:
    strings: dict[str, str] = {}
    for file in sorted(RES_DIR.glob("*.xml")):
        text = file.read_text(encoding="utf-8")
        for match in re.finditer(r'<string name="([\w]+)"[^>]*>(.*?)</string>', text, re.S):
            strings.setdefault(match.group(1), match.group(2).strip())
    return strings


def load_pages() -> tuple[dict[str, dict], dict[str, list[str]]]:
    text = INDEX.read_text(encoding="utf-8")
    by_key: dict[str, dict] = {}
    by_res: dict[str, list[str]] = {}
    for match in PAGE_RE.finditer(text):
        entry = match.groupdict()
        by_key[entry["key"]] = entry
        by_res.setdefault(entry["res"], []).append(entry["key"])
    return by_key, by_res


def build_chain(key: str, by_key: dict[str, dict], strings: dict[str, str]) -> list[str] | None:
    chain: list[str] = []
    current = key
    seen: set[str] = set()
    while current:
        if current in seen:
            break
        seen.add(current)
        entry = by_key.get(current)
        if entry is None:
            return None
        chain.append(entry["res"])
        current = entry.get("parent") or ""
    return chain


def main() -> int:
    parser = argparse.ArgumentParser(description="反查 app 内中文路径")
    parser.add_argument("res", nargs="?", help="string 资源名，例如 link_extraction_rules_title")
    parser.add_argument("--key", help="NavKey 名，例如 LinkExtractionRules")
    args = parser.parse_args()

    if not args.res and not args.key:
        parser.error("需要提供 res 或 --key")

    strings = load_strings()
    by_key, by_res = load_pages()

    keys: list[str]
    if args.key:
        keys = [args.key] if args.key in by_key else []
    else:
        keys = by_res.get(args.res, [])

    if not keys:
        print(f"SettingsSearchIndex 里没有找到 {args.res or args.key} 对应的页面。")
        print("如果这是页面标题，先在 SettingsSearchIndex.kt 补一条 page(...) 再查。")
        return 1

    for key in keys:
        chain = build_chain(key, by_key, strings)
        if not chain:
            print(f"{key}: parent 链断了（缺 page 条目）")
            continue
        titles = [strings.get(res, res) for res in reversed(chain)]
        tab = TAB_STRING.get(by_key[key]["tab"], by_key[key]["tab"])
        tab_title = strings.get(tab, tab)
        print(" → ".join([tab_title, *titles]))
    return 0


if __name__ == "__main__":
    sys.exit(main())

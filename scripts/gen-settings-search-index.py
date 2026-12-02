#!/usr/bin/env python3
"""从设置页源码生成搜索索引的行标题。

用法
----
    python scripts/gen-settings-search-index.py            # 写入 SettingsSearchRowsGenerated.kt
    python scripts/gen-settings-search-index.py --check    # 只校验，落后就 exit 1（CI 用）
    python scripts/gen-settings-search-index.py --print    # 打印抽取结果，不写文件

维护规则
--------
改完设置页（加/删/改行）后重跑本脚本并把生成文件一起提交。忘记跑不要紧：
`scripts/check-settings-search-index.py` 会调用 `--check`，CI 与 pre-commit 都会红。
"""
from __future__ import annotations

import argparse
import difflib
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import settings_search_index_source as src  # noqa: E402


def build() -> tuple[str, list[tuple[str, src.PageRows]], list[str]]:
    rows_by_key, unmapped, _ = src.collect()
    return src.render_generated(rows_by_key), rows_by_key, unmapped


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="只校验生成文件是否最新")
    parser.add_argument("--print", dest="do_print", action="store_true", help="打印抽取结果")
    args = parser.parse_args()

    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    rendered, rows_by_key, unmapped = build()

    if args.do_print:
        total = 0
        for page_title, page in rows_by_key:
            total += len(page.rows)
            head = f"{page.key:<38} ({page_title})"
            print(f"{head}  rows={len(page.rows)}  dynamic={len(page.dynamic)}")
            for row in page.rows:
                print(f"    R.string.{row}")
            for line, component in page.dynamic:
                print(f"    [dynamic] {page.path.name if page.path else '?'}:{line} {component}")
        print(f"\ntotal rows: {total}")
        if unmapped:
            print(f"unmapped routes ({len(unmapped)}): {', '.join(unmapped)}")
        return 0

    current = src.GENERATED_FILE.read_text(encoding="utf-8") if src.GENERATED_FILE.is_file() else ""

    if args.check:
        problems = 0
        if unmapped:
            print("以下已索引页面在导航里找不到可识别的屏幕 composable，行会被静默漏掉：")
            for key in unmapped:
                print(f"  - {key}")
            print("  检查对应 hiltEntry 里的 `XxxScreen(...)` 调用，或在导航里补齐。")
            print()
            problems += 1
        if current != rendered:
            diff = difflib.unified_diff(
                current.splitlines(),
                rendered.splitlines(),
                fromfile="当前 SettingsSearchRowsGenerated.kt",
                tofile="源码抽取结果",
                lineterm="",
            )
            print("搜索索引生成文件落后于源码，请运行：python scripts/gen-settings-search-index.py")
            print()
            shown = 0
            for line in diff:
                if line.startswith(("---", "+++")):
                    continue
                print(line)
                shown += 1
                if shown > 120:
                    print("... （diff 过长，已截断）")
                    break
            problems += 1
        if problems:
            return 1
        print(f"搜索索引生成文件是最新的（{sum(len(p.rows) for _, p in rows_by_key)} 行）")
        return 0

    src.GENERATED_FILE.write_text(rendered, encoding="utf-8", newline="\n")
    print(f"已写入 {src.GENERATED_FILE.relative_to(src.ROOT)}（{sum(len(p.rows) for _, p in rows_by_key)} 行）")
    if unmapped:
        print(f"警告：以下路由在导航里没有可识别的屏幕 composable：{', '.join(unmapped)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

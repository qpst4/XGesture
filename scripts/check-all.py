#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一条命令跑完仓库的全部静态门锁（CI 里那些 + 只在 pre-commit 里跑的那几个）。

为什么需要：门锁有 10 条，分散在 `.github/workflows/ci.yml`（7 条）、
`scripts/git-hooks/pre-commit`（4 条，有重合）和"写了但从没接线"（notices / text-color）。
本地逐个跑既容易漏，也看不清哪条红了；一个聚合入口让"我改完自检过了"变成可复现的一句话。

用法：
    python scripts/check-all.py            # 全跑（约 30~60 秒）
    python scripts/check-all.py --fast     # 跳过耗时的两条（hardcoded / guard-tests）
    python scripts/check-all.py --only translations,cards
    python scripts/check-all.py --list

退出码：0 = 全绿；1 = 至少一条红（红的那条会打印末尾 20 行输出）。
"""

from __future__ import annotations

import argparse
import os
import subprocess
import sys
import time
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PYTHON = sys.executable or "python"


@dataclass(frozen=True)
class Check:
    name: str
    description: str
    command: list[str]
    slow: bool = False
    # CI 里没有接线的门锁：本地也跑，但提示里说清楚，免得以为 CI 会兜底。
    local_only: bool = False


CHECKS: list[Check] = [
    Check(
        "dialog-exit",
        "Dialog 不被当作页面导航（AGENTS 5.4）",
        ["scripts/check-dialog-exit.py"],
    ),
    Check(
        "cards",
        "业务页面不直接调用 Card（AGENTS 5.1）",
        ["scripts/check-cards.py"],
    ),
    Check(
        "runtime-hooks",
        "PanelRuntimeHooks 槽位只减不增（AGENTS 4.4）",
        ["scripts/check-runtime-hooks.py"],
    ),
    Check(
        "translations",
        "语言齐全 + values 结构 + GBK 乱码 + 占位符一致",
        ["scripts/check-translations.py"],
    ),
    Check(
        "hardcoded",
        "Compose 里不新增中文字面量",
        [
            "scripts/check-hardcoded-strings.py",
            "--all",
            "--baseline",
            "scripts/hardcoded-strings-baseline.txt",
        ],
        slow=True,
    ),
    Check(
        "search-index",
        "设置搜索索引与源码同步（生成文件不落后）",
        ["scripts/check-settings-search-index.py"],
    ),
    Check(
        "backup-coverage",
        "新增持久化存储已登记备份 / 明确不备份",
        ["scripts/check-backup-coverage.py"],
    ),
    Check(
        "ui-patterns",
        "AGENTS 第 5 节的 UI 模式（裸 Card / 空 summary / 假页面）",
        # 必须带 --all：不带参数时脚本只看工作区改动，干净树会"跳过"，
        # 于是本地自检也是假绿（2026-12 修）。全树 + 基线才能和 CI 同口径。
        [
            "scripts/check-ui-patterns.py",
            "--all",
            "--baseline",
            "scripts/ui-patterns-baseline.txt",
            "--strict",
        ],
    ),
    Check(
        "notices",
        "第三方许可两份文件一致",
        ["scripts/check-notices-sync.py"],
    ),
    Check(
        "docs-drift",
        "DEPENDENCY_AUDIT.md 与构建配置不脱节",
        ["scripts/check-docs-drift.py"],
    ),
    Check(
        "text-color",
        "miuix 容器里的 material3 Text 不静默错色",
        # 规则 2026-12 修正（material3 容器算继承、嵌套取最内层）后误报清零，
        # 存量 15 处已补显式 color，这里用 --max-warn 0 锁住，和 CI 同口径。
        ["scripts/check-material-text-color.py", "--max-warn", "0"],
    ),
    Check(
        "guard-tests",
        "守卫脚本自己的单测（scripts/tests）",
        ["-m", "unittest", "discover", "-s", "scripts/tests"],
        slow=True,
    ),
]


def resolve(command: list[str]) -> list[str]:
    """脚本路径补上解释器；`-m unittest ...` 这类模块调用原样交给 python。"""
    first = command[0]
    if first.endswith(".py"):
        return [PYTHON, str(ROOT / first), *command[1:]]
    return [PYTHON, *command]


def run(check: Check, timeout: float) -> tuple[bool, str, float]:
    started = time.monotonic()
    child_env = dict(os.environ)
    # 子脚本会 print 中文 / emoji：统一 UTF-8，免得 Windows 的 cp936 把通过变成崩溃。
    child_env["PYTHONIOENCODING"] = "utf-8"
    child_env["PYTHONUTF8"] = "1"
    try:
        completed = subprocess.run(
            resolve(check.command),
            cwd=ROOT,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
            env=child_env,
        )
        output = (completed.stdout or "") + (completed.stderr or "")
        ok = completed.returncode == 0
    except subprocess.TimeoutExpired:
        output = f"timeout after {timeout:.0f}s"
        ok = False
    except OSError as exc:  # python 不在 / 脚本被删
        output = f"failed to start: {exc}"
        ok = False
    return ok, output.strip(), time.monotonic() - started


def tail(text: str, lines: int = 20) -> str:
    chunks = text.splitlines()
    return "\n".join(chunks[-lines:])


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fast", action="store_true", help="跳过耗时的两条")
    parser.add_argument("--only", default="", help="逗号分隔的 name 列表，只跑这些")
    parser.add_argument("--list", action="store_true", help="列出全部门锁后退出")
    parser.add_argument("--timeout", type=float, default=300.0, help="单条超时秒数（默认 300）")
    args = parser.parse_args()

    if args.list:
        for check in CHECKS:
            flags = " (slow)" if check.slow else ""
            flags += " (CI 未接线)" if check.local_only else ""
            print(f"{check.name:<16}{flags:<14}{check.description}")
        return 0

    wanted = {name.strip() for name in args.only.split(",") if name.strip()}
    selected = [c for c in CHECKS if not wanted or c.name in wanted]
    if not selected:
        print(f"没有匹配的门锁：{args.only}", file=sys.stderr)
        return 1
    if args.fast:
        selected = [c for c in selected if not c.slow]

    print(f"跑 {len(selected)} 条门锁（{ROOT}）\n")
    failures: list[tuple[Check, str]] = []
    for check in selected:
        ok, output, elapsed = run(check, args.timeout)
        mark = "ok  " if ok else "FAIL"
        note = " [CI 未接线]" if check.local_only else ""
        print(f"[{mark}] {check.name:<14}{elapsed:5.1f}s  {check.description}{note}")
        if not ok:
            failures.append((check, output))

    print()
    if failures:
        for check, output in failures:
            print(f"===== {check.name} 失败，末尾输出 =====")
            print(tail(output))
            print()
        print(f"FAILED: {len(failures)}/{len(selected)} 条门锁未通过")
        return 1
    print(f"OK: {len(selected)} 条门锁全部通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""UI 模式门锁：拦 AGENTS 第 5 节那类"编译不报、真机上表现成 bug"的写法。

拦什么（全部来自真实事故）：
- `summary = ""`：导航行没有副标题，页面看起来像半成品（2026-11 多次返工）。
- 业务页面用 `AnimatedContent` 冒充页面导航：返回栈是假的，返回键行为错乱；
  只承载页内局部内容切换、不改变页面路由的调用，就地标注
  `// ui-patterns-ignore: local-transition` 后豁免。
- `remember(revision)` 刷新列表：保存后列表不更新（AGENTS 5.5）。
- 业务页面直接 `import ...basic.Card`：手拼 Card 破坏 Lazy 虚拟化（2026-11-20）。

为什么不再"没传文件就报通过"：
2026-12 审计发现 CI 里这条 step 是 `python scripts/check-ui-patterns.py`（无参数），
而无参数走的是 `git status --porcelain`——CI 干净检出恒为 0 个文件，于是它每天
都打印"UI 模式检查通过"，实际一个文件都没扫；全仓实扫当时有 22 处存量命中。
不是"规则太松"，是**门锁在 CI 里根本没上膛**。所以现在：
- 没文件 → 明确打印"跳过"（不再谎报通过）；
- `--all` → 扫全树（`git ls-files '*.kt'`），配 `--baseline` 把存量钉住；
- CI 跑 `--all --baseline scripts/ui-patterns-baseline.txt --strict`，新违规即红；
- pre-commit 仍跑"只查本次暂存文件 + `--strict`"，改动即可见。

用法:
    python scripts/check-ui-patterns.py [file.kt ...]          # 报告，不失败
    python scripts/check-ui-patterns.py --strict <file>        # 命中即退出 1
    python scripts/check-ui-patterns.py --all                  # 全树扫描
    python scripts/check-ui-patterns.py --all --baseline scripts/ui-patterns-baseline.txt --strict
    python scripts/check-ui-patterns.py --all --write-baseline scripts/ui-patterns-baseline.txt

仓库基线（`scripts/ui-patterns-baseline.txt`）默认生效：显式传文件时也会先扣掉存量，
否则 pre-commit 会把"这个文件本来就有 22 处存量之一"误报成新增命中而挡住提交。

基线文件格式：每行 `<相对路径>\t<模式>`，路径统一用 `/`，保证 Windows 与 CI 的
基线可以互认（否则本地生成的基线在 Linux 上一条都对不上）。
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

PATTERNS = [
    ('summary = ""', "导航行/控制行 summary 为空"),
    (
        "AnimatedContent",
        "业务页面用 AnimatedContent 冒充页面导航（仅局部内容切换须就地标注 "
        "// ui-patterns-ignore: local-transition）",
    ),
    ("remember(revision)", "列表只靠本地 revision 刷新"),
    # 精确匹配「import Card」这一行：CardDefaults / CardSegment 是允许的，不能被前缀误判。
    (r"import top\.yukonga\.miuix\.kmp\.basic\.Card\s*(?:as\s+\w+)?$", "业务页面直接 import Card"),
]

# 以 `import ` 开头的模式按正则匹配（精确到符号名），其余按字面量包含判断。
_REGEX_PATTERNS = {pattern for pattern, _ in PATTERNS if pattern.startswith("import ")}
_LOCAL_TRANSITION_MARKER = re.compile(r"ui-patterns-ignore\s*:\s*local-transition\b")

DEFAULT_BASELINE = "scripts/ui-patterns-baseline.txt"


def is_overlay_path(path: Path) -> bool:
    """overlay 窗/面板模块（app/overlay、feature/overlay-panels 等）不是业务页面。"""
    parts = {p.lower() for p in path.parts}
    return "overlay" in parts or "overlay-panels" in parts


def _is_comment_or_import(line: str) -> bool:
    stripped = line.strip()
    return (
        stripped.startswith("import ")
        or stripped.startswith("//")
        or stripped.startswith("/*")
        or stripped.startswith("*")
    )


def _has_unmarked_animated_content(text: str) -> bool:
    """只把未标注的业务页面调用当作“用 AnimatedContent 冒充导航”。

    局部内容切换（标题、行内操作区等）不改变页面路由；调用处用
    `// ui-patterns-ignore: local-transition` 显式声明后豁免。标记可放在调用行
    本身或紧邻的上一行，避免同一文件内其他未标注调用被整文件放行。
    """
    lines = text.splitlines()
    for index, line in enumerate(lines):
        if "AnimatedContent" not in line or _is_comment_or_import(line):
            continue
        if _LOCAL_TRANSITION_MARKER.search(line):
            continue
        if index > 0 and _LOCAL_TRANSITION_MARKER.search(lines[index - 1]):
            continue
        return True
    return False


def _git(args: list[str]) -> str:
    try:
        return subprocess.check_output(
            ["git", *args], text=True, encoding="utf-8", errors="replace"
        )
    except Exception:
        return ""


def changed_kotlin() -> list[Path]:
    """工作区已改动 / 未跟踪的 .kt（本地默认模式）。"""
    files: list[Path] = []
    for line in _git(["status", "--porcelain"]).splitlines():
        path = line[3:].strip().strip('"')
        if path.endswith(".kt"):
            files.append(Path(path))
    return files


def tracked_kotlin() -> list[Path]:
    """全树已跟踪的 .kt（`--all`：CI 的兜底模式）。"""
    return [Path(p) for p in _git(["ls-files", "*.kt"]).splitlines() if p.endswith(".kt")]


def load_baseline(path: Path) -> set[tuple[str, str]]:
    if not path.is_file():
        return set()
    entries: set[tuple[str, str]] = set()
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        file_part, _, pattern = line.partition("\t")
        if file_part and pattern:
            entries.add((file_part, pattern))
    return entries


def write_baseline(path: Path, hits: list[tuple[str, str]]) -> None:
    lines = [
        "# check-ui-patterns.py 的存量基线：每行 `<相对路径>\\t<模式>`。",
        "# 只许变短：修掉一处就重跑 --write-baseline；新增条目等于给自己开后门。",
    ]
    lines.extend(f"{file}\t{pattern}" for file, pattern in sorted(hits))
    path.parent.mkdir(parents=True, exist_ok=True)
    # 显式 newline="\\n"：Windows 默认会把 LF 写成 CRLF，基线一入库就整文件假 diff。
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")
    print(f"[check-ui-patterns] 基线已写入 {path}（{len(hits)} 条）")


def scan(files: list[Path]) -> tuple[list[tuple[str, str]], list[str], int]:
    """返回 (命中键集合, 可读命中行, 实际扫描文件数)。"""
    keys: list[tuple[str, str]] = []
    lines: list[str] = []
    scanned = 0
    for path in files:
        if not path.is_file() or path.suffix != ".kt":
            continue
        scanned += 1
        text = path.read_text(encoding="utf-8", errors="replace")
        for pattern, reason in PATTERNS:
            # AGENTS 5.4 约束的是「业务页面用 AnimatedContent 冒充页面导航」；
            # overlay 面板内部的模式转场（如扩展面板选择器）不是页面导航，不在该规则范围内。
            if pattern == "AnimatedContent" and is_overlay_path(path):
                continue
            if pattern == "AnimatedContent":
                hit = _has_unmarked_animated_content(text)
            elif pattern in _REGEX_PATTERNS:
                hit = re.search(pattern, text, re.MULTILINE) is not None
            else:
                hit = pattern in text
            if hit:
                # 路径统一成正斜杠：否则 Windows 生成的基线与 Linux CI 对不上。
                rel = path.as_posix()
                keys.append((rel, pattern))
                lines.append(f"{rel}: {reason}  <{pattern}>")
    return keys, lines, scanned


def main() -> int:
    # Windows 默认 GBK 控制台打不出下面的中文括号与表格符号，统一兜底。
    # 注意 StringIO（单测里替换 sys.stdout）没有 reconfigure，不能无条件调用。
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")

    argv = sys.argv[1:]
    strict = "--strict" in argv
    all_files = "--all" in argv
    write = "--write-baseline" in argv
    baseline_path: Path | None = None
    for index, arg in enumerate(argv):
        if arg == "--baseline" and index + 1 < len(argv):
            baseline_path = Path(argv[index + 1])
        elif arg == "--write-baseline" and index + 1 < len(argv) and argv[index + 1] != "--strict":
            baseline_path = Path(argv[index + 1])
    if baseline_path is None and (write or "--baseline" in argv):
        baseline_path = Path(DEFAULT_BASELINE)

    explicit = [
        a
        for i, a in enumerate(argv)
        if not a.startswith("--") and (i == 0 or argv[i - 1] not in ("--baseline", "--write-baseline"))
    ]

    if explicit:
        files, source = [Path(a) for a in explicit], "指定文件"
    elif all_files:
        files, source = tracked_kotlin(), "全树"
    else:
        files, source = changed_kotlin(), "工作区改动"

    keys, lines, scanned = scan(files)

    if write:
        if baseline_path is None:
            print("[check-ui-patterns] --write-baseline 需要路径")
            return 1
        write_baseline(baseline_path, keys)
        return 0

    if scanned == 0:
        # 以前这里打印"通过"，是这条门锁在 CI 里长期假绿的直接原因。
        print(
            f"[check-ui-patterns] 没有需要检查的 .kt 文件（{source}），跳过。"
            " 全树兜底请用 --all --baseline scripts/ui-patterns-baseline.txt"
        )
        return 0

    baseline = load_baseline(baseline_path) if baseline_path is not None else load_baseline(
        Path(DEFAULT_BASELINE)
    )
    new_hits = [(f, p) for (f, p), line in zip(keys, lines) if (f, p) not in baseline]
    baselined = len(keys) - len(new_hits)

    print(f"[check-ui-patterns] 扫描 {scanned} 个 .kt 文件（{source}）")
    if baselined:
        print(f"  基线内命中 {baselined} 处（不阻断；修掉后请重跑 --write-baseline 收紧）")
    if new_hits:
        print(f"新增命中 {len(new_hits)} 处：")
        for file, pattern in new_hits:
            reason = next(r for p, r in PATTERNS if p == pattern)
            print(f"  - {file}: {reason}  <{pattern}>")
        print("\n请对照 AGENTS.md 第 5 节和 docs/ui-page-review-checklist.md。")
        return 1 if strict else 0

    print("UI 模式检查通过（无新增命中）。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

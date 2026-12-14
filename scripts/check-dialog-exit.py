#!/usr/bin/env python3
"""Fail on *new* dialogs that are conditionally composed instead of driven by `show`.

Miuix's dialog docs require the composable to stay composed until the exit
animation finishes. Wrapping the call in `if (visible) { ... }` (or
`state?.let { ... }`) removes it immediately and kills the exit motion.

This is a heuristic: a dialog call is reported when **any enclosing block** opens
with `if` / `else` / `when` / `?.let` / `AnimatedVisibility` / `AnimatedContent`,
and the call does not pass a **non-constant** `show =` argument.
`show = true` / `show = false` literals do not count: the real switch is the
enclosing condition, so closing it still tears the dialog out of the composition
(regression: 2026-12 屏幕绘制「文字背景色」弹窗无退场).

2026-12 修正（此前只识"上一行"）：旧实现只回看最近一行代码、且只认 `if (` / `.let {`，
于是 `when (x) { MiuixConfirmDialog(...) }`、`AnimatedVisibility(...) { ... }`、
以及 `if (x) { Box { Dialog(...) } }`（中间隔一层）全部漏检；`dialog-exit-baseline.txt`
当时是 0 行，等于这条门锁从没被真实写法验证过。现在向上做括号配对取全部祖先块头，
由 `is_conditional_head` 判断哪几层会摘掉弹窗。
Comment-only lines are skipped when looking back for the `if`. String literals are
stripped before brace matching (`"${x}"` 里的花括号不会把祖先块认错）。
Wrapper files that implement the glass/window selection themselves are skipped.

Legacy call sites live in `dialog-exit-baseline.txt` (keyed by file + symbol,
not line number). Regenerate it only when intentionally accepting a new
exception:

    python scripts/check-dialog-exit.py --update

Usage: python scripts/check-dialog-exit.py
Exit: 0 clean, 1 new findings, 2 environment error.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ROOTS = [REPO_ROOT / "app" / "src", REPO_ROOT / "feature", REPO_ROOT / "core"]
BASELINE = Path(__file__).resolve().parent / "dialog-exit-baseline.txt"
DIALOG_CALL = re.compile(
    # 允许 `is Confirm -> MiuixConfirmDialog(...)` 这种单行分支：同样是条件组合。
    r"^\s*(?:.*->\s*)?(MiuixAdaptiveDialog|MiuixConfirmDialog|GlassDialog|WindowDialog"
    r"|[A-Z]\w*(Dialog|MiuixDialog|PickDialog))\s*\("
)
# 会让弹窗"整段被摘出组合"的块头：if / else / when / ?.let / AnimatedVisibility 等。
# `AnimatedContent` 与 `AnimatedVisibility` 同类：动画结束即移出组合，退场动画照样丢。
CONDITION = re.compile(
    r"^(if\s*\(|else\b|when\s*\(|.*\.let\s*\{|.*\.let\{|"
    r"AnimatedVisibility\s*\(|AnimatedContent\s*\()"
)
SKIP = {
    "MiuixAdaptiveDialog.kt",
    "MiuixConfirmDialog.kt",
    "MiuixGlassDialog.kt",
    "MiuixFormDialog.kt",
    "MiuixPickerDialog.kt",
}


def call_name(line: str) -> str:
    match = DIALOG_CALL.match(line)
    return match.group(1) if match else line.strip()


def previous_code_line(lines: list[str], index: int) -> str:
    """最近的上一行「代码」（跳过空行与纯注释行；最多向上 6 行）。"""
    for back in range(index - 1, max(-1, index - 7), -1):
        stripped = lines[back].strip()
        if not stripped:
            continue
        if stripped.startswith("//") or stripped.startswith("/*") or stripped.startswith("*"):
            continue
        return stripped
    return ""


def code_only(line: str) -> str:
    """去掉行注释与字符串字面量，只留可用于括号配对的代码。

    字符串里可能有 `${...}` 与 `{`：不剥掉会让括号计数错位，把祖先块认错。
    """
    out: list[str] = []
    in_str = False
    i = 0
    while i < len(line):
        ch = line[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_str = False
            out.append(" ")
            i += 1
            continue
        if ch == '"':
            in_str = True
            out.append(" ")
            i += 1
            continue
        if ch == "/" and i + 1 < len(line) and line[i + 1] == "/":
            break
        out.append(ch)
        i += 1
    return "".join(out)


def enclosing_block_heads(lines: list[str], index: int, limit: int = 400) -> list[str]:
    """返回包住第 `index` 行的所有块头行，由内到外。

    为什么不能只看上一行（2026-12 修）：`if (visible) {` 与弹窗之间常常还夹着
    `Box { }` / `Column { }` 这类无关注释块，只看上一行会整片漏检；`when (x) {` 与
    `AnimatedVisibility(...) {` 更是直接漏检。这里向上做括号配对，把每一层 `{` 的
    起始行都收进来，再由 [is_conditional_head] 判断哪几层会摘掉弹窗。
    """
    heads: list[str] = []
    depth = 0
    start = max(-1, index - 1 - limit)
    for back in range(index - 1, start, -1):
        for ch in reversed(code_only(lines[back])):
            if ch == "}":
                depth += 1
            elif ch == "{":
                if depth > 0:
                    depth -= 1
                else:
                    heads.append(lines[back].strip())
    return heads


def is_conditional_head(head: str) -> bool:
    # `} else {` 的行首是收尾括号，去掉它才是块头本体。
    return bool(CONDITION.match(head.lstrip().lstrip("}").lstrip()))


def show_drives_visibility(window: str) -> bool:
    """调用里是否传了**非常量**的 `show = ...`。

    `show = true` 是常见误写：真正的开关在外层 `if` 上，关闭时整个弹窗被摘出组合，
    退场动画不会播。只有变量/表达式才算由 `show` 驱动。
    """
    for match in re.finditer(r"\bshow\s*=\s*([^,\n)]+)", window):
        value = match.group(1).strip()
        if value not in {"true", "false"}:
            return True
    return False


def find_hits(path: Path) -> list[tuple[int, str]]:
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return []
    hits: list[tuple[int, str]] = []
    for index, line in enumerate(lines):
        if not DIALOG_CALL.match(line):
            continue
        # 任何一层祖先块是 if/when/let/AnimatedVisibility，弹窗都会随条件被摘出组合；
        # 中间夹几层 Column/Box 不影响这个事实，所以看全部祖先而不是只看上一行。
        if not any(is_conditional_head(head) for head in enclosing_block_heads(lines, index)):
            continue
        window = "\n".join(lines[index:index + 16])
        if show_drives_visibility(window):
            continue
        hits.append((index + 1, call_name(line)))
    return hits


def load_baseline() -> set[str]:
    if not BASELINE.is_file():
        return set()
    return {
        line.strip()
        for line in BASELINE.read_text(encoding="utf-8").splitlines()
        if line.strip() and not line.startswith("#")
    }


def main() -> int:
    update = "--update" in sys.argv
    accepted = load_baseline()
    findings: list[tuple[Path, int, str, str]] = []
    for root in ROOTS:
        if not root.is_dir():
            continue
        for path in root.rglob("*.kt"):
            if path.name in SKIP:
                continue
            for line_no, symbol in find_hits(path):
                key = f"{path.relative_to(REPO_ROOT).as_posix()}::{symbol}"
                findings.append((path, line_no, symbol, key))

    if update:
        BASELINE.write_text(
            "# Legacy dialog call sites accepted until migrated.\n"
            "# Key: path::symbol. Regenerate with --update only intentionally.\n"
            + "\n".join(sorted({key for *_, key in findings}))
            + "\n",
            encoding="utf-8",
            newline="\n",
        )
        print(f"[ok] baseline updated: {len({key for *_, key in findings})} entries")
        return 0

    new = [item for item in findings if item[3] not in accepted]
    if not new:
        print(f"[ok] no new conditionally-composed dialogs ({len(findings)} baselined)")
        return 0

    print("[warn] new dialogs composed inside a condition without a driving `show =`:")
    for path, line_no, _symbol, _key in new:
        print(f"  {path.relative_to(REPO_ROOT)}:{line_no}")
    print(
        "\nKeep the dialog composed and drive it with `show`; clear data in "
        "`onDismissFinished` after the exit animation."
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())

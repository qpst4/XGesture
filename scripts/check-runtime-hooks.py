#!/usr/bin/env python3
"""运行时钩子台账守卫（`PanelRuntimeHooks` / `*Hooks` / `*Access`）。

规则来自 AGENTS.md 第 4.4 节：
- `@Volatile` 槽位数量**只许减不许增**，新增即违规；
- 零引用槽位发现即删。

本脚本做三件事：
1. 把每个钩子对象的槽位数与 `scripts/runtime-hooks-baseline.txt` 对比，**变多就红**；
   变少时提示把基线更新到更小的值（否则"只许减"就没人真正执行）。
2. 报告"只有赋值点、没有调用点"的槽位（写-only）。这类槽位要么是死代码，要么是
   功能没接上——两种都需要人看一眼，所以默认只告警，不阻断。
3. **零赋值槽位直接失败**：非 private 槽位必须有至少一个 `<对象>.<槽位> =` 赋值点。
   这类缺口编译不报、运行不崩，只会让功能静默降级（2026-12 就因此漏接了剪贴板面板
   与图标底板明暗两个钩子）。private 槽位是对象内部缓存（如 `cached` / `plan`），不参与。

用法:
    python scripts/check-runtime-hooks.py
    python scripts/check-runtime-hooks.py --write-baseline
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASELINE = ROOT / "scripts" / "runtime-hooks-baseline.txt"
SOURCE_ROOTS = ("app/src", "core", "feature")
HOOK_NAME_RE = re.compile(r"(?:Hooks|Access)\.kt$")
SLOT_RE = re.compile(r"@Volatile\s+(private\s+)?var\s+(\w+)\s*:")


def _source_files() -> list[Path]:
    files: list[Path] = []
    for root_name in SOURCE_ROOTS:
        root = ROOT / root_name
        if not root.exists():
            continue
        for path in root.rglob("*.kt"):
            if "build" in path.parts:
                continue
            if "src" not in path.parts:
                continue
            files.append(path)
    return files


def _hook_files(files: list[Path]) -> list[Path]:
    return sorted(p for p in files if HOOK_NAME_RE.search(p.name))


def _read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def _slot_decls(text: str) -> list[tuple[str, bool]]:
    """返回 (槽位名, 是否 private)。private 槽位是对象内部缓存，不要求外部赋值。"""
    return [(m.group(2), bool(m.group(1))) for m in SLOT_RE.finditer(text)]


def _slots(path: Path) -> list[str]:
    return [name for name, _ in _slot_decls(_read_text(path))]


def _is_assignment(text: str, index: int) -> bool:
    """名字之后跳过空白，出现的第一个字符是 `=` 或 `:` 视为赋值点。"""
    i = index
    while i < len(text) and text[i] in " \t":
        i += 1
    return i < len(text) and text[i] in "=:"


def _is_comment_position(text: str, index: int) -> bool:
    """判断某个位置是否落在注释里（KDoc 的 `见 [Foo.bar]` 不算读点）。

    不用全局抹注释：源码字符串里可能出现 `/*`（本仓 `PickResultDrag.kt` 里就有一处
    开闭数量不配对），一次朴素扫描会把整个文件后半段吞掉，反而制造误报。
    这里只按行判断前缀，够用且不会越界。
    """
    line_start = text.rfind("\n", 0, index) + 1
    prefix = text[line_start:index]
    stripped = prefix.strip()
    # `*`：多行 KDoc 的续行；`//`：行注释；`/**` / `/*`：单行 KDoc 或块注释开头。
    if stripped.startswith(("*", "//", "/**", "/*")):
        return True
    # 行尾注释：`foo() // 这里提到 [PanelRuntimeHooks.bar]`。
    # 引号内的 `//`（URL）不算注释，否则同一行后半段的真实调用会被吞掉。
    comment_at = prefix.find("//")
    if comment_at >= 0 and prefix[:comment_at].count('"') % 2 == 0:
        return True
    return False


def _write_only_slots(hook_files: list[Path], files: list[Path]) -> dict[Path, list[str]]:
    """单遍扫描：一次正则找出所有槽位引用，判断哪些只有赋值、没有读取。

    逐槽位去扫全仓是 O(槽位 × 文件)，一百多个槽位会把脚本拖到分钟级；
    这里合并成一个交替正则，只读一遍文件。

    ⚠️ 声明文件内的读点必须算数：`ShellRuntimeHooks.stringOf()` 就在自己文件里
    `stringResolver?.invoke(...)`。早期版本把整个声明文件跳过，把它误报成写-only
    —— 按那份报告删就会删掉活代码。
    """
    texts = {path: _read_text(path) for path in files}
    slots_by_hook = {path: [name for name, _ in _slot_decls(texts[path])] for path in hook_files}
    all_names: set[str] = set()
    for names in slots_by_hook.values():
        all_names.update(names)
    if not all_names:
        return {path: [] for path in hook_files}

    # 每个槽位“声明处”的字符区间：只有那里可以跳过，其它位置的同名出现都算使用。
    decl_spans: dict[Path, dict[str, list[tuple[int, int]]]] = {}
    for path in hook_files:
        spans: dict[str, list[tuple[int, int]]] = {}
        for match in SLOT_RE.finditer(texts[path]):
            spans.setdefault(match.group(2), []).append(match.span())
        decl_spans[path] = spans

    pattern = re.compile(r"\b(" + "|".join(map(re.escape, sorted(all_names))) + r")\b")
    read_somewhere: set[str] = set()
    for path, text in texts.items():
        if not pattern.search(text):
            continue
        spans_here = decl_spans.get(path, {})
        for match in pattern.finditer(text):
            name = match.group(1)
            if any(start <= match.start() < end for start, end in spans_here.get(name, ())):
                continue  # 声明本身
            if _is_comment_position(text, match.start()):
                continue  # 文档引用，不是调用
            if not _is_assignment(text, match.end()):
                read_somewhere.add(name)

    return {
        path: [slot for slot in names if slot not in read_somewhere]
        for path, names in slots_by_hook.items()
    }


def _assignment_counts(files: list[Path], hook_files: list[Path]) -> dict[tuple[str, str], int]:
    """统计每个 `<钩子对象>.<槽位> =` 的赋值点数量。"""
    objects = sorted({path.stem for path in hook_files})
    pattern = re.compile(r"\b(" + "|".join(map(re.escape, objects)) + r")\.(\w+)\s*=")
    counts: dict[tuple[str, str], int] = {}
    for path in files:
        text = _read_text(path)
        if not pattern.search(text):
            continue
        for match in pattern.finditer(text):
            key = (match.group(1), match.group(2))
            counts[key] = counts.get(key, 0) + 1
    return counts


def _missing_assignments(
    hook_files: list[Path],
    assignments: dict[tuple[str, str], int],
) -> list[str]:
    """非 private 槽位里，从未出现过赋值点的那些（编译不报、运行静默降级）。"""
    missing: list[str] = []
    for path in hook_files:
        obj = path.stem
        for name, is_private in _slot_decls(_read_text(path)):
            if is_private:
                continue
            if assignments.get((obj, name), 0) == 0:
                missing.append(f"{obj}.{name}")
    return missing


def load_baseline() -> dict[str, int]:
    if not BASELINE.exists():
        return {}
    baseline: dict[str, int] = {}
    for line in BASELINE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        name, _, count = line.partition("=")
        if count.strip().isdigit():
            baseline[name.strip()] = int(count.strip())
    return baseline


def write_baseline(counts: dict[str, int]) -> None:
    lines = [
        "# 运行时钩子槽位上限（由 scripts/check-runtime-hooks.py 生成）。",
        "# 数字只许改小：删掉槽位后重跑 --write-baseline。新增槽位必须先过评审。",
    ]
    for name in sorted(counts):
        lines.append(f"{name}={counts[name]}")
    # 显式 newline="\n"：Windows 上默认 write_text 会把 LF 写成 CRLF，
    # 仓库要求 LF，否则每次生成基线都会多出一条行尾假 diff。
    with BASELINE.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")
    print(f"[check-runtime-hooks] 基线已写入 {BASELINE.relative_to(ROOT)}")


def main() -> int:
    # Windows 默认 GBK 控制台打不出 ✅ / ❌（UnicodeEncodeError 会把一次通过的校验变成崩溃）。
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    write = "--write-baseline" in sys.argv
    files = _source_files()
    hook_files = _hook_files(files)
    if not hook_files:
        print("[check-runtime-hooks] 没找到任何 Hooks/Access 文件，检查 SOURCE_ROOTS")
        return 1

    counts = {str(p.relative_to(ROOT)).replace("\\", "/"): len(_slots(p)) for p in hook_files}

    if write:
        write_baseline(counts)
        return 0

    baseline = load_baseline()
    if not baseline:
        print("[check-runtime-hooks] 缺少基线文件，先跑 --write-baseline")
        return 1

    failed = False
    for name, count in sorted(counts.items()):
        limit = baseline.get(name)
        if limit is None:
            print(f"❌ 新增钩子对象 {name}（{count} 个槽位）：先评审，再写进基线")
            failed = True
        elif count > limit:
            print(f"❌ {name}: 槽位 {count} > 基线 {limit}（AGENTS 4.4：只许减不许增）")
            failed = True
        elif count < limit:
            print(f"⚠️  {name}: 槽位 {count} < 基线 {limit}，请重跑 --write-baseline 收紧基线")

    write_only_by_hook = _write_only_slots(hook_files, files)
    for path in hook_files:
        name = str(path.relative_to(ROOT)).replace("\\", "/")
        write_only = write_only_by_hook.get(path, [])
        if write_only:
            print(f"⚠️  {name}: {len(write_only)} 个槽位没有调用点（死代码或功能没接上）：")
            for slot in write_only:
                print(f"      - {slot}")

    assignments = _assignment_counts(files, hook_files)
    missing = _missing_assignments(hook_files, assignments)
    if missing:
        print(f"❌ {len(missing)} 个槽位从未被赋值（功能会静默降级，编译与运行都不报）：")
        for item in missing:
            print(f"      - {item}")
        print("  接线到 :app 的 onCreate，或确认是死代码后删除。")
        failed = True

    if failed:
        return 1
    total = sum(counts.values())
    print(f"[check-runtime-hooks] 通过：{len(counts)} 个钩子对象，共 {total} 个槽位")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

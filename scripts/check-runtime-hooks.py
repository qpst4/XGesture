#!/usr/bin/env python3
"""运行时钩子台账守卫（`PanelRuntimeHooks` / `*Hooks` / `*Access`）。

规则来自 AGENTS.md 第 4.4 节：
- `@Volatile` 槽位数量**只许减不许增**，新增即违规；
- 零引用槽位发现即删。

本脚本做两件事：
1. 把每个钩子对象的槽位数与 `scripts/runtime-hooks-baseline.txt` 对比，**变多就红**；
   变少时提示把基线更新到更小的值（否则"只许减"就没人真正执行）。
2. 报告"只有赋值点、没有调用点"的槽位（写-only）。这类槽位要么是死代码，要么是
   功能没接上——两种都需要人看一眼，所以默认只告警，不阻断。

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
SLOT_RE = re.compile(r"@Volatile\s+(?:private\s+)?var\s+(\w+)\s*:")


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


def _slots(path: Path) -> list[str]:
    return SLOT_RE.findall(_read_text(path))


def _is_assignment(text: str, index: int) -> bool:
    """名字之后跳过空白，出现的第一个字符是 `=` 或 `:` 视为赋值点。"""
    i = index
    while i < len(text) and text[i] in " \t":
        i += 1
    return i < len(text) and text[i] in "=:"


def _write_only_slots(hook_files: list[Path], files: list[Path]) -> dict[Path, list[str]]:
    """单遍扫描：一次正则找出所有槽位引用，判断哪些只有赋值、没有读取。

    逐槽位去扫全仓是 O(槽位 × 文件)，155 个槽位会把脚本拖到分钟级；
    这里合并成一个交替正则，只读一遍文件。
    """
    slots_by_hook = {path: _slots(path) for path in hook_files}
    all_names: set[str] = set()
    for names in slots_by_hook.values():
        all_names.update(names)
    if not all_names:
        return {path: [] for path in hook_files}

    pattern = re.compile(r"\b(" + "|".join(map(re.escape, sorted(all_names))) + r")\b")
    read_somewhere: set[str] = set()
    for path in files:
        text = _read_text(path)
        if not pattern.search(text):
            continue
        own = slots_by_hook.get(path, ())
        for match in pattern.finditer(text):
            name = match.group(1)
            if name in own:
                continue  # 声明与注释在自己的文件里，不算调用
            if not _is_assignment(text, match.end()):
                read_somewhere.add(name)

    return {
        path: [slot for slot in names if slot not in read_somewhere]
        for path, names in slots_by_hook.items()
    }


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
    BASELINE.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"[check-runtime-hooks] 基线已写入 {BASELINE.relative_to(ROOT)}")


def main() -> int:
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

    if failed:
        return 1
    total = sum(counts.values())
    print(f"[check-runtime-hooks] 通过：{len(counts)} 个钩子对象，共 {total} 个槽位")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env python3
"""Fail on *new* dialogs that are conditionally composed instead of driven by `show`.

Miuix's dialog docs require the composable to stay composed until the exit
animation finishes. Wrapping the call in `if (visible) { ... }` (or
`state?.let { ... }`) removes it immediately and kills the exit motion.

This is a heuristic: a dialog call is reported when the nearest preceding
non-blank line opens an `if (...)`/`let {` block and the call itself does not
pass a `show =` argument. Wrapper files that implement the glass/window
selection themselves are skipped.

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
    r"^\s*(MiuixAdaptiveDialog|MiuixConfirmDialog|GlassDialog|WindowDialog"
    r"|[A-Z]\w*(Dialog|MiuixDialog|PickDialog))\s*\("
)
CONDITION = re.compile(r"^(if\s*\(|.*\.let\s*\{|.*\.let\{)")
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


def find_hits(path: Path) -> list[tuple[int, str]]:
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return []
    hits: list[tuple[int, str]] = []
    for index, line in enumerate(lines):
        if not DIALOG_CALL.match(line):
            continue
        previous = ""
        for back in range(index - 1, max(-1, index - 4), -1):
            if lines[back].strip():
                previous = lines[back].strip()
                break
        if not CONDITION.match(previous):
            continue
        window = "\n".join(lines[index:index + 16])
        if re.search(r"\bshow\s*=", window):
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

    print("[warn] new dialogs composed inside a condition without `show =`:")
    for path, line_no, _symbol, _key in new:
        print(f"  {path.relative_to(REPO_ROOT)}:{line_no}")
    print(
        "\nKeep the dialog composed and drive it with `show`; clear data in "
        "`onDismissFinished` after the exit animation."
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())

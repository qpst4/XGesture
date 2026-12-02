#!/usr/bin/env python3
"""校验设置备份的存储登记是否完整。

为什么需要它
-----------
备份的守卫以前只看“登记过的都写了实现”（`when` 穷举），发现不了反方向：
源码里**新开**一个 SharedPreferences / DataStore / SQLite / filesDir 目录却没登记。
2026-12 审计就漏了 3 个（移动屏幕、亮度调节面板、快捷轮盘上方提示），
而这类漏项不会编译失败，只会让用户恢复备份后少几项设置。

做法
----
1. 扫 `app/` / `feature/` / `core/` 的生产源码，得出实际使用的：
   - SharedPreferences 文件名（`getSharedPreferences(CONST, ...)`，常量可同文件/全局唯一解析）；
   - DataStore 名（`preferencesDataStore(name = ...)` 与 `preferencesDataStoreFile(...)`）；
   - SQLite 文件名（`const val DB_NAME = "..."`）；
   - `filesDir` 顶层目录（`File(<ctx>.filesDir, "name")`，忽略根目录散文件）。
2. 与两张登记表对账：
   - `SettingsBackupExternalStore`（可备份，带 `storageName`）；
   - `SettingsStorageAudit`（明确不备份 / 已由分区覆盖，必须写理由）。
3. 源码里有、两张表都没有 → exit 1，并打印文件名。

解析不出来的引用（动态拼接、跨文件常量）不算失败，但会打印“未解析”计数：
这类存储要靠 review + 季度审计兜底，所以新增时优先写成同文件常量。

用法
----
    python scripts/check-backup-coverage.py          # 有问题 exit 1
    python scripts/check-backup-coverage.py --list   # 打印对账明细
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SETTINGS_DIR = ROOT / "feature" / "settings" / "src" / "main" / "java" / "com" / "slideindex" / "app" / "settings"
REGISTRY_FILE = SETTINGS_DIR / "SettingsBackupExternalStore.kt"
AUDIT_FILE = SETTINGS_DIR / "SettingsStorageAudit.kt"
PATHS_FILE = SETTINGS_DIR / "SettingsBackupPaths.kt"

SOURCE_BASES = [
    ROOT / "app" / "src" / "main" / "java",
    *sorted((ROOT / "feature").glob("*/src/main/java")),
    *sorted((ROOT / "core").glob("*/src/main/java")),
]

CONST_RE = re.compile(r"\bconst val\s+(\w+)\s*(?::\s*String\s*)?=\s*\"([^\"]*)\"")
PREFS_RE = re.compile(r"getSharedPreferences\(\s*([^,]+?)\s*,")
DATASTORE_DECL_RE = re.compile(r"preferencesDataStore\(")
DATASTORE_NAME_RE = re.compile(r"name\s*=\s*(\"[^\"]+\"|\w+)")
DATASTORE_FILE_RE = re.compile(r"preferencesDataStoreFile\(\s*(\"[^\"]+\"|\w+)")
FILES_DIR_RE = re.compile(r"filesDir\s*,\s*(\"([^\"]*)\"|([A-Za-z_]\w*))")
SQLITE_NAME_RE = re.compile(r"\bconst val\s+DB_NAME\s*(?::\s*String\s*)?=\s*\"([^\"]+)\"")

REGISTRY_ENTRY_RE = re.compile(
    r"^\s*([A-Z][A-Z0-9_]*)\(\s*\"([^\"]+)\"\s*,\s*SettingsModule\.([A-Z_]+)\s*,\s*\"([^\"]+)\"",
    re.MULTILINE | re.DOTALL,
)
AUDIT_ENTRY_RE = re.compile(
    r"SettingsStorageEntry\(\s*\"([^\"]+)\"\s*,\s*SettingsStorageKind\.(\w+)\s*,\s*"
    r"SettingsStoragePolicy\.(\w+)\s*,\s*\"([^\"]*)\"\s*\)",
    re.DOTALL,
)
DIR_LIST_RE = re.compile(r"(?:ALWAYS|SENSITIVE)_BACKUP_DIRS\s*=\s*listOf\((.*?)\)", re.DOTALL)
VLM_FILE_RE = re.compile(r"VLM_OCR_CONFIG_JSON\s*=\s*\"([^\"]+)\"")


def read_text(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8")
    except UnicodeDecodeError:
        return path.read_text(encoding="utf-8", errors="replace")


def iter_sources():
    for base in SOURCE_BASES:
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("*.kt")):
            if "\\build\\" in str(path) or "/build/" in str(path):
                continue
            yield path


def collect_consts(sources: dict[Path, str]):
    per_file: dict[Path, dict[str, str]] = {}
    global_values: dict[str, set[str]] = {}
    for path, text in sources.items():
        consts = dict(CONST_RE.findall(text))
        per_file[path] = consts
        for name, value in consts.items():
            global_values.setdefault(name, set()).add(value)
    return per_file, global_values


def resolve(expr: str, path: Path, per_file, global_values) -> str | None:
    expr = expr.strip()
    if expr.startswith('"') and expr.endswith('"'):
        return expr[1:-1]
    name = expr.rsplit(".", 1)[-1]
    local = per_file.get(path, {}).get(name)
    if local is not None:
        return local
    values = global_values.get(name)
    if values and len(values) == 1:
        return next(iter(values))
    return None


def scan_sources():
    sources = {path: read_text(path) for path in iter_sources()}
    per_file, global_values = collect_consts(sources)

    prefs: dict[str, set[str]] = {}
    datastores: dict[str, set[str]] = {}
    directories: dict[str, set[str]] = {}
    sqlite: dict[str, set[str]] = {}
    unresolved = {"prefs": 0, "datastore": 0, "directory": 0}

    for path, text in sources.items():
        rel = path.relative_to(ROOT).as_posix()

        for m in PREFS_RE.finditer(text):
            name = resolve(m.group(1), path, per_file, global_values)
            if name is None:
                unresolved["prefs"] += 1
                continue
            prefs.setdefault(name, set()).add(rel)

        for m in DATASTORE_DECL_RE.finditer(text):
            tail = text[m.end(): m.end() + 400]
            nm = DATASTORE_NAME_RE.search(tail)
            if not nm:
                unresolved["datastore"] += 1
                continue
            name = resolve(nm.group(1), path, per_file, global_values)
            if name is None:
                unresolved["datastore"] += 1
                continue
            datastores.setdefault(name, set()).add(rel)

        for m in DATASTORE_FILE_RE.finditer(text):
            name = resolve(m.group(1), path, per_file, global_values)
            if name is None:
                unresolved["datastore"] += 1
                continue
            datastores.setdefault(name, set()).add(rel)

        for m in FILES_DIR_RE.finditer(text):
            prefix = text[max(0, m.start() - 120): m.start()]
            if "File(" not in prefix:
                continue
            literal, identifier = m.group(2), m.group(3)
            if literal is not None:
                raw = literal
            else:
                raw = resolve(identifier, path, per_file, global_values)
                if raw is None:
                    unresolved["directory"] += 1
                    continue
            if "$" in raw or "." in raw.split("/")[0]:
                continue
            top = raw.split("/")[0]
            if top:
                directories.setdefault(top, set()).add(rel)

        for m in SQLITE_NAME_RE.finditer(text):
            sqlite.setdefault(m.group(1), set()).add(rel)

    return prefs, datastores, directories, sqlite, unresolved


def parse_registry():
    text = read_text(REGISTRY_FILE)
    entries = [
        {
            "enum": m.group(1),
            "id": m.group(2),
            "module": m.group(3),
            "storage": m.group(4),
        }
        for m in REGISTRY_ENTRY_RE.finditer(text)
    ]
    return entries


def parse_audit():
    text = read_text(AUDIT_FILE)
    return [
        {"name": m.group(1), "kind": m.group(2), "policy": m.group(3), "reason": m.group(4).strip()}
        for m in AUDIT_ENTRY_RE.finditer(text)
    ]


def parse_paths():
    text = read_text(PATHS_FILE)
    dirs: set[str] = set()
    for m in DIR_LIST_RE.finditer(text):
        dirs.update(re.findall(r"\"([^\"]+)\"", m.group(1)))
    vlm = VLM_FILE_RE.search(text)
    return dirs, (vlm.group(1) if vlm else None)


def classify_storage(name: str) -> str:
    """备份表里的 storageName 属于哪一类（用于和源码扫描结果按类对账）。"""
    if name.endswith(".db"):
        return "sqlite"
    if name.endswith(".json"):
        return "file"
    if name.startswith("slide_index_"):
        return "datastore"
    return "prefs"


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser()
    parser.add_argument("--list", action="store_true", help="打印对账明细")
    args = parser.parse_args()

    if not REGISTRY_FILE.is_file() or not AUDIT_FILE.is_file() or not PATHS_FILE.is_file():
        print("找不到备份登记表，脚本路径可能过期了", file=sys.stderr)
        return 1

    registry = parse_registry()
    audit = parse_audit()
    backup_dirs, vlm_file = parse_paths()
    prefs, datastores, directories, sqlite, unresolved = scan_sources()

    if not registry:
        print("SettingsBackupExternalStore 里一个条目都没解析出来，正则过期了", file=sys.stderr)
        return 1

    backup_by_kind: dict[str, set[str]] = {"prefs": set(), "datastore": set(), "sqlite": set(), "file": set()}
    for entry in registry:
        backup_by_kind[classify_storage(entry["storage"])].add(entry["storage"])

    audit_by_kind: dict[str, set[str]] = {"PREFS": set(), "DATASTORE": set(), "DIRECTORY": set(), "SQLITE": set()}
    problems: list[str] = []

    for entry in audit:
        audit_by_kind.setdefault(entry["kind"], set()).add(entry["name"])
        if entry["policy"] == "NEVER" and len(entry["reason"]) < 4:
            problems.append(f"SettingsStorageAudit 里 `{entry['name']}` 是 NEVER 但没有写理由")
        if entry["policy"] not in ("NEVER", "COVERED"):
            problems.append(f"SettingsStorageAudit 里 `{entry['name']}` 的 policy 未知：{entry['policy']}")

    audit_names = [e["name"] for e in audit]
    duplicate_audit = {name for name in audit_names if audit_names.count(name) > 1}
    for name in sorted(duplicate_audit):
        problems.append(f"SettingsStorageAudit 里 `{name}` 重复登记")

    # 两边都登记 = 语义打架：要么备份、要么不备份。
    all_backup_names = set().union(*backup_by_kind.values())
    for name in sorted(all_backup_names & set(audit_names)):
        problems.append(f"`{name}` 同时出现在 SettingsBackupExternalStore 和 SettingsStorageAudit")

    # 可备份存储覆盖的 DataStore 名，允许它同时被标 COVERED 吗？不允许，同上已拦。
    # 可备份存储的物理名不按 kind 再细分：同一个表里既有 prefs 也有 DataStore，
    # 分类交给源码扫描结果，这里只需要“名字出现过”即可。
    allowed_prefs = all_backup_names | audit_by_kind["PREFS"]
    allowed_datastores = all_backup_names | audit_by_kind["DATASTORE"]
    allowed_sqlite = all_backup_names | audit_by_kind["SQLITE"]

    for name, files in sorted(prefs.items()):
        if name not in allowed_prefs:
            problems.append(f"未登记的 SharedPreferences `{name}`（{', '.join(sorted(files))}）")
    for name, files in sorted(datastores.items()):
        if name not in allowed_datastores:
            problems.append(f"未登记的 DataStore `{name}`（{', '.join(sorted(files))}）")
    for name, files in sorted(sqlite.items()):
        if name not in allowed_sqlite:
            problems.append(f"未登记的 SQLite `{name}`（{', '.join(sorted(files))}）")
    for name, files in sorted(directories.items()):
        if name not in backup_dirs and name not in audit_by_kind["DIRECTORY"]:
            problems.append(f"未登记的 filesDir 目录 `{name}/`（{', '.join(sorted(files))}）")

    if args.list:
        print(f"可备份存储 {len(all_backup_names)} 项 / 明确不备份 {len(audit_names)} 项")
        print(f"源码扫描：prefs {len(prefs)} / DataStore {len(datastores)} / 目录 {len(directories)} / SQLite {len(sqlite)}")
        print(f"未解析引用：{unresolved}")
        print(f"备份目录：{', '.join(sorted(backup_dirs))}")
        if vlm_file:
            print(f"云端配置成员：{vlm_file}")

    if problems:
        print("备份登记检查未通过：")
        for problem in problems:
            print(f"  - {problem}")
        print()
        print("修法：可备份的加进 SettingsBackupExternalStore（带 storageName + 实现），")
        print("      不备份的加进 SettingsStorageAudit 并写清可验证的理由。")
        return 1

    print(
        f"备份登记完整：可备份 {len(all_backup_names)} 项，明确不备份 {len(audit_names)} 项，"
        f"源码扫描 prefs {len(prefs)} / DataStore {len(datastores)} / 目录 {len(directories)} / SQLite {len(sqlite)}"
        f"（未解析 {unresolved['prefs'] + unresolved['datastore'] + unresolved['directory']} 处动态引用）"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())

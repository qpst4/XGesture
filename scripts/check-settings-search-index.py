#!/usr/bin/env python3
"""校验设置搜索索引：页级覆盖 + 行级生成物新鲜度。

为什么需要它
-----------
`SettingsSearchIndex.kt` 的**页面表**是手写的（它同时决定 tab 与副标题路径），**行**由
`scripts/gen-settings-search-index.py` 从 Compose 源码生成。两类问题脚本各查一半：

页级（本文件）：
1. 缺页：导航里注册了、索引里没有 → 用户搜不到这个设置页；
2. 死链：索引里有、导航里没注册 → 点结果会撞 `NavDisplay` 的
   `No entry … registered for`（`RegisteredNavEntries` 里是 `IllegalStateException`）；
3. 陈旧：索引里的 `AppNavKey` 在 `AppNavKey.kt` 里已经不存在；
4. tab 错配：索引声称的 tab 的**可达注册集合**里没有该路由 → 切 tab 入栈即崩。
   可达集合按调用图算（`registerMainTabNavEntries` 的 when 分支 → 各 NavEntryBuilder
   函数 → 嵌套调用），不能按文件归属 grep：`extensionNavEntries` 是含 home/floatBall
   的超集，按文件判会把 Home 页误报一片。2026-12-11 T9 启动器搜索闪退即此类。

行级（转交生成器 `--check`）：
4. `SettingsSearchRowsGenerated.kt` 落后于源码 → 新增/改名的设置行搜不到；
5. 已索引页面映射不到屏幕 composable → 该页的行会被静默漏掉。

历史教训：2026-11-30 一次性补过 44 个页面的行，12-02 三个功能提交又各漏一次。原因是
"行"当时也靠手抄，且守卫只查页级。现在行改由生成器接管，漏行会在下面第 4 条被拦下。

缺页/忽略名单只针对**无参路由**（`data object`）：带参路由通常是 picker / 槽位配置，
脱离上下文单独打开没有意义，见 `IGNORED_ROUTES`。例外：参数可静态确定的组件详情页
（如 T9 → `BuiltinComponentDetail("app_launcher")`）允许进索引，陈旧校验认 `data class` 声明。

用法
----
    python scripts/check-settings-search-index.py     # 有问题 exit 1
    python scripts/check-settings-search-index.py --list   # 顺带打印收录的页面数
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NAV_DIR = ROOT / "app" / "src" / "main" / "java" / "com" / "slideindex" / "app" / "ui" / "navigation"
SEARCH_DIR = ROOT / "app" / "src" / "main" / "java" / "com" / "slideindex" / "app" / "ui" / "search"
INDEX_FILE = SEARCH_DIR / "SettingsSearchIndex.kt"
GENERATED_FILE = SEARCH_DIR / "SettingsSearchRowsGenerated.kt"
OVERRIDES_FILE = SEARCH_DIR / "SettingsSearchRowOverrides.kt"
RES_DIR = ROOT / "app" / "src" / "main" / "res"
GENERATOR = ROOT / "scripts" / "gen-settings-search-index.py"

# 索引只存资源 id，运行时 `resources.getString(id)` 不带格式化参数。带位置参数的资源
# （`%1$d` / `%1$s`）进索引后会把占位符原样显示给用户，所以一律不许进。
PLACEHOLDER_RE = re.compile(r"%\d+\$")

# 不进索引的路由：键 → 为什么。
# 这些都是流程内页面（选谁 / 选哪个动作 / 编辑草稿 / 结果详情），给它们一条搜索结果没有意义：
# 用户不会搜"选哪个应用"，而搜到了也没法脱离当时的上下文打开。
_FLOW_PAGES = (
    "ActivityShortcutAddFile",
    "ActivityShortcutAddImage",
    "ActivityShortcutPickApp",
    "ActivityShortcutPickAppShortcut",
    "ActivityShortcutPickAppShortcutPresets",
    "ActivityShortcutPickShell",
    "ClipboardFloatBlacklistPick",
    "ClipboardLsposedWhitelistPick",
    "ExtensionBackTapActionMyShortcuts",
    "ExtensionBackTapActionPick",
    "ExtensionBackTapActionPickApp",
    "ExtensionBackTapActionPresetShortcuts",
    "FileSharePickApp",
    "FloatBallGestureAppPick",
    "FloatBallSearchEnginePresetPicker",
    "HomeCornerGestureInnerZoneActionPick",
    "HomeCornerGestureInnerZoneMyShortcuts",
    "HomeCornerGestureInnerZonePickApp",
    "HomeCornerGestureInnerZonePresetShortcuts",
    "HomeExcludedAppsPick",
    "HomePreviousAppBlacklistPick",
    "LauncherAutoFillBlacklistPick",
    "HoneycombLauncherAdd",
    "HoneycombLauncherMyShortcuts",
    "HoneycombLauncherPickApp",
    "HoneycombLauncherPresetShortcuts",
    "HomeIndexCustomization",
    "HomeIndexCustomizationPickShortcut",
    "HomeIndexCustomizationPickApp",
    "OtpBlockedAppsPick",
    "SearchPanelPinnedActionMyShortcuts",
    "SearchPanelPinnedActionPick",
    "SearchPanelPinnedActionPickApp",
    "SearchPanelPinnedActionPresetShortcuts",
    "ShakeGestureBlacklistPick",
    "ShakeIndependentAppPick",
    "TranslateAppPicker",
)
# 调试/结果页，不是设置项。
_DEBUG_PAGES = (
    "ShellCommandResult",
)

IGNORED_ROUTES: dict[str, str] = {
    **dict.fromkeys(_FLOW_PAGES, "选择/编辑流程页，脱离上下文打开没有意义"),
    **dict.fromkeys(_DEBUG_PAGES, "调试/结果页，不是设置项"),
    "AppLauncherSettings": "T9 搜索落库组件详情页（BuiltinComponentDetail），本路由仅行动详情等内部跳转用",
    "NotificationCenterSettings": "搜索落库组件详情页（BuiltinComponentDetail），本路由仅行动详情等内部跳转用",
    "RunningStatusSettings": "搜索落库组件详情页（BuiltinComponentDetail），本路由仅行动详情等内部跳转用",
    "HotNews": "热榜页由扩展 hub 入口进入；搜索「热点资讯」落库组件详情页",
}

ENTRY_RE = re.compile(r"(?:hiltEntry|entry)<AppNavKey\.(\w+)>")
INDEX_RE = re.compile(
    r"page\(\s*R\.string\.\w+,\s*MainBottomNavDestination\.\w+,\s*AppNavKey\.(\w+)"
)
OBJECT_RE = re.compile(r"@Serializable\s+data\s+object\s+(\w+)\s*:\s*AppNavKey")
# 参数可静态确定的详情页（索引里以 AppNavKey.X(常量) 出现）也是合法路由声明。
CLASS_RE = re.compile(r"@Serializable\s+data\s+class\s+(\w+)\s*\(")


def nav_sources() -> str:
    return "\n".join(
        p.read_text(encoding="utf-8", errors="replace")
        for p in sorted(NAV_DIR.glob("*.kt"))
    )


def check_generated() -> int:
    """转交生成器：行是否最新、页面是否都能映射到屏幕。"""
    result = subprocess.run(
        [sys.executable, str(GENERATOR), "--check"],
        cwd=str(ROOT),
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    return result.returncode


def indexed_string_resources() -> set[str]:
    """索引里出现过的全部字符串资源（页面标题 + 生成行 + 手工行）。"""
    names: set[str] = set()
    for path in (INDEX_FILE, GENERATED_FILE, OVERRIDES_FILE):
        if path.is_file():
            names |= set(re.findall(r"R\.string\.(\w+)", path.read_text(encoding="utf-8")))
    return names


def localized_values() -> dict[str, list[tuple[str, str]]]:
    """资源名 → [(限定目录, 文案)]，只扫 strings*.xml。"""
    values: dict[str, list[tuple[str, str]]] = {}
    for folder in sorted(RES_DIR.glob("values*")):
        for path in folder.glob("strings*.xml"):
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError:
                continue
            for node in root.iter("string"):
                name = node.get("name")
                if name:
                    values.setdefault(name, []).append((folder.name, (node.text or "").strip()))
    return values


def check_placeholders() -> list[str]:
    """索引里不允许出现带位置参数的格式串（会原样显示 `%1$d`）。"""
    values = localized_values()
    broken: list[str] = []
    for name in sorted(indexed_string_resources()):
        for folder, text in values.get(name, []):
            if PLACEHOLDER_RE.search(text):
                broken.append(f"{name}（{folder}：{text}）")
                break
    return broken


INDEX_TAB_RE = re.compile(
    r"page\(\s*R\.string\.\w+,\s*MainBottomNavDestination\.(\w+),\s*AppNavKey\.(\w+)"
)
FUNC_DEF_RE = re.compile(r"fun\s+NavEntryBuilder\.(\w+)\s*\(")
CALL_RE = re.compile(r"\b(\w+NavEntr(?:ies|y))\s*\(")
TAB_BRANCH_RE = re.compile(r"MainBottomNavDestination\.(\w+)\s*->")


def _strip_noise(src: str) -> str:
    """去掉注释与字符串字面量，避免其中的花括号干扰函数体配平。"""
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.DOTALL)
    src = re.sub(r"//[^\n]*", "", src)
    src = re.sub(r'"(?:\\.|[^"\\])*"', '""', src)
    return src


def _brace_block(src: str, start: int) -> str:
    """从 start 之后第一个 '{' 起做花括号配平，返回块内文本。"""
    i = src.find("{", start)
    if i < 0:
        return ""
    depth = 0
    for j in range(i, len(src)):
        if src[j] == "{":
            depth += 1
        elif src[j] == "}":
            depth -= 1
            if depth == 0:
                return src[i + 1 : j]
    return ""


def nav_call_graph() -> tuple[dict[str, str], dict[str, set[str]]]:
    """NavEntryBuilder 函数体 + 每个 tab 的根调用集合（按调用图，不按文件归属）。"""
    bodies: dict[str, str] = {}
    for path in sorted(NAV_DIR.glob("*.kt")):
        src = _strip_noise(path.read_text(encoding="utf-8", errors="replace"))
        for m in FUNC_DEF_RE.finditer(src):
            bodies[m.group(1)] = _brace_block(src, m.end())

    roots: dict[str, set[str]] = {}
    host = bodies.get("registerMainTabNavEntries", "")
    when_idx = host.find("when (destination)")
    common = set(CALL_RE.findall(host[:when_idx])) if when_idx >= 0 else set()
    for m in TAB_BRANCH_RE.finditer(host):
        roots[m.group(1)] = common | set(CALL_RE.findall(_brace_block(host, m.end())))
    return bodies, roots


def tab_reachable_keys() -> dict[str, set[str]]:
    bodies, roots = nav_call_graph()
    registered_in = {name: set(ENTRY_RE.findall(body)) for name, body in bodies.items()}
    calls = {name: set(CALL_RE.findall(body)) - {name} for name, body in bodies.items()}
    reachable: dict[str, set[str]] = {}
    for tab, root_calls in roots.items():
        seen: set[str] = set()
        stack = list(root_calls)
        keys: set[str] = set()
        while stack:
            fn = stack.pop()
            if fn in seen:
                continue
            seen.add(fn)
            keys |= registered_in.get(fn, set())
            stack.extend(calls.get(fn, set()) - seen)
        reachable[tab] = keys
    return reachable


def check_tab_mismatch() -> list[str]:
    """索引页声称的 tab 必须真的注册了该路由（否则切 tab 入栈即崩）。"""
    reachable = tab_reachable_keys()
    index_text = INDEX_FILE.read_text(encoding="utf-8", errors="replace")
    broken: list[str] = []
    for tab, key in INDEX_TAB_RE.findall(index_text):
        if key not in reachable.get(tab, set()):
            broken.append(f"{key}（索引标 {tab}，该 tab 可达集合里没有）")
    return sorted(set(broken))


def main() -> int:
    # Windows 控制台默认 GBK：不显式改成 UTF-8 会把中文提示打成乱码。
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser()
    parser.add_argument("--list", action="store_true", help="打印收录页数")
    args = parser.parse_args()

    if not INDEX_FILE.is_file():
        print(f"索引文件不存在: {INDEX_FILE}", file=sys.stderr)
        return 1

    nav = nav_sources()
    registered = set(ENTRY_RE.findall(nav))
    nav_key_text = (NAV_DIR / "AppNavKey.kt").read_text(encoding="utf-8")
    objects = set(OBJECT_RE.findall(nav_key_text))
    classes = set(CLASS_RE.findall(nav_key_text))
    index_text = INDEX_FILE.read_text(encoding="utf-8")
    indexed = set(INDEX_RE.findall(index_text))

    routable = registered & objects
    missing = sorted(routable - indexed - set(IGNORED_ROUTES))
    dangling = sorted(indexed - registered)
    stale = sorted(indexed - objects - classes)
    stale_ignores = sorted(set(IGNORED_ROUTES) - routable)

    if missing:
        print("缺页：以下路由在导航里注册了，但索引里没有（用户搜不到）")
        for key in missing:
            print(f"  - {key}")
        print()
    if dangling:
        print("死链：以下路由在索引里，但没有任何 tab 注册（点结果会崩）")
        for key in dangling:
            print(f"  - {key}")
        print()
    if stale:
        print("陈旧：以下路由在索引里，但 AppNavKey.kt 里已不存在")
        for key in stale:
            print(f"  - {key}")
        print()
    if stale_ignores:
        print("忽略名单过期：以下路由已不存在或无参，可以从 IGNORED_ROUTES 删掉")
        for key in stale_ignores:
            print(f"  - {key}")
        print()

    tab_broken = check_tab_mismatch()
    if tab_broken:
        print("tab 错配：以下索引页声称的 tab 没有注册该路由（点结果会崩）")
        for item in tab_broken:
            print(f"  - {item}")
        print("  处理：把索引行的 tab 改成路由实际注册的 tab，或在声称的 tab 补注册。")
        print()

    if args.list:
        print(f"收录页面：{len(indexed)}")
        for key in sorted(indexed):
            print(f"  - {key}")

    broken_titles = check_placeholders()
    if broken_titles:
        print("格式串污染：以下索引项的文案带位置参数，运行时会把 %1$d 原样显示")
        for item in broken_titles:
            print(f"  - {item}")
        print("  处理：带参数的 stringResource 视为动态标题；需要可搜就新增一条无参文案。")
        print()

    generated_ok = check_generated() == 0
    print()
    print(
        f"注册路由 {len(registered)} / 无参可路由 {len(routable)} / "
        f"已收录 {len(indexed)} / 显式忽略 {len(IGNORED_ROUTES)}"
    )
    page_level_ok = not (missing or dangling or stale or stale_ignores or tab_broken)
    if not page_level_ok:
        print("页级检查未通过：请在 SettingsSearchIndex.kt 的页面表里增删对应行或修正 tab。")
    return 0 if (page_level_ok and generated_ok and not broken_titles) else 1


if __name__ == "__main__":
    sys.exit(main())

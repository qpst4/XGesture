#!/usr/bin/env python3
"""校验「设置搜索索引」覆盖了导航里注册的全部无参设置页。

为什么需要它
-----------
索引（`SettingsSearchIndex.kt`）是人工维护的静态表。`R.string` 改名会编译失败，但**新增页面
忘了加索引不会有任何报错**——用户只是搜不到。这个脚本把四类问题列出来：

1. 缺页：导航里注册了、索引里没有 → 用户搜不到这个设置页；
2. 死链：索引里有、导航里没注册 → 点结果会撞 `NavDisplay` 的
   `No entry … registered for`（`RegisteredNavEntries` 里是 `IllegalStateException`）；
3. 陈旧：索引里的 `AppNavKey` 在 `AppNavKey.kt` 里已经不存在（编译期也会报，这里给一行提示）；
4. 零行：索引里有这个页面、但一条 `row(` 都没有 → 只能搜到页面名，页面里的设置项全搜不到。
   数据/列表页允许零行，但必须显式写进 `ROW_LESS_PAGES`；新页面漏登记行会直接失败。

只校验**无参路由**（`data object`）：带参路由是 picker / 详情 / 槽位配置，脱离上下文单独打开
没有意义，本来就不进索引，见 `IGNORED_ROUTES`。

用法
----
    python scripts/check-settings-search-index.py          # 有问题 exit 1
    python scripts/check-settings-search-index.py --list   # 顺带打印收录的页面数
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NAV_DIR = ROOT / "app" / "src" / "main" / "java" / "com" / "slideindex" / "app" / "ui" / "navigation"
INDEX_FILE = (
    ROOT
    / "app"
    / "src"
    / "main"
    / "java"
    / "com"
    / "slideindex"
    / "app"
    / "ui"
    / "search"
    / "SettingsSearchIndex.kt"
)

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
    "CompositePresetActionPick",
    "ExtensionBackTapActionMyShortcuts",
    "ExtensionBackTapActionPick",
    "ExtensionBackTapActionPickApp",
    "ExtensionBackTapActionPresetShortcuts",
    "FileSharePickApp",
    "FloatBallSearchEnginePresetPicker",
    "HomeCornerGestureInnerZoneActionPick",
    "HomeCornerGestureInnerZoneMyShortcuts",
    "HomeCornerGestureInnerZonePickApp",
    "HomeCornerGestureInnerZonePresetShortcuts",
    "HomeExcludedAppsPick",
    "HomePreviousAppBlacklistPick",
    "HoneycombLauncherAdd",
    "HoneycombLauncherMyShortcuts",
    "HoneycombLauncherPickApp",
    "HoneycombLauncherPresetShortcuts",
    "OtpBlockedAppsPick",
    "ShakeGestureBlacklistPick",
    "ShakeIndependentAppPick",
    "TranslateAppPicker",
)
# 调试/结果页，不是设置项。
_DEBUG_PAGES = (
    "ExtensionShortcutTest",
    "ShellCommandResult",
)
# 允许「一条 row 都没有」的页面：行是运行期数据（列表/详情/网格）或纯输入表单，
# 没有可静态登记的标题。新增页面如果确实属于这一类，把 nav key 加到这里并写清原因；
# 否则补 row —— 漏登记行不会编译失败，只会让用户搜不到。
ROW_LESS_PAGES: dict[str, str] = {
    # 运行期数据列表 / 网格
    "ActionCenter": "内置动作网格，条目来自动作目录",
    "ClipboardFloatBlacklist": "应用黑名单列表",
    "ClipboardLsposedWhitelist": "应用白名单列表",
    "ExtensionDiagnosticLogs": "日志列表",
    "ExtensionFreezer": "冰箱应用网格",
    "ExtensionFreezerApps": "冰箱应用选择列表",
    "ExtensionLauncherShortcutMenu": "桌面长按菜单项列表",
    "GlobalIconLibrary": "图标库网格",
    "HolographicLauncherApps": "全息球应用列表",
    "HomeHiddenApps": "隐藏应用列表",
    "HomePreviousAppBlacklist": "上一应用黑名单列表",
    "IconThemeSettings": "图标包列表",
    "LinkDispatchHistory": "跳转记录流水",
    "LinkExtractionRules": "提取规则卡片列表",
    "MacroList": "宏列表",
    "MessageReminderAllowedApps": "应用列表",
    "MessageReminderDndApps": "应用列表",
    "NotificationFilterRules": "过滤规则列表",
    "NotificationFilterSettings": "过滤设置入口列表",
    "NotificationHub": "消息总览（入口卡片随状态变化）",
    "OtpBlockedApps": "应用列表",
    "OtpRecords": "验证码记录列表",
    "QuickLauncher": "快速启动器面板列表",
    "QuickWheelList": "快捷轮盘列表",
    "SearchPanelAppSearch": "应用网格（行是应用名）",
    "SearchPanelPinnedApps": "固定应用勾选列表（行是应用名）",
    "ShareImageOcrHistory": "长图识别历史列表",
    "ShakeGestureBlacklist": "应用列表",
    "ShakeIndependentAppSettings": "应用列表",
    # 纯输入表单 / 选择页
    "CloudTranslateSettings": "自定义翻译接口表单（全是输入框）",
    "FloatBallSearchEnginePreviewSort": "排序预览页，无可登记的设置行",
    "FvCustomGesture": "自定义手势数据页",
    "HomeFreeWindowMode": "启动模式单选页",
    "HomeTriggerCollection": "触钮集合编辑页（条目是触发钮）",
    "HomeTriggerCollectionLandscape": "触钮集合编辑页（横屏）",
    "ShakeIndependentSensitivity": "灵敏度滑条页（单值）",
    "ShakeLockScreenSettings": "锁屏动作选择页",
    # 说明性页面
    "ExtensionPrivacy": "隐私政策正文",
    "ExtensionThirdPartyNotices": "第三方开源许可正文",
}

IGNORED_ROUTES: dict[str, str] = {
    **dict.fromkeys(_FLOW_PAGES, "选择/编辑流程页，脱离上下文打开没有意义"),
    **dict.fromkeys(_DEBUG_PAGES, "调试/结果页，不是设置项"),
}

ENTRY_RE = re.compile(r"(?:hiltEntry|entry)<AppNavKey\.(\w+)>")
INDEX_RE = re.compile(
    r"page\(\s*R\.string\.\w+,\s*MainBottomNavDestination\.\w+,\s*AppNavKey\.(\w+)"
)
ROW_RE = re.compile(r"row\(\s*R\.string\.\w+")
PAGE_LINE_RE = re.compile(
    r"^\s*page\(\s*R\.string\.\w+,\s*MainBottomNavDestination\.\w+,\s*AppNavKey\.(\w+)"
)
OBJECT_RE = re.compile(r"@Serializable\s+data\s+object\s+(\w+)\s*:\s*AppNavKey")


def row_counts(index_text: str) -> dict[str, int]:
    """每个页面登记了多少条 row；页面以 `page(` 行开头，行只出现在页面块内。"""
    counts: dict[str, int] = {}
    current: str | None = None
    for line in index_text.splitlines():
        match = PAGE_LINE_RE.match(line)
        if match:
            current = match.group(1)
            counts.setdefault(current, 0)
        elif current is not None and ROW_RE.search(line):
            counts[current] += 1
    return counts


def nav_sources() -> str:
    return "\n".join(
        p.read_text(encoding="utf-8", errors="replace")
        for p in sorted(NAV_DIR.glob("*.kt"))
    )


def main() -> int:
    # Windows 控制台默认 GBK：不显式改成 UTF-8 会把中文提示打成乱码。
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if not INDEX_FILE.is_file():
        print(f"索引文件不存在: {INDEX_FILE}", file=sys.stderr)
        return 1

    nav = nav_sources()
    registered = set(ENTRY_RE.findall(nav))
    objects = set(OBJECT_RE.findall((NAV_DIR / "AppNavKey.kt").read_text(encoding="utf-8")))
    index_text = INDEX_FILE.read_text(encoding="utf-8")
    indexed = set(INDEX_RE.findall(index_text))

    routable = registered & objects
    missing = sorted(routable - indexed - set(IGNORED_ROUTES))
    dangling = sorted(indexed - registered)
    stale = sorted(indexed - objects)
    counts = row_counts(index_text)
    zero_row = sorted(key for key, count in counts.items() if count == 0)
    zero_row_unallowed = [key for key in zero_row if key not in ROW_LESS_PAGES]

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
    if zero_row_unallowed:
        print("零行：以下页面在索引里，但一条 row 都没有（页面能搜到、设置项搜不到）")
        for key in zero_row_unallowed:
            print(f"  - {key}")
        print("  数据/列表页请把 nav key 加进 ROW_LESS_PAGES 并写清原因；否则补 row。")
        print()

    row_total = sum(counts.values())
    print(
        f"注册路由 {len(registered)} / 无参可路由 {len(routable)} / "
        f"已收录 {len(indexed)} / 显式忽略 {len(IGNORED_ROUTES)} / "
        f"行条目 {row_total} / 零行页 {len(zero_row)}（允许 {len(ROW_LESS_PAGES)}）"
    )
    return 1 if (missing or dangling or stale or zero_row_unallowed) else 0


if __name__ == "__main__":
    sys.exit(main())

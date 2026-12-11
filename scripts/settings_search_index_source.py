#!/usr/bin/env python3
"""设置搜索索引的源码抽取库。

为什么存在
----------
索引（`SettingsSearchIndex.kt`）过去是手工维护的 634 行 `row(...)`。手抄必然腐烂：
2026-11-30 刚补过 44 个页面，12-02 三个功能提交又各漏一次。这里把"页面里的设置行"从
Compose 源码里抽出来，改由脚本生成（见 `gen-settings-search-index.py`）。

做法（只做语法，不做类型解析）
------------------------------
1. 导航：从 `navigation/*.kt` 的 `hiltEntry<AppNavKey.X> { ... }` 里取它调用的
   `XxxScreen(...)`，得到「路由 → 屏幕 composable」；
2. 屏幕：在源码里找到该 composable 的函数体（括号配对，跳过字符串与注释）；
3. 行：函数体里对「行组件」的调用，取它的 `title` 实参；`title` 是
   `stringResource(R.string.x)` / `R.string.x` / 文件内 `val` 别名时能解析，其余算动态标题；
4. 排除：调用链上任意一层是弹窗 / BottomSheet / Popup 的行不算设置行。

行组件按命名约定识别（`*Row` / `*Preference` / `BasicComponent`）：这样做不用全仓扫函数定义
（那要 10s 级开销，pre-commit 扛不住），代价是布局容器类要显式写进 `ROW_COMPONENT_DENY`。
新增行组件只要按约定命名就会被自动认到。
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP_SRC = ROOT / "app" / "src" / "main" / "java"
FEATURE_SRC = sorted((ROOT / "feature").glob("*/src/main/java"))
NAV_DIR = APP_SRC / "com" / "slideindex" / "app" / "ui" / "navigation"
INDEX_FILE = APP_SRC / "com" / "slideindex" / "app" / "ui" / "search" / "SettingsSearchIndex.kt"
GENERATED_FILE = APP_SRC / "com" / "slideindex" / "app" / "ui" / "search" / "SettingsSearchRowsGenerated.kt"
OVERRIDES_FILE = APP_SRC / "com" / "slideindex" / "app" / "ui" / "search" / "SettingsSearchRowOverrides.kt"
# 允许"整页零行"的清单：生成器报出的零行页必须登记在这里，登记了却没零行也算过期。
ROW_LESS_FILE = ROOT / "scripts" / "settings-search-row-less.txt"

# 行组件的命名约定：凡 `*Row` / `*Preference` / BasicComponent 都先按行候选，再由
# ROW_COMPONENT_DENY 剔掉布局容器（TabRow / FlowRow 这类不是设置行）。
ROW_COMPONENT_RE = re.compile(r"^(?:\w+Row|\w+Preference|BasicComponent)$")
# 这些不是设置行：布局容器 / 列表实现 / 对话框动作行。
ROW_COMPONENT_DENY = {
    "FlowRow",
    "TabRow",
    "isTimelineRow",
    "setAppsPerRow",
    "AppPickerTabRow",
    "SearchResultRow",
    "NotificationHistoryRow",
    "MacroPickerRow",
    "MiuixDialogActionsRow",
    "MiuixGlassSegmentedTabRow",
    "GestureActionPickerLazyItems",
}
# 调用链上出现这些名字，说明这一行在弹窗 / 抽屉里，不是页面上的设置行。
EXCLUDED_ANCESTOR_RE = re.compile(r"(?i)(dialog|sheet|popup|dropdownmenu)")

VAL_RE = re.compile(r"\bval\s+(\w+)\s*(?::\s*[\w<>?.\s]+)?=\s*(stringResource\(\s*R\.string\.\w+[^)]*\)|R\.string\.\w+)")
STRING_RES_IN_EXPR_RE = re.compile(r"R\.string\.(\w+)")


@dataclass
class ScreenSource:
    name: str
    path: Path
    text: str
    masked: str
    fun_start: int
    body_start: int
    body_end: int
    pairs: dict[int, int] = field(default_factory=dict)
    vals: dict[str, str] = field(default_factory=dict)
    # 同文件里的其它函数：很多设置页把内容拆到 `XxxCardItems()` / `XxxContent()`，只扫屏幕函数体会漏。
    file_functions: dict[str, tuple[int, int]] = field(default_factory=dict)


def iter_sources():
    for base in [APP_SRC, *FEATURE_SRC]:
        for path in base.rglob("*.kt"):
            yield path


def mask(text: str) -> str:
    """把字符串/字符字面量与注释替换成空格，长度不变，便于做括号配对与结构匹配。"""
    out = list(text)
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            j = n if j < 0 else j
            for k in range(i, j):
                out[k] = " "
            i = j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            for k in range(i, j):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            for k in range(i, j):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    j += 1
                    break
                j += 1
            for k in range(i, j):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif c == "'":
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == "'":
                    j += 1
                    break
                j += 1
            for k in range(i, j):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        else:
            i += 1
    return "".join(out)


def bracket_pairs(masked: str) -> dict[int, int]:
    pairs: dict[int, int] = {}
    stack: list[tuple[str, int]] = []
    opening = {"(": ")", "{": "}", "[": "]"}
    closing = {")": "(", "}": "{", "]": "["}
    for i, c in enumerate(masked):
        if c in opening:
            stack.append((c, i))
        elif c in closing:
            while stack and stack[-1][0] != closing[c]:
                stack.pop()
            if stack:
                _, start = stack.pop()
                pairs[start] = i
                pairs[i] = start
    return pairs


def call_name_before(masked: str, pos: int, pairs: dict[int, int] | None = None) -> str | None:
    """从 `pos`（某个 `(` 或 `{`）往回找调用名。

    尾随 lambda 的 `{` 前面是 `)`，此时先跳到配对的 `(` 再取调用名 —— 否则
    `MiuixBottomSheet(...) { ... }` 里的行会被当成页面上的设置行。
    """
    j = pos - 1
    while j >= 0 and masked[j] in " \t\r\n":
        j -= 1
    if j >= 0 and masked[j] == ")":
        open_paren = (pairs or {}).get(j)
        if open_paren is None:
            return None
        end = open_paren
        j = open_paren - 1
        while j >= 0 and masked[j] in " \t\r\n":
            j -= 1
        end = j + 1
        while j >= 0 and (masked[j].isalnum() or masked[j] in "_."):
            j -= 1
        name = masked[j + 1:end]
        return name.rsplit(".", 1)[-1] if name else None
    end = j + 1
    while j >= 0 and (masked[j].isalnum() or masked[j] in "_."):
        j -= 1
    name = masked[j + 1:end]
    return name.rsplit(".", 1)[-1] if name else None


def enclosing_calls(masked: str, pairs: dict[int, int], pos: int) -> list[str]:
    """自内向外收集包住 `pos` 的调用名。

    必须取"所有包围该位置的括号里最内层的那一个"，不能取"最近的一个括号"：
    光标前面常有一个已经闭合的兄弟 block（`item { ... }` 之后的下一个 `item`），
    按"最近"取到它就会提前结束，弹窗里的行因此会被误判成页面行。
    """
    opens = [
        start
        for start, close in pairs.items()
        if start < pos < close and masked[start] in "({"
    ]
    opens.sort(reverse=True)
    names: list[str] = []
    for start in opens:
        name = call_name_before(masked, start, pairs)
        if name:
            names.append(name)
    return names


def _matching_paren(text: str, open_paren: int) -> int | None:
    pairs = bracket_pairs(text)
    return pairs.get(open_paren)


def _string_resource_of(masked_expr: str, text_expr: str) -> str | None:
    """从 `title = ...` 的表达式里取 `R.string.x`。

    只接受**无额外实参**的 `stringResource(R.string.x)`：带参数的是格式串，
    索引里只存资源 id，运行时 `getString(id)` 不带参会把 `%1$d` 原样显示出来。
    """
    if "pluralStringResource" in masked_expr:
        return None
    call = re.search(r"stringResource\s*\(", masked_expr)
    if call is None:
        hit = STRING_RES_IN_EXPR_RE.search(text_expr)
        return hit.group(1) if hit else None
    open_paren = call.end() - 1
    close = _matching_paren(masked_expr, open_paren)
    if close is None:
        return None
    pairs = bracket_pairs(masked_expr)
    args = [masked_expr[start:end].strip() for start, end in top_level_arg_spans(masked_expr, pairs, open_paren)]
    if len([a for a in args if a]) > 1:
        return None
    hit = STRING_RES_IN_EXPR_RE.search(text_expr[open_paren:close])
    return hit.group(1) if hit else None


def resolve_title(text: str, overlay: str, vals: dict[str, str]) -> str | None:
    m = re.match(r"\s*(?:\w+\s*=\s*)?", overlay)
    expr_masked = overlay[m.end():].strip() if m else overlay.strip()
    expr_text = text[m.end():].strip() if m else text.strip()
    hit = _string_resource_of(expr_masked, expr_text)
    if hit:
        return hit
    if re.fullmatch(r"\w+", expr_masked):
        return vals.get(expr_masked)
    return None


def top_level_arg_spans(masked: str, pairs: dict[int, int], open_paren: int) -> list[tuple[int, int]]:
    """把 `(...)` 里按顶层逗号切开的实参区间列出来。"""
    close = pairs[open_paren]
    spans: list[tuple[int, int]] = []
    depth = 0
    start = open_paren + 1
    i = open_paren + 1
    while i < close:
        c = masked[i]
        if c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
        elif c == "," and depth == 0:
            spans.append((start, i))
            start = i + 1
        i += 1
    spans.append((start, close))
    return spans


def index_page_keys() -> list[tuple[str, str, str | None]]:
    """从手写的 SettingsSearchIndex.kt 读「页面标题资源 → 路由 → rowsKey」，保持表格顺序。

    rowsKey：落地页与设置页分离时（如 T9 组件详情），设置行按 rowsKey 的屏幕抽取。
    """
    text = INDEX_FILE.read_text(encoding="utf-8")
    masked = mask(text)
    pairs = bracket_pairs(masked)
    out: list[tuple[str, str, str | None]] = []
    for m in re.finditer(r"\bpage\s*\(", masked):
        open_paren = m.end() - 1
        close = pairs.get(open_paren)
        if close is None:
            continue
        span = text[open_paren + 1:close]
        tm = re.search(r"R\.string\.(\w+)", span)
        km = re.search(r"AppNavKey\.(\w+)", span)
        if not tm or not km:
            continue
        rm = re.search(r"rowsKey\s*=\s*AppNavKey\.(\w+)", span)
        out.append((tm.group(1), km.group(1), rm.group(1) if rm else None))
    return out


def nav_screen_map() -> dict[str, str]:
    """路由 → 该路由 entry 里调用的屏幕 composable。"""
    nav_text = "\n".join(p.read_text(encoding="utf-8", errors="replace") for p in sorted(NAV_DIR.glob("*.kt")))
    result: dict[str, str] = {}
    for m in re.finditer(r"(?:hiltEntry|entry)<AppNavKey\.(\w+)>\s*\{", nav_text):
        body = nav_text[m.end(): m.end() + 8000]
        sm = re.search(r"\b(\w+Screen)\s*\(", body)
        if sm:
            result[m.group(1)] = sm.group(1)
    return result


def screen_sources() -> dict[str, ScreenSource]:
    """屏幕 composable 名 → 它的定义位置（含函数体）。同名多处时取第一处。

    两遍扫描：先用便宜的正则在全部源码里找出 `XxxScreen(` 的定义文件（不解码字符串/注释），
    再只对命中的那批文件（约 130 个）做 mask + 括号配对。全量 mask 太慢（约 10s），
    这条路径要跑在 pre-commit 上。
    """
    fun_re = re.compile(r"\bfun\s+(?:<[^>]+>\s*)?(?:[\w.<>?, ]+\.)?(\w+Screen)\s*\(")
    any_fun_re = re.compile(r"\bfun\s+(?:<[^>]+>\s*)?(?:[\w.<>?, ]+\.)?(\w+)\s*\(")
    screen_files: dict[str, Path] = {}
    for path in iter_sources():
        try:
            text = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            text = path.read_text(encoding="utf-8", errors="replace")
        for name in fun_re.findall(text):
            screen_files.setdefault(name, path)

    sources: dict[str, ScreenSource] = {}
    for path in set(screen_files.values()):
        try:
            text = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            text = path.read_text(encoding="utf-8", errors="replace")
        masked = mask(text)
        pairs = bracket_pairs(masked)
        file_functions: dict[str, tuple[int, int]] = {}
        starts: dict[str, int] = {}
        for m in any_fun_re.finditer(masked):
            name = m.group(1)
            open_paren = masked.find("(", m.end() - 1)
            if open_paren < 0 or open_paren not in pairs:
                continue
            body_start = masked.find("{", pairs[open_paren])
            if body_start < 0:
                continue
            body_end = pairs.get(body_start, -1)
            if body_end < 0:
                continue
            file_functions.setdefault(name, (body_start, body_end))
            starts.setdefault(name, m.start())
        for name, path_of_name in screen_files.items():
            if path_of_name != path or name in sources or name not in file_functions:
                continue
            body_start, body_end = file_functions[name]
            masked_body = masked[body_start:body_end]
            text_body = text[body_start:body_end]
            vals: dict[str, str] = {}
            for vm in VAL_RE.finditer(masked_body):
                # 只收"无额外实参"的别名；`val t = stringResource(R.string.x, n)` 是格式串，
                # 记进 vals 会让行标题带上 `%1$d`。
                res = _string_resource_of(vm.group(2), text_body[vm.start(2):vm.end(2)])
                if res:
                    vals[vm.group(1)] = res
            sources[name] = ScreenSource(
                name=name,
                path=path,
                text=text,
                masked=masked,
                fun_start=starts[name],
                body_start=body_start,
                body_end=body_end,
                pairs=pairs,
                vals=vals,
                file_functions=file_functions,
            )
    return sources


# 行组件按名字判：`*Row` / `*Preference` / BasicComponent，再减去布局容器类。
# 不再全仓扫函数定义——那是 10s 级开销，pre-commit 扛不住。命名不规范的组件按约定改名，
# 或显式加进 ROW_COMPONENT_DENY。
def is_row_component(name: str) -> bool:
    return bool(ROW_COMPONENT_RE.match(name)) and name not in ROW_COMPONENT_DENY


# 不是设置项的字符串：状态文案 / 进度提示。它们偶尔也以 `title =` 的形式出现在行里，
# 但让用户搜到"正在刷新"没有意义。
ROW_MUTE = {
    "cloud_backup_refreshing",
    "cloud_storage_not_configured",
}


@dataclass
class PageRows:
    key: str
    screen: str | None
    path: Path | None
    rows: list[str] = field(default_factory=list)
    dynamic: list[tuple[int, str]] = field(default_factory=list)
    # 命中但因为在弹窗 / 抽屉里被排除的标题：给"清理旧索引"用，不进生成结果。
    dialog_excluded: list[str] = field(default_factory=list)


def extract_page_rows(key: str, screen: str | None, sources: dict[str, ScreenSource]) -> PageRows:
    result = PageRows(key=key, screen=screen, path=None)
    if not screen or screen not in sources:
        return result
    src = sources[screen]
    result.path = src.path
    pairs = src.pairs
    call_re = re.compile(r"\b(\w+)\s*\(")
    # 同文件的 helper composable 也要进去：很多页面把内容拆到 `XxxCardItems()` / `XxxContent()`。
    worklist: list[tuple[int, int, int]] = [(src.body_start, src.body_end, 0)]
    visited: set[str] = {screen}
    while worklist:
        body_start, body_end, depth = worklist.pop()
        for m in call_re.finditer(src.masked, body_start, body_end):
            name = m.group(1)
            open_paren = m.end() - 1
            if open_paren not in pairs:
                continue
            ancestors = enclosing_calls(src.masked, pairs, m.start())
            # `XxxScreen(` 的 `{` 是函数体本身，不是"行在某个弹窗里"；不排除它会把整页清空
            # （`ShareSheetSettingsScreen` 的名字里就带 Sheet）。
            in_dialog = any(
                EXCLUDED_ANCESTOR_RE.search(a)
                for a in ancestors
                if not a.endswith("Screen")
            )
            if not is_row_component(name):
                if (
                    not in_dialog
                    and depth < 3
                    and name in src.file_functions
                    and name not in visited
                ):
                    visited.add(name)
                    child_start, child_end = src.file_functions[name]
                    worklist.append((child_start, child_end, depth + 1))
                continue
            if in_dialog:
                for start, end in top_level_arg_spans(src.masked, pairs, open_paren):
                    if re.match(r"\s*title\s*=", src.masked[start:end]):
                        title = resolve_title(src.text[start:end], src.masked[start:end], src.vals)
                        if title and title not in result.dialog_excluded:
                            result.dialog_excluded.append(title)
                        break
                continue
            title = None
            for start, end in top_level_arg_spans(src.masked, pairs, open_paren):
                arg = src.masked[start:end]
                if re.match(r"\s*title\s*=", arg):
                    title = resolve_title(src.text[start:end], src.masked[start:end], src.vals)
                    break
            if title is None:
                result.dynamic.append((src.text.count("\n", 0, m.start()) + 1, name))
                continue
            if title in ROW_MUTE or title in result.rows:
                continue
            result.rows.append(title)
    return result


def collect() -> tuple[list[tuple[str, PageRows]], list[str], dict[str, str]]:
    """返回（按索引顺序的页面行、映射不到屏幕的路由、路由→屏幕）。

    行按 rowsKey（缺省即页面 key）的屏幕抽取，生成文件也挂在 rowsKey 下——
    运行期 page() 用同一个 rowsKey 查表，两边口径一致。
    """
    pages = index_page_keys()
    nav = nav_screen_map()
    sources = screen_sources()
    out: list[tuple[str, PageRows]] = []
    unmapped: list[str] = []
    seen: set[str] = set()
    for page_title, key, rows_key in pages:
        source_key = rows_key or key
        if source_key in seen:
            continue
        seen.add(source_key)
        screen = nav.get(source_key)
        if not screen or screen not in sources:
            unmapped.append(source_key)
        out.append((page_title, extract_page_rows(source_key, screen, sources)))
    return out, unmapped, nav


def render_generated(rows_by_key: list[tuple[str, PageRows]]) -> str:
    lines = [
        "// GENERATED FILE — DO NOT EDIT.",
        "//",
        "// 由 `python scripts/gen-settings-search-index.py` 从设置页的 Compose 源码抽取。",
        "// 为什么不在 UI 里手抄：索引是 UI 的派生数据，手抄必然腐烂（2026-11-30 补过 44 页，",
        "// 12-02 三个功能提交又各漏一次）。改完设置页后重跑脚本；CI 的 --check 会拦住忘记重跑。",
        "//",
        "// 抽取规则见 scripts/settings_search_index_source.py：只取行组件的 `title` 实参，",
        "// 弹窗 / BottomSheet 里的行自动排除；带参数的 `stringResource(id, args)` 视为动态",
        "// （索引只存 id，`getString(id)` 会把 `%1$d` 原样显示出来）。抽不出来的（section 标题、",
        "// 动态标题）手工补在 SettingsSearchRowOverrides.kt。",
        "package com.slideindex.app.ui.search",
        "",
        "import com.slideindex.app.R",
        "import com.slideindex.app.ui.navigation.AppNavKey",
        "",
        "/** 页面 → 该页面上可搜索的设置行（构建期从 Compose 源码抽取，勿手改）。 */",
        "internal val SettingsSearchRowsFromSource: Map<AppNavKey, List<Int>> = mapOf(",
    ]
    for _, page in rows_by_key:
        if not page.rows:
            continue
        lines.append(f"    AppNavKey.{page.key} to listOf(")
        for row in page.rows:
            lines.append(f"        R.string.{row},")
        lines.append("    ),")
    lines.append(")")
    lines.append("")
    return "\n".join(lines)


def render_overrides(overrides: dict[str, list[str]]) -> str:
    lines = [
        "package com.slideindex.app.ui.search",
        "",
        "import com.slideindex.app.R",
        "import com.slideindex.app.ui.navigation.AppNavKey",
        "",
        "/**",
        " * 生成器抽不出来的行标题。",
        " *",
        " * 只有三类该进这里：",
        " * 1. 页面上的分组小标题（如 `settingsLazySmallTitle`），它本身就是用户会搜的词；",
        " * 2. 标题是动态值（`title = kind.displayName()`）但仍是固定文案的设置行；",
        " * 3. 改造前就在索引里的弹窗 / 抽屉行 —— 保留它们只是避免用户搜索回退，",
        " *    新代码不要把弹窗行加进来。",
        " *",
        " * 页面上的普通设置行一律由 `SettingsSearchRowsGenerated.kt` 自动接管，不要手写。",
        " * 这里是唯一还允许手写行的地方，改这里同样会被 CI 的生成校验比对。",
        " */",
        "internal object SettingsSearchRowOverrides {",
        "    val byPage: Map<AppNavKey, List<Int>> = mapOf(",
    ]
    for key in sorted(overrides):
        values = overrides[key]
        if not values:
            continue
        lines.append(f"        AppNavKey.{key} to listOf(")
        for value in values:
            lines.append(f"            R.string.{value},")
        lines.append("        ),")
    lines.append("    )")
    lines.append("}")
    lines.append("")
    return "\n".join(lines)

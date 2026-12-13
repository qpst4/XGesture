#!/usr/bin/env python3
"""扫描「material3 Text 在 miuix 容器里不传 color」导致的静默错色。

背景：miuix 的 `GlassDialogButton` / `GlassCard` / `MiuixButton` 等通过
`top.yukonga.miuix.kmp.theme.LocalContentColor` 下发文字色（Primary → `onPrimary` 白、
Destructive → `error` 红、玻璃卡片 → `onSurfaceContainer`）；而 **material3 的 `Text`**
读的是 material3 自己的 `LocalContentColor`（默认 `Color.Black`）。两者是不同的
CompositionLocal，所以「在 miuix 容器里用 material3 Text 且不传 color」会静默渲染成黑字，
编译器不报错。

分级（2026-12 修正，起因见下）：
    HIGH       miuix 容器确定会换文字色，且默认黑字必然错 —— 必须修
               （`GlassDialogButton` / `GlassCard` / `MiuixButton`）
    MEDIUM     用了 `MiuixTheme.textStyles.*` 却没传 color —— 样式意图是 miuix，颜色却取 material3
    WARN       自研/半 miuix 容器（`CardSegment` / `GlassIconButton` / miuix `Button`）内没传 color
               —— 会换色但通常仍是深色字，属 token 不一致
    INHERITED  **material3 自己的容器**（`TextButton` / `Card` / `Button`）内的 Text：
               这些容器已经把 material3 的 `LocalContentColor` 设好了，颜色是对的
    LOW        普通页面白底正文 —— 不需要处理

2026-12 审计为什么改了分级：旧规则把 material3 的 `TextButton` / `Card` 也列进
`WARN_CONTAINERS`，于是 95 条 WARN 里 81 条其实是"容器自己给了颜色"的误报；真正落在
miuix 容器里的只有 14 条。同时 MEDIUM 判定排在容器判定之后，`MiuixTheme.textStyles`
一旦落在容器内就被降级成 WARN，掩盖了"样式是 miuix、颜色是 material3"这个真问题。
规则改对之后才能谈"清到可接 CI"：清零阈值由 `--max-warn` 表达。

尾随 lambda 会被并入容器区间（Kotlin 里 `MiuixButton(...) { Text(...) }` 的内容在括号之外）。

用法：
    python scripts/check-material-text-color.py [--all] [--max-warn N]

退出码：存在 HIGH 时返回 1；传了 `--max-warn` 且 WARN+MEDIUM 超过 N 时也返回 1。
"""

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCAN_DIRS = ("app", "core", "feature")

M3_TEXT_IMPORT = re.compile(
    r'^import\s+androidx\.compose\.material3\.Text(?:\s+as\s+(\w+))?\s*$', re.M
)
MIUIX_BUTTON_IMPORT = re.compile(
    r'^import\s+top\.yukonga\.miuix\.kmp\.basic\.Button\s*$', re.M
)

# 确定会换文字色的 miuix 容器
HIGH_CONTAINERS = ("GlassDialogButton", "GlassCard", "MiuixButton")
# 会换色但通常是深色字的容器（自研 / 半 miuix）
WARN_CONTAINERS = ("CardSegment", "GlassIconButton")
# material3 自己的容器：内部 Text 继承的是 material3 的 LocalContentColor，颜色正确。
# 把它们算成 WARN 会让 81/95 条命中变成误报，见文件头 2026-12 说明。
# 按钮族要列全：`OutlinedButton { Text(...) }` 漏掉时会被外层的 miuix Button 误判成 WARN。
INHERITED_CONTAINERS = (
    "TextButton",
    "OutlinedButton",
    "FilledTonalButton",
    "ElevatedButton",
    "FilledButton",
    "Card",
    # material3 Surface 用 contentColorFor(color) 下发 LocalContentColor，颜色同样是对的；
    # 漏掉它时，`Surface(...) { Text(...) }` 会被外层的 miuix CardSegment 误报成 WARN。
    "Surface",
    # Chip 族通过 label/leadingIcon 槽位的 contentColor 下发颜色，同样是 material3 自洽的。
    "AssistChip",
    "FilterChip",
    "InputChip",
    "SuggestionChip",
    "Button",
)


def find_call_spans(text, name, extend_lambda=False):
    """返回 name(...) 的 (start, end) 字符区间。

    Kotlin 的尾随 lambda 写在参数括号之外，容器类调用要把紧跟的 `{ ... }` 也纳入区间，
    否则内容区里的 Text 会被判成"不在容器里"。
    """
    spans = []
    idx = 0
    pat = re.compile(r'(?<![\w.])' + re.escape(name) + r'\s*\(')
    while True:
        m = pat.search(text, idx)
        if not m:
            break
        start = m.start()
        k = m.end() - 1
        depth = 0
        in_str = False
        while k < len(text):
            c = text[k]
            if in_str:
                if c == "\\":
                    k += 2
                    continue
                if c == '"':
                    in_str = False
            else:
                if c == '"':
                    in_str = True
                elif c == "(":
                    depth += 1
                elif c == ")":
                    depth -= 1
                    if depth == 0:
                        break
            k += 1
        end = k
        if extend_lambda:
            j = k + 1
            while j < len(text) and text[j] in " \t\n":
                j += 1
            if j < len(text) and text[j] == "{":
                depth = 0
                in_str = False
                while j < len(text):
                    c = text[j]
                    if in_str:
                        if c == "\\":
                            j += 2
                            continue
                        if c == '"':
                            in_str = False
                    else:
                        if c == '"':
                            in_str = True
                        elif c == "{":
                            depth += 1
                        elif c == "}":
                            depth -= 1
                            if depth == 0:
                                break
                    j += 1
                end = j
        spans.append((start, end))
        idx = end + 1
    return spans


def has_color_arg(span):
    """参数列表顶层是否传了 `color = ...`。"""
    depth = 0
    in_str = False
    i = span.find("(") + 1
    while i < len(span):
        c = span[i]
        if in_str:
            if c == "\\":
                i += 2
                continue
            if c == '"':
                in_str = False
        else:
            if c == '"':
                in_str = True
            elif c in "([{":
                depth += 1
            elif c in ")]}":
                depth -= 1
            elif depth == 0 and span.startswith("color", i):
                before = span[i - 1] if i > 0 else " "
                after = span[i + 5:i + 8]
                if not before.isalnum() and after.lstrip().startswith("="):
                    return True
        i += 1
    return False


def build_containers(text):
    """返回 (high, warn, inherited) 三个区间表。"""
    high = []
    for name in HIGH_CONTAINERS:
        high.extend(find_call_spans(text, name, extend_lambda=True))

    warn_names = list(WARN_CONTAINERS)
    if MIUIX_BUTTON_IMPORT.search(text):
        # miuix 的 Button 与 material3 的 Button 同名：只有 import 了 miuix 版才算容器。
        warn_names.append("Button")
    warn = []
    for name in warn_names:
        warn.extend(find_call_spans(text, name, extend_lambda=True))

    inherited = []
    for name in INHERITED_CONTAINERS:
        if name == "Button" and MIUIX_BUTTON_IMPORT.search(text):
            continue  # `Button` 这个名字已被 miuix 版占用，按 WARN 处理
        inherited.extend(find_call_spans(text, name, extend_lambda=True))
    return high, warn, inherited


def innermost_container(start, high, warn, inherited):
    """返回包含该位置的最内层容器类型（HIGH / WARN / INHERITED），没有则 None。

    必须取最内层：`Button(...) { Column { OutlinedButton { Text(...) } } }` 这种嵌套里，
    决定文字色的是**离 Text 最近**的那个容器（material3 OutlinedButton 已经给了
    material3 LocalContentColor）。旧规则取"任意祖先"，于是 material3 按钮里的 Text
    被误报成 miuix Button 里的 WARN。
    """
    candidates = []
    for kind, spans in (("HIGH", high), ("WARN", warn), ("INHERITED", inherited)):
        for a, b in spans:
            if a < start < b:
                candidates.append((b - a, kind))
    if not candidates:
        return None
    return min(candidates)[1]


def classify(start, span, high, warn, inherited):
    """分级顺序即优先级：HIGH > INHERITED > MEDIUM > WARN > LOW。

    - INHERITED 排在 MEDIUM 之前：material3 自己的容器里颜色是对的，
      `MiuixTheme.textStyles` 只是样式混用，不该按"样式与颜色来源不一致"报。
    - MEDIUM 排在 WARN 之前：`MiuixTheme.textStyles` 落在 miuix 容器里时，
      问题不只是"容器内没传色"，而是"样式要 miuix、颜色却取 material3"。
    """
    kind = innermost_container(start, high, warn, inherited)
    if kind == "HIGH":
        return "HIGH"
    if kind == "INHERITED":
        return "INHERITED"
    if "MiuixTheme.textStyles" in span:
        return "MEDIUM"
    if kind == "WARN":
        return "WARN"
    return "LOW"


def max_warn_budget(argv):
    """解析 `--max-warn N`；未指定返回 None（不设阈值）。"""
    for index, arg in enumerate(argv):
        if arg == "--max-warn" and index + 1 < len(argv):
            try:
                return int(argv[index + 1])
            except ValueError:
                return None
        if arg.startswith("--max-warn="):
            try:
                return int(arg.split("=", 1)[1])
            except ValueError:
                return None
    return None


def main():
    # Windows 默认 GBK 控制台打不出 ✅ / ❌（UnicodeEncodeError 会把一次通过的校验变成崩溃）。
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    show_all = "--all" in sys.argv
    budget = max_warn_budget(sys.argv)
    results = {}
    files_scanned = 0
    total = {"HIGH": 0, "WARN": 0, "MEDIUM": 0, "INHERITED": 0, "LOW": 0}
    for d in SCAN_DIRS:
        for dirpath, dirnames, filenames in os.walk(os.path.join(ROOT, d)):
            dirnames[:] = [x for x in dirnames if x != "build"]
            for fn in filenames:
                if not fn.endswith(".kt"):
                    continue
                path = os.path.join(dirpath, fn)
                text = open(path, encoding="utf-8").read()
                m = M3_TEXT_IMPORT.search(text)
                if not m:
                    continue
                files_scanned += 1
                name = m.group(1) or "Text"
                high, warn, inherited = build_containers(text)
                hits = []
                for start, end in find_call_spans(text, name):
                    span = text[start:end + 1]
                    if has_color_arg(span):
                        continue
                    level = classify(start, span, high, warn, inherited)
                    line_no = text.count("\n", 0, start) + 1
                    hits.append((level, line_no, span.split("\n")[0].strip()[:64]))
                if hits:
                    for level, _l, _h in hits:
                        total[level] += 1
                    results[os.path.relpath(path, ROOT).replace("\\", "/")] = hits

    print(f"[material-text-color] 扫描 {files_scanned} 个使用 material3 Text 的 Kotlin 文件。")
    for path in sorted(results):
        hits = sorted(results[path], key=lambda h: h[1])
        relevant = [h for h in hits if h[0] in ("HIGH", "MEDIUM", "WARN") or show_all]
        if not relevant:
            continue
        print(f"\n{path}")
        for level, line_no, head in relevant:
            print(f"  {level:9s} L{line_no}: {head}")

    print(
        f"\n汇总：HIGH={total['HIGH']}  MEDIUM={total['MEDIUM']}  WARN={total['WARN']}  "
        f"INHERITED={total['INHERITED']}  LOW={total['LOW']}"
        "（HIGH=必然错色，MEDIUM=样式与颜色来源不一致，WARN=建议复核，"
        "INHERITED=material3 容器自带的正确继承；--all 显示全部）"
    )
    failed = False
    if total["HIGH"] > 0:
        print("❌ HIGH：这些 material3 Text 位于会换文字色的 miuix 容器内且未传 color，必然是黑字。")
        failed = True
    if budget is not None:
        attention = total["WARN"] + total["MEDIUM"]
        if attention > budget:
            print(
                f"❌ 需要复核的命中 {attention} 条 > 阈值 {budget}："
                "补 color = MiuixTheme.colorScheme...，或先修规则（别直接调高阈值）。"
            )
            failed = True
        else:
            print(f"✅ 需要复核的命中 {attention} 条 ≤ 阈值 {budget}。")
    if not failed:
        print("✅ 未发现必然错色的 material3 Text。")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())

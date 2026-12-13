#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 app 的图标矢量（VectorDrawable）离线渲染成 PNG。

仓库里没有任何 launcher 位图：7 套图标都是
`app/src/main/res/mipmap-anydpi/ic_launcher_*.xml`（自适应图标）
+ `drawable/ic_launcher_{bg,foreground,monochrome}_*.xml` / `ic_launcher_preview_*.xml`。
所以这里直接解析 VectorDrawable 的 pathData，用 Pillow 超采样光栅化，不依赖
Android SDK / Inkscape / 浏览器。

用法::

    python scripts/export_app_icons.py                     # 输出到 art/app-icons
    python scripts/export_app_icons.py --out D:\\tmp\\icons  # 换输出目录
    python scripts/export_app_icons.py --only lime,blue    # 只导部分主题

产物目录::

    <out>/icon/<theme>-<size>.png      品牌圆角（= app 内图标选择页的观感）
    <out>/store/<theme>-512.png        512×512 满幅不透明（商店用）
    <out>/adaptive/<theme>-*.png       系统自适应图层（108dp 满幅，未加遮罩）
    <out>/logo/xgesture-logo-<size>.png  品牌 logo（= art/logo.svg 同形）
    <out>/contact-sheet.png            7 套图标一览
"""

from __future__ import annotations

import argparse
import math
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont

AND = "{http://schemas.android.com/apk/res/android}"
AAPT = "{http://schemas.android.com/aapt}"

# 超采样倍率 / 内部画布上限。1024 的输出按 3x 渲染（3072），小尺寸按 4x。
SUPERSAMPLE = 4
MAX_CANVAS = 3072

# 主题清单：目录名 -> (中文名, 英文名, 自适应图标, 预览图)
THEMES = {
    "lime": ("青柠", "Lime", "ic_launcher", "ic_launcher_preview_lime"),
    "hole": ("圆孔", "Round Hole", "ic_launcher_hole", "ic_launcher_preview_hole"),
    "arm": ("短臂", "Short Arm", "ic_launcher_arm", "ic_launcher_preview_arm"),
    "violet": ("科技紫罗兰", "Tech Violet", "ic_launcher_violet", "ic_launcher_preview_violet"),
    "blue": ("深海湛蓝", "Ocean Blue", "ic_launcher_blue", "ic_launcher_preview_blue"),
    "green": ("极客青绿", "Cyber Green", "ic_launcher_green", "ic_launcher_preview_green"),
    "monet": ("Material 莫奈", "Material Monet", "ic_launcher_monet", "ic_launcher_preview_monet"),
}

ICON_SIZES = (48, 72, 96, 144, 192, 512, 1024)
LOGO_SIZES = (48, 96, 192, 512, 1024)
LAYER_SIZE = 1024


# --------------------------------------------------------------------------
# 颜色 / 矩阵
# --------------------------------------------------------------------------

def parse_color(value: str | None, default=(0, 0, 0, 0)):
    if value is None:
        return default
    text = value.strip()
    if not text:
        return default
    if text.startswith("@"):
        name = text.rsplit("/", 1)[-1]
        if name in ("transparent", "Translucent"):
            return (0, 0, 0, 0)
        if name == "white":
            return (255, 255, 255, 255)
        if name == "black":
            return (0, 0, 0, 255)
        raise ValueError(f"不支持的颜色引用: {text}")
    if not text.startswith("#"):
        raise ValueError(f"不支持的颜色: {text}")
    hexdigits = text[1:]
    if len(hexdigits) == 3:
        r, g, b = (int(c * 2, 16) for c in hexdigits)
        return (r, g, b, 255)
    if len(hexdigits) == 4:
        a, r, g, b = (int(c * 2, 16) for c in hexdigits)
        return (r, g, b, a)
    if len(hexdigits) == 6:
        return (int(hexdigits[0:2], 16), int(hexdigits[2:4], 16), int(hexdigits[4:6], 16), 255)
    if len(hexdigits) == 8:
        return (int(hexdigits[2:4], 16), int(hexdigits[4:6], 16), int(hexdigits[6:8], 16), int(hexdigits[0:2], 16))
    raise ValueError(f"颜色位数不对: {text}")


class Affine:
    """2x3 仿射矩阵，(x, y) -> (a*x + c*y + e, b*x + d*y + f)。"""

    __slots__ = ("a", "b", "c", "d", "e", "f")

    def __init__(self, a=1.0, b=0.0, c=0.0, d=1.0, e=0.0, f=0.0):
        self.a, self.b, self.c, self.d, self.e, self.f = a, b, c, d, e, f

    def apply(self, p):
        x, y = p
        return (self.a * x + self.c * y + self.e, self.b * x + self.d * y + self.f)

    def apply_dir(self, v):
        x, y = v
        return (self.a * x + self.c * y, self.b * x + self.d * y)

    def scale_estimate(self) -> float:
        det = abs(self.a * self.d - self.b * self.c)
        return math.sqrt(det) if det > 0 else 1.0


def mat_mul(m1: Affine, m2: Affine) -> Affine:
    """m1 ∘ m2：先应用 m2，再应用 m1。"""
    return Affine(
        m1.a * m2.a + m1.c * m2.b,
        m1.b * m2.a + m1.d * m2.b,
        m1.a * m2.c + m1.c * m2.d,
        m1.b * m2.c + m1.d * m2.d,
        m1.a * m2.e + m1.c * m2.f + m1.e,
        m1.b * m2.e + m1.d * m2.f + m1.f,
    )


def attr_float(el, name, default=0.0) -> float:
    raw = el.get(AND + name)
    return default if raw is None else float(raw)


# --------------------------------------------------------------------------
# pathData 解析 + 曲线展平
# --------------------------------------------------------------------------

TOKEN_RE = re.compile(r"[MmLlHhVvCcSsQqTtAaZz]|[+-]?(?:\d*\.\d+|\d+\.?)(?:[eE][+-]?\d+)?")
ARGC = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "S": 4, "Q": 4, "T": 2, "A": 7, "Z": 0}


def _steps(length: float) -> int:
    return max(4, min(512, int(math.ceil(length / 1.2))))


def _flatten_cubic(p0, p1, p2, p3, scale):
    length = (math.dist(p0, p1) + math.dist(p1, p2) + math.dist(p2, p3)) * scale
    n = _steps(length)
    out = []
    for i in range(1, n + 1):
        t = i / n
        mt = 1.0 - t
        x = mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t ** 3 * p3[0]
        y = mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t ** 3 * p3[1]
        out.append((x, y))
    return out


def _flatten_quad(p0, p1, p2, scale):
    length = (math.dist(p0, p1) + math.dist(p1, p2)) * scale
    n = _steps(length)
    out = []
    for i in range(1, n + 1):
        t = i / n
        mt = 1.0 - t
        out.append((mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0],
                    mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1]))
    return out


def _arc_points(p0, rx, ry, phi_deg, large_arc, sweep, p1, scale):
    """SVG 端点式圆弧 -> 折线（W3C 实现说明中的算法）。"""
    if rx == 0 or ry == 0:
        return [p1]
    rx, ry = abs(rx), abs(ry)
    phi = math.radians(phi_deg)
    cosphi, sinphi = math.cos(phi), math.sin(phi)
    dx2, dy2 = (p0[0] - p1[0]) / 2.0, (p0[1] - p1[1]) / 2.0
    x1p = cosphi * dx2 + sinphi * dy2
    y1p = -sinphi * dx2 + cosphi * dy2
    lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if lam > 1:
        s = math.sqrt(lam)
        rx *= s
        ry *= s
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    coef = math.sqrt(max(0.0, num / den)) if den else 0.0
    if bool(large_arc) == bool(sweep):
        coef = -coef
    cxp = coef * rx * y1p / ry
    cyp = -coef * ry * x1p / rx
    cx = cosphi * cxp - sinphi * cyp + (p0[0] + p1[0]) / 2.0
    cy = sinphi * cxp + cosphi * cyp + (p0[1] + p1[1]) / 2.0

    def angle(ux, uy, vx, vy):
        return math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)

    theta1 = angle(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dtheta = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dtheta > 0:
        dtheta -= 2 * math.pi
    elif sweep and dtheta < 0:
        dtheta += 2 * math.pi

    arc_len = abs(dtheta) * max(rx, ry) * scale
    n = _steps(arc_len)
    out = []
    for i in range(1, n + 1):
        t = theta1 + dtheta * i / n
        ct, st = math.cos(t), math.sin(t)
        out.append((cx + rx * ct * cosphi - ry * st * sinphi,
                    cy + rx * ct * sinphi + ry * st * cosphi))
    return out


def parse_path_data(data: str, scale: float):
    """返回若干子路径，每个是 [(x, y), ...]（局部坐标）。"""
    tokens = TOKEN_RE.findall(data or "")
    subpaths: list[list[tuple[float, float]]] = []
    current: list[tuple[float, float]] = []
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    last_cubic = None
    last_quad = None
    cmd = None
    i = 0

    def push(pt):
        nonlocal cur
        cur = pt
        if not current or math.dist(current[-1], pt) > 1e-9:
            current.append(pt)

    while i < len(tokens):
        tok = tokens[i]
        if len(tok) == 1 and tok.isalpha():
            cmd = tok
            i += 1
            if cmd in "Zz":
                if current:
                    subpaths.append(current)
                    current = []
                cur = start
                last_cubic = last_quad = None
                continue
        if cmd is None:
            raise ValueError(f"pathData 没有起始命令: {data!r}")

        upper = cmd.upper()
        argc = ARGC[upper]
        if i + argc > len(tokens):
            raise ValueError(f"pathData 参数不足: {data!r}")
        raw = [float(t) for t in tokens[i:i + argc]]
        i += argc
        rel = cmd.islower()

        def absolute(x, y):
            return (cur[0] + x, cur[1] + y) if rel else (x, y)

        if upper == "M":
            pt = absolute(raw[0], raw[1])
            if current:
                subpaths.append(current)
                current = []
            current = [pt]
            cur = pt
            start = pt
            last_cubic = last_quad = None
            cmd = "l" if rel else "L"
            continue

        if upper == "L":
            pt = absolute(raw[0], raw[1])
            if not current:
                current = [cur]
            push(pt)
            last_cubic = last_quad = None
        elif upper == "H":
            pt = (cur[0] + raw[0], cur[1]) if rel else (raw[0], cur[1])
            if not current:
                current = [cur]
            push(pt)
            last_cubic = last_quad = None
        elif upper == "V":
            pt = (cur[0], cur[1] + raw[0]) if rel else (cur[0], raw[0])
            if not current:
                current = [cur]
            push(pt)
            last_cubic = last_quad = None
        elif upper == "C":
            p1 = absolute(raw[0], raw[1])
            p2 = absolute(raw[2], raw[3])
            p3 = absolute(raw[4], raw[5])
            if not current:
                current = [cur]
            current.extend(_flatten_cubic(cur, p1, p2, p3, scale))
            cur = p3
            last_cubic = p2
            last_quad = None
        elif upper == "S":
            p1 = (2 * cur[0] - last_cubic[0], 2 * cur[1] - last_cubic[1]) if last_cubic else cur
            p2 = absolute(raw[0], raw[1])
            p3 = absolute(raw[2], raw[3])
            if not current:
                current = [cur]
            current.extend(_flatten_cubic(cur, p1, p2, p3, scale))
            cur = p3
            last_cubic = p2
            last_quad = None
        elif upper == "Q":
            p1 = absolute(raw[0], raw[1])
            p2 = absolute(raw[2], raw[3])
            if not current:
                current = [cur]
            current.extend(_flatten_quad(cur, p1, p2, scale))
            cur = p2
            last_quad = p1
            last_cubic = None
        elif upper == "T":
            p1 = (2 * cur[0] - last_quad[0], 2 * cur[1] - last_quad[1]) if last_quad else cur
            p2 = absolute(raw[0], raw[1])
            if not current:
                current = [cur]
            current.extend(_flatten_quad(cur, p1, p2, scale))
            cur = p2
            last_quad = p1
            last_cubic = None
        elif upper == "A":
            p1 = absolute(raw[5], raw[6])
            if not current:
                current = [cur]
            current.extend(_arc_points(cur, raw[0], raw[1], raw[2],
                                       raw[3], raw[4], p1, scale))
            cur = p1
            last_cubic = last_quad = None
        else:  # pragma: no cover - ARGC 已经限定了命令集合
            raise ValueError(f"未支持的命令 {cmd}")

    if current:
        subpaths.append(current)
    return [sp for sp in subpaths if len(sp) >= 2]


# --------------------------------------------------------------------------
# 光栅化
# --------------------------------------------------------------------------

def _solid_layer(size, color):
    return Image.new("RGBA", size, color)


def _gradient_layer(size, gradient_el, bounds, direction):
    """按 aapt:attr 里的 <gradient> 生成整幅渐变图（2 个及以上色标）。"""
    stops = []
    for item in gradient_el:
        if item.tag == "item":
            stops.append((float(item.get(AND + "offset")), parse_color(item.get(AND + "color"))))
    if not stops:
        stops = [
            (0.0, parse_color(gradient_el.get(AND + "startColor"))),
            (1.0, parse_color(gradient_el.get(AND + "endColor"))),
        ]
        center = gradient_el.get(AND + "centerColor")
        if center is not None:
            stops.insert(1, (0.5, parse_color(center)))
    stops.sort(key=lambda s: s[0])

    width, height = size
    cx = (bounds[0] + bounds[2]) / 2.0
    cy = (bounds[1] + bounds[3]) / 2.0
    dx, dy = direction
    norm = math.hypot(dx, dy) or 1.0
    dx, dy = dx / norm, dy / norm
    half = (abs((bounds[2] - bounds[0]) * dx) + abs((bounds[3] - bounds[1]) * dy)) / 2.0
    if half <= 1e-6:
        half = 1.0

    pos = 1.0  # xs/ys 直接用设备像素；bounds 也在设备空间，二者一致
    xs = (np.arange(width, dtype=np.float32) + 0.5) * pos
    ys = (np.arange(height, dtype=np.float32) + 0.5) * pos
    t = (xs[None, :] - cx) * dx + (ys[:, None] - cy) * dy
    t = np.clip((t + half) / (2.0 * half), 0.0, 1.0)

    out = np.empty((height, width, 4), dtype=np.uint8)
    offsets = np.array([s[0] for s in stops], dtype=np.float32)
    for ch in range(4):
        values = np.array([s[1][ch] for s in stops], dtype=np.float32)
        out[..., ch] = np.interp(t, offsets, values).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def _stroke_mask(size, polylines, width_px, cap):
    mask = Image.new("L", size, 0)
    draw = ImageDraw.Draw(mask)
    w = max(1, int(round(width_px)))
    for pts in polylines:
        if len(pts) < 2:
            if len(pts) == 1 and cap == "round":
                r = w / 2.0
                x, y = pts[0]
                draw.ellipse([x - r, y - r, x + r, y + r], fill=255)
            continue
        ints = [(round(x), round(y)) for x, y in pts]
        draw.line(ints, fill=255, width=w, joint="curve")
        if cap == "round":
            r = w / 2.0
            for x, y in (pts[0], pts[-1]):
                draw.ellipse([x - r, y - r, x + r, y + r], fill=255)
        elif cap == "square":
            for end, prev in ((pts[0], pts[1]), (pts[-1], pts[-2])):
                vx, vy = end[0] - prev[0], end[1] - prev[1]
                length = math.hypot(vx, vy) or 1.0
                ux, uy = vx / length, vy / length
                nx, ny = -uy * w / 2.0, ux * w / 2.0
                ex, ey = ux * w / 2.0, uy * w / 2.0
                draw.polygon([(end[0] - nx, end[1] - ny), (end[0] + nx, end[1] + ny),
                              (end[0] + nx + ex, end[1] + ny + ey),
                              (end[0] - nx + ex, end[1] - ny + ey)], fill=255)
    return mask


def _fill_mask(size, polygons):
    mask = Image.new("L", size, 0)
    draw = ImageDraw.Draw(mask)
    for pts in polygons:
        if len(pts) >= 3:
            draw.polygon([(round(x), round(y)) for x, y in pts], fill=255)
    return mask


def _composite(canvas, layer, mask, extra_alpha=1.0):
    alpha = layer.getchannel("A")
    if extra_alpha < 1.0:
        alpha = alpha.point(lambda v: int(v * extra_alpha + 0.5))
    alpha = ImageChops.multiply(alpha, mask)
    layer.putalpha(alpha)
    canvas.alpha_composite(layer)


def _draw_path(el, matrix, canvas):
    data = el.get(AND + "pathData") or ""
    subpaths = parse_path_data(data, matrix.scale_estimate())
    device = [[matrix.apply(p) for p in sp] for sp in subpaths]
    size = canvas.size

    fill_color_attr = el.get(AND + "fillColor")
    fill_gradient = el.find(f"{AAPT}attr[@name='android:fillColor']/gradient")
    fill_alpha = attr_float(el, "fillAlpha", 1.0)
    stroke_alpha = attr_float(el, "strokeAlpha", 1.0)

    if fill_gradient is not None or fill_color_attr is not None:
        all_pts = [p for sp in device for p in sp]
        bounds = (min(p[0] for p in all_pts), min(p[1] for p in all_pts),
                  max(p[0] for p in all_pts), max(p[1] for p in all_pts))
        if fill_gradient is not None:
            angle = attr_float(fill_gradient, "angle", 0.0)
            raw_dir = (math.cos(math.radians(angle)), -math.sin(math.radians(angle)))
            direction = matrix.apply_dir(raw_dir)
            layer = _gradient_layer(size, fill_gradient, bounds, direction)
            mask = _fill_mask(size, device)
            _composite(canvas, layer, mask, fill_alpha)
        else:
            color = parse_color(fill_color_attr)
            if color[3] > 0:
                layer = _solid_layer(size, color)
                mask = _fill_mask(size, device)
                _composite(canvas, layer, mask, fill_alpha)

    stroke_attr = el.get(AND + "strokeColor")
    stroke_gradient = el.find(f"{AAPT}attr[@name='android:strokeColor']/gradient")
    if stroke_attr is not None or stroke_gradient is not None:
        if stroke_gradient is not None:
            raise ValueError("暂不支持渐变描边")
        color = parse_color(stroke_attr)
        width = attr_float(el, "strokeWidth", 0.0) * matrix.scale_estimate()
        if color[3] > 0 and width > 0:
            cap = el.get(AND + "strokeLineCap", "butt")
            mask = _stroke_mask(size, device, width, cap)
            layer = _solid_layer(size, color)
            _composite(canvas, layer, mask, stroke_alpha)


def _walk(el, matrix, canvas):
    for child in el:
        if child.tag == f"{AAPT}attr":
            continue
        if child.tag == "group":
            px = attr_float(child, "pivotX", 0.0)
            py = attr_float(child, "pivotY", 0.0)
            rot = attr_float(child, "rotation", 0.0)
            sx = attr_float(child, "scaleX", 1.0)
            sy = attr_float(child, "scaleY", 1.0)
            tx = attr_float(child, "translateX", 0.0)
            ty = attr_float(child, "translateY", 0.0)
            local = mat_mul(
                Affine(1, 0, 0, 1, tx + px, ty + py),
                mat_mul(Affine(math.cos(math.radians(rot)), math.sin(math.radians(rot)),
                               -math.sin(math.radians(rot)), math.cos(math.radians(rot)), 0, 0),
                        mat_mul(Affine(sx, 0, 0, sy, 0, 0), Affine(1, 0, 0, 1, -px, -py))),
            )
            _walk(child, mat_mul(matrix, local), canvas)
        elif child.tag == "path":
            _draw_path(child, matrix, canvas)
        elif child.tag == "clip-path":
            print(f"  ! 忽略 clip-path（尚未实现）", file=sys.stderr)


def render_vector(xml_path: Path, out_size: int) -> Image.Image:
    root = ET.parse(xml_path).getroot()
    vw = float(root.get(AND + "viewportWidth"))
    vh = float(root.get(AND + "viewportHeight"))
    canvas_px = min(out_size * SUPERSAMPLE, MAX_CANVAS)
    scale = canvas_px / max(vw, vh)
    canvas = Image.new("RGBA", (canvas_px, canvas_px), (0, 0, 0, 0))
    _walk(root, Affine(scale, 0, 0, scale, 0, 0), canvas)
    return canvas.resize((out_size, out_size), Image.LANCZOS)


def composite(layers: list[Image.Image]) -> Image.Image:
    out = Image.new("RGBA", layers[0].size, (0, 0, 0, 0))
    for layer in layers:
        out.alpha_composite(layer)
    return out


# --------------------------------------------------------------------------
# 导出
# --------------------------------------------------------------------------

def res_path(root: Path, name: str, folder: str) -> Path:
    return root / "app" / "src" / "main" / "res" / folder / f"{name}.xml"


def export_theme(root: Path, out: Path, key: str) -> dict[str, Image.Image]:
    zh, en, adaptive, preview = THEMES[key]
    print(f"[{key}] {zh} {en}")

    preview_xml = res_path(root, preview, "drawable")
    master = render_vector(preview_xml, 1024)
    for size in ICON_SIZES:
        img = master if size == 1024 else master.resize((size, size), Image.LANCZOS)
        img.save(out / "icon" / f"{key}-{size}.png")

    adaptive_xml = res_path(root, adaptive, "mipmap-anydpi")

    layers = {}
    for tag in ("background", "foreground", "monochrome"):
        node = ET.parse(adaptive_xml).getroot().find(tag)
        drawable = node.get(AND + "drawable") if node is not None else None
        if drawable is None:
            layers[tag] = None
            continue
        name = drawable.rsplit("/", 1)[-1]
        xml = res_path(root, name, "drawable")
        img = render_vector(xml, LAYER_SIZE)
        img.save(out / "adaptive" / f"{key}-{tag}.png")
        layers[tag] = img

    stack = [img for img in (layers["background"], layers["foreground"]) if img is not None]
    full = composite(stack)
    full.save(out / "adaptive" / f"{key}-composite.png")
    full.resize((512, 512), Image.LANCZOS).save(out / "store" / f"{key}-512.png")

    return {key: master}


def export_logo(root: Path, out: Path):
    # art/logo.svg 与 ic_launcher_preview_lime 是同一份几何（见该 vector 的注释）
    master = render_vector(res_path(root, THEMES["lime"][3], "drawable"), 1024)
    for size in LOGO_SIZES:
        img = master if size == 1024 else master.resize((size, size), Image.LANCZOS)
        img.save(out / "logo" / f"xgesture-logo-{size}.png")


def build_contact_sheet(out: Path, keys: list[str]):
    cell_w, cell_h, icon_px = 300, 356, 240
    cols = 4
    rows = math.ceil(len(keys) / cols)
    sheet = Image.new("RGBA", (cell_w * cols, cell_h * rows), (244, 245, 247, 255))

    font_path = Path("C:/Windows/Fonts/msyh.ttc")
    try:
        title_font = ImageFont.truetype(str(font_path), 30)
        sub_font = ImageFont.truetype(str(font_path), 22)
    except OSError:
        title_font = sub_font = ImageFont.load_default()

    draw = ImageDraw.Draw(sheet)
    for index, key in enumerate(keys):
        zh, en = THEMES[key][0], THEMES[key][1]
        col, row = index % cols, index // cols
        x = col * cell_w + (cell_w - icon_px) // 2
        y = row * cell_h + 28
        icon = Image.open(out / "icon" / f"{key}-1024.png").convert("RGBA")
        icon = icon.resize((icon_px, icon_px), Image.LANCZOS)
        sheet.alpha_composite(icon, (x, y))
        draw.text((col * cell_w + cell_w // 2, y + icon_px + 18), f"{zh}", font=title_font,
                  fill=(28, 30, 34, 255), anchor="ma")
        draw.text((col * cell_w + cell_w // 2, y + icon_px + 56), f"{key} · {en}", font=sub_font,
                  fill=(110, 115, 124, 255), anchor="ma")
    sheet.convert("RGB").save(out / "contact-sheet.png")


def main() -> int:
    parser = argparse.ArgumentParser(description="导出 app 图标为 PNG")
    parser.add_argument("--out", default="art/app-icons", help="输出目录")
    parser.add_argument("--only", default="", help="逗号分隔的主题名，如 lime,blue")
    args = parser.parse_args()

    root = Path(__file__).resolve().parent.parent
    out = (root / args.out).resolve() if not Path(args.out).is_absolute() else Path(args.out)
    for sub in ("icon", "store", "adaptive", "logo"):
        (out / sub).mkdir(parents=True, exist_ok=True)

    keys = [k.strip() for k in args.only.split(",") if k.strip()] or list(THEMES)
    unknown = [k for k in keys if k not in THEMES]
    if unknown:
        print(f"未知主题: {', '.join(unknown)}（可选: {', '.join(THEMES)}）", file=sys.stderr)
        return 2

    for key in keys:
        export_theme(root, out, key)
    export_logo(root, out)
    build_contact_sheet(out, keys)
    print(f"完成 -> {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

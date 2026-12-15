# app 图标导出（PNG）

本目录是 `python scripts/export_app_icons.py` 的产物，**不要手改**：改图标请改
`app/src/main/res/` 里的 VectorDrawable，再重新生成。

仓库里原本没有任何 launcher 位图 —— 7 套图标全部是自适应图标 XML，所以这些 PNG 是
直接解析 `pathData` 离线光栅化出来的（Pillow，4× 超采样 + LANCZOS 缩放），
不经过 Android SDK / Android Studio / Inkscape。

## 目录

| 目录 | 内容 | 用途 |
| --- | --- | --- |
| `icon/` | 7 套主题 × 48/72/96/144/192/512/1024 | **最常用的那一份**：品牌圆角方形（圆角 = 30/108），透明角 |
| `store/` | 7 × 512×512，满幅不透明 | 应用商店/分发页的 512 图标（不允许透明角） |
| `adaptive/` | 7 套 × `background` / `foreground` / `monochrome` / `composite`，均 1024、108dp 满幅 | 系统真正消费的自适应图层；`composite` = 背景 + 前景未加遮罩 |
| `logo/` | `xgesture-logo-{48,96,192,512,1024}.png` | 品牌 logo（= `art/logo.svg` 同形，也就是短臂那套） |
| `contact-sheet.png` | 7 套一览 | 文档/评审用 |

## 主题与源文件

| 目录名 | 名称 | 自适应图标 | 预览/品牌图 |
| --- | --- | --- | --- |
| `lime` | 青柠 | `mipmap-anydpi/ic_launcher_lime.xml` | `drawable/ic_launcher_preview_lime.xml` |
| `hole` | 圆孔 | `mipmap-anydpi/ic_launcher_hole.xml` | `drawable/ic_launcher_preview_hole.xml` |
| `arm` | 短臂（默认） | `mipmap-anydpi/ic_launcher_arm.xml` | `drawable/ic_launcher_preview_arm.xml` |
| `violet` | 科技紫罗兰 | `mipmap-anydpi/ic_launcher_violet.xml` | `drawable/ic_launcher_preview_violet.xml` |
| `blue` | 深海湛蓝 | `mipmap-anydpi/ic_launcher_blue.xml` | `drawable/ic_launcher_preview_blue.xml` |
| `green` | 极客青绿 | `mipmap-anydpi/ic_launcher_green.xml` | `drawable/ic_launcher_preview_green.xml` |
| `monet` | Material 莫奈 | `mipmap-anydpi/ic_launcher_monet.xml` | `drawable/ic_launcher_preview_monet.xml` |

`icon/` 用的是 **preview** 这份矢量：它就是 app 内「图标样式」选择页里看到的那张，
也是 `fastlane/.../images/icon.png` 默认图标（短臂 512）的同一份几何。
默认应用图标 `mipmap-anydpi/ic_launcher.xml` 也是短臂；`ic_launcher_arm.xml` 保留给
旧版短臂桌面入口 `MainActivityArm` 做升级过渡。`art/logo.svg` 和
`ic_launcher_preview_arm.xml` 是同一份几何，所以 `logo/xgesture-logo-1024.png`
与 `icon/arm-1024.png` 内容相同。

> 一处已知的、来自源文件的小差异：青柠/圆孔/短臂三个主题的自适应前景多套了一层
> `0.92` 缩放（注释里写明是为了把最远笔画收进 72dp 遮罩圆），所以它们在桌面上实际显示
> 会比 `icon/`（1:1 预览）小约 9%；蓝/绿/紫/莫奈四个主题的 `0.66` 缩放与 72/108 裁切
> 正好互抵，桌面与 `icon/` 基本一致。

## 关于遮罩

自适应图标在桌面上会被系统按 **中心 72dp** 裁切，再套上桌面自己的遮罩
（圆形 / squircle / 水滴，各家不同）。`icon/` 里的 PNG 用的是本项目的品牌圆角
（30/108 ≈ 27.8%），也就是商店图和 app 内预览的形状；真正上桌面时形状由 launcher 决定，
想自己套别的遮罩请用 `adaptive/composite.png`（未加遮罩的 108dp 满幅图）。

## 重新生成

```powershell
python scripts/export_app_icons.py                 # 全部主题 -> art/app-icons
python scripts/export_app_icons.py --only lime,blue
python scripts/export_app_icons.py --out D:\tmp\icons
```

依赖：Python 3.10+、Pillow、numpy（无网络、无 Android SDK）。

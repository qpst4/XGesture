package com.slideindex.app

/**
 * 图标主题的桌面入口：每个主题一个空子类，manifest 里各挂各的图标和 theme。
 *
 * 为什么不用 `activity-alias`：别名被点开时系统解析到目标 Activity，用的是**目标 Activity**
 * 的 theme，别名上挂的 `windowSplashScreenAnimatedIcon` 根本不会被读（2026-12-06 真机实测：
 * 切到圆孔主题后开屏仍是青柠那套）。换成真 Activity 之后，主题、图标、开屏都是它自己的。
 *
 * 这几个类不写任何逻辑，只负责「被桌面点开」；深链接仍然只挂在 [MainActivity] 上。
 * 默认主题「短臂」直接挂在本体 MainActivity 上；青柠作为独立主题放在 [MainActivityLime]。
 * 新增一套图标主题 = 在这里加一行 + manifest 加一条 activity。
 */
class MainActivityLime : MainActivity()

class MainActivityHole : MainActivity()

/** 旧版默认短臂入口：保留用于升级过渡，AppIconTheme 切主题时会禁用。 */
class MainActivityArm : MainActivity()

class MainActivityViolet : MainActivity()

class MainActivityBlue : MainActivity()

class MainActivityGreen : MainActivity()

class MainActivityMonet : MainActivity()

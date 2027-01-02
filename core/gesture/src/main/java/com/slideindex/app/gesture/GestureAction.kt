package com.slideindex.app.gesture

/**
 * 单个「启动应用」绑定自身的启动形态。
 *
 * - [FOLLOW_GLOBAL]：跟随小窗设置里的全局启动策略（含长按判定），默认值；
 * - [ALWAYS_FULLSCREEN] / [ALWAYS_FREE_WINDOW]：该绑定固定形态，不受全局策略影响。
 */
enum class LaunchWindowMode(val id: Int) {
    FOLLOW_GLOBAL(0),
    ALWAYS_FULLSCREEN(1),
    ALWAYS_FREE_WINDOW(2),
    ;

    companion object {
        fun fromId(id: Int): LaunchWindowMode =
            entries.firstOrNull { it.id == id } ?: FOLLOW_GLOBAL
    }

    /** 固定形态的绑定不再受全局启动策略（含长按判定）影响。 */
    val followsGlobalPolicy: Boolean get() = this == FOLLOW_GLOBAL
}

/** 小米迷你小窗挂起位置：右上/左上/自适应。 */
enum class XiaomiMiniWindowPosition(val id: Int) {
    RIGHT_TOP(2),
    LEFT_TOP(1),
    AUTO(0),
    ;

    companion object {
        fun fromId(id: Int): XiaomiMiniWindowPosition =
            entries.firstOrNull { it.id == id } ?: RIGHT_TOP
    }
}

/** 亮度滑杆响应曲线。 */
enum class BrightnessCurve(val id: Int) {
    LINEAR(0),
    GAMMA(1),
    ;

    companion object {
        fun fromId(id: Int): BrightnessCurve =
            entries.firstOrNull { it.id == id } ?: LINEAR
    }
}

enum class GestureActionType(val id: Int) {
    OPEN_INDEX(0),
    LAUNCH_APP(1),
    QUICK_LAUNCHER(2),
    TASK_SWITCHER(3),
    BACK(4),
    HOME(5),
    RECENTS(6),
    NONE(7),
    CLOSE_CURRENT_APP(8),
    FREE_WINDOW_CURRENT_APP(9),
    CLICK_PASSTHROUGH(10),
    FLASHLIGHT(11),
    ADJUST_VOLUME(12),
    ADJUST_BRIGHTNESS(13),
    LAUNCH_ASSISTANT(14),
    LAUNCH_SHORTCUT(15),
    TOGGLE_MUTE(16),
    MEDIA_PLAY_PAUSE(17),
    MEDIA_PREVIOUS(18),
    MEDIA_NEXT(19),
    PREVIOUS_APP(20),
    OPEN_NOTIFICATIONS(21),
    OPEN_QUICK_SETTINGS(22),
    LOCK_SCREEN(23),
    SCREENSHOT(24),
    POWER_MENU(25),
    KEEP_SCREEN_ON(26),
    SCROLL_TO_TOP(27),
    SCROLL_TO_BOTTOM(28),
    SHELL_COMMAND_PANEL(29),
    QUICK_TOOLS_OVERLAY(31),
    TOGGLE_DND(32),
    SCREEN_RECORD(33),
    TOGGLE_WIFI(34),
    TOGGLE_MOBILE_DATA(35),
    SWITCH_INPUT_METHOD(36),
    WIDGET_POPUP_OVERLAY(37),
    FLOATING_POINTER(38),
    SIMULATE_POINTER_SWIPE(39),
    POINTER_GESTURE_RECORDER(40),
    POINTER_REALTIME_GESTURE(41),
    OPEN_FLOATING_POINTER_RADIAL_MENU(42),
    OPEN_STASH_PANEL(43),
    EXECUTE_SHELL_COMMAND(44),
    FULLSCREEN_SCREENSHOT_PICK(45),
    SEARCH_PANEL(46),
    LOCK_SCREEN_AND_SILENCE_RING(47),
    LOCK_SCREEN_AND_MUTE_ALL(48),
    OPEN_CLIPBOARD_PANEL(49),
    CORNER_INNER_CANCEL(50),
    CORNER_INNER_PIN_WHEEL(51),
    SNOOZE_OVERLAYS(52),
    HONEYCOMB_LAUNCHER(53),
    REGIONAL_SCREENSHOT_PICK(54),
    CLIPBOARD_PICK(55),
    APP_RING_LAUNCHER(56),
    OPEN_CLIPBOARD_FLOAT(57),
    HOLOGRAPHIC_LAUNCHER(58),
    VOLUME_PANEL(59),
    SCREEN_TRANSLATE(60),
    REMIND_1M(61),
    REMIND_3M(62),
    REMIND_5M(63),
    REMIND_10M(64),
    REMIND_15M(65),
    UNIVERSAL_COPY(66),
    FREEZER_PANEL(67),
    REFREEZE(68),
    TOGGLE_AUTO_BRIGHTNESS(69),
    REMIND(70),
    VOICE_SEARCH(71),
    VOICE_ASSISTANT(72),
    TOGGLE_AUTO_ROTATE(73),
    FORCE_PORTRAIT(74),
    FORCE_LANDSCAPE(75),
    OPEN_INTERNET_PANEL(76),
    OPEN_VOLUME_PANEL(77),
    OPEN_LINK(78),
    CURRENT_APP_INFO(79),
    SIMULATE_KEY_EVENT(80),
    SCREEN_OFF_KEEP_AWAKE(81),
    PIN_TO_SCREEN(82),
    APP_CAROUSEL_SWITCHER(83),
    FOREGROUND_ACTIVITY_INSPECTOR(84),
    FINGERTIP_RING(85),
    /** Paste the current system clipboard content into the input field (FV gesture action 12). */
    CLIPBOARD_PASTE(86),
    /** 弹出时长选择，定时开启勿扰并在到期后恢复先前状态。 */
    TIMED_DND(87),
    /** 在当前界面查找关键字并高亮，支持自动滚动。 */
    SCREEN_SEARCH(88),
    /** 智能截图 (全屏/选区编辑裁剪与贴图) */
    SMART_SCREENSHOT(90),
    /** 音量增加一级（媒体流），同时弹出系统音量面板。 */
    VOLUME_UP(91),
    /** 音量减小一级（媒体流），同时弹出系统音量面板。 */
    VOLUME_DOWN(92),
    /** 强行停止当前前台应用：真杀进程（force-stop 语义），需 Shizuku / root。 */
    FORCE_STOP_CURRENT_APP(93),
    /** 快速启动轮盘：在触发点原地展开自定义同心环快捷轮盘。 */
    QUICK_WHEEL(94),

    /**
     * 「快捷菜单」：出厂即满的常用小工具聚合面板（聚合、零配置）。
     *
     * 与 [QUICK_TOOLS_OVERLAY]（「快速工具（悬浮窗）」，12 个系统开关磁贴）的分工：
     * 本动作打开的是**效率小工具**面板（单位换算 / 汇率 / 二维码 / 识码解析 / 密码 / 秒表），
     * 打开即有全部工具，用户不需要预先挑选、绑定或配置任何一项。
     */
    QUICK_MENU(95),

    /** 「运行宏」：把一条录制好的宏重放到它自己的目标 App 里；payload 是宏 id。 */
    RUN_MACRO(96),

    /** 「组合动作」：按顺序执行一串动作（不嵌套）；payload 是子动作的编码串。 */
    COMPOSITE(131),

    /**
     * 「组合动作（引用）」：payload = 组合库里的组合 id。
     *
     * 与 [COMPOSITE]（内联快照）不同，它**不保存步骤**：执行时实时读库，
     * 所以改库会同步到所有绑定手势；库里的组合被删掉时按“无动作”处理。
     */
    COMPOSITE_REF(132),

    /**
     * 「页面滚动」：打开一个竖排控制条，并用**被持续续接的划动手势**让页面平滑滚动。
     *
     * 松手后继续滚（用控制条改方向 / 调速 / 暂停 / 关闭）；速度 7 档，默认第 3 档。
     * 具体行为见 `com.slideindex.app.pagescroll`。
     */
    PAGE_SCROLL(97),

    /**
     * 「禁止触摸」：全屏吞掉所有触摸，屏幕对下面的应用完全无响应。
     *
     * 解除方式：在屏幕上画一个闭合的圈（见 `TouchBlockLoopDetector`）；双击黑屏后再双击亮屏可以继续用；
     * 最长 5 分钟后自动解除兜底。
     *
     * 另外还注册了 `ACTION_SCREEN_OFF` 做**静默兜底**（收到就撤窗），但它只是 best-effort：Flyme + Android 14+
     * 上会因进程冻结、AOD/doze、快速解锁而漏掉，所以**文案里不承诺"锁屏恢复"**，别把它当可靠路径。
     */
    TOUCH_BLOCK(98),

    /** 「屏幕控制」：悬浮触控板 + 自绘指针 + 4 方向键 + 4 导航键。 */
    SCREEN_CONTROL(99),

    /** 「屏幕绘制」：全屏实时标注层 + 浮动工具栏，可撤销/清空并导出。 */
    SCREEN_DRAW(100),

    /** 「微信扫一扫」：直接唤起微信扫一扫取景界面（`LauncherUI` + `LauncherUI.From.Scaner.Shortcut`）。 */
    WECHAT_SCAN(101),

    /** 「微信付款码」：直接唤起微信付款码（`BIZSHORTCUT` + `launch_type_offline_wallet`）。 */
    WECHAT_PAY_CODE(102),

    /** 「支付宝付款码」：直接唤起支付宝当面付/付款码（`FastStartActivity`）。 */
    ALIPAY_PAY_CODE(103),

    /** 「支付宝扫一扫」：直接唤起支付宝扫码界面（`alipays://…saId=10000007`）。 */
    ALIPAY_SCAN(104),

    /**
     * 「相册图片编辑」：弹系统图片选择器选一张图，选完直接进内置图片编辑器。
     *
     * 与「智能截图」「区域截图&取词」的区别：那两条是**先截屏再编辑**，本动作编辑的是**相册里已有的图**，
     * 所以动作名带「相册」前缀（编辑器自身的标题仍是「图片编辑」，见 `inspire_image_edit_title`）。
     * ⚠️ 以后若给本动作加上"剪贴板 / 分享 / 拖入"等相册以外的来源，这个名字就会误导，届时应改名。
     *
     * 取图用 `PickVisualMedia`（系统照片选择器），不需要任何读图权限；
     * 流程见 `com.slideindex.app.service.GalleryImageEditTrampolineActivity`。
     */
    GALLERY_IMAGE_EDIT(105),

    /** 「切换晃动手势」：把晃动页的总开关取反，可作为任意手势/槽位的动作。 */
    TOGGLE_SHAKE_GESTURE(106),

    /** 「文件浏览器」：打开独立浮窗，支持系统根目录 / Android/data / Root 数据目录。 */
    FILE_BROWSER(107),

    /**
     * 「切换悬浮球」：把悬浮球总开关取反，只影响悬浮球。
     *
     * 状态落在 `FLOAT_BALL_ENABLED` 里，所以跨重启保持、设置页同步；
     * 与「临时暂停悬浮层」（内存态 5 秒）不是一回事。
     */
    TOGGLE_FLOAT_BALL(108),

    /** 「阅读消息」：打开通知栏里最新一条可点开的通知。 */
    READ_LATEST_MESSAGE(109),

    /** 「小窗阅读消息」：在小窗里打开最新一条通知；小窗不可用时回落全屏。 */
    READ_LATEST_MESSAGE_SMALL_WINDOW(110),

    /** 「清空通知」：移除通知栏里所有可清除通知，并收起全部消息提醒。 */
    CLEAR_NOTIFICATIONS(111),

    /**
     * 「晃动菜单」：晃动后进入菜单状态（浮层按方向列出可用功能），再次按方向晃动执行该菜单里绑定的动作。
     *
     * payload 是菜单 id；菜单本体见 [com.slideindex.app.shake.ShakeMenu]。
     * 一个基础晃动方向绑定本动作后，这个方向就变成「打开某个菜单」而不是直接执行动作。
     */
    SHAKE_MENU(112),

    /**
     * 「NFC 开关」：把 NFC 取反。
     *
     * NFC 没有「第三方 App 直接开关」的公开 API（`NfcAdapter.enable()` 是 @SystemApi，且被
     * `WRITE_SECURE_SETTINGS` 拦住），但有两条不需要系统签名的路：给本应用授一次
     * `WRITE_SECURE_SETTINGS` 后进程内反射调用，或借 Shizuku 的 shell 身份直调 NFC 的 binder。
     * **不要用 `svc nfc`**：它在部分 ROM 上执行完不退出，等待进程结束会把主线程卡到 ANR。
     * 两条路都不通时执行器降级打开系统 NFC 设置页；没有 NFC 硬件的机型只吐一句提示。
     */
    TOGGLE_NFC(113),

    /** 「蓝牙开关」：把蓝牙取反；与 [TOGGLE_NFC] 同一套特权/降级策略（`cmd bluetooth_manager`）。 */
    TOGGLE_BLUETOOTH(114),

    /** 音量条：弹出音量键那种系统音量条，但不改变音量值。 */
    OPEN_VOLUME_SLIDER(115),

    /** 「自动同步」：系统账号的后台自动同步总开关（普通权限，无需 Shizuku）。 */
    TOGGLE_SYNC(116),

    /** 「夜间模式」：系统深色主题开关（需要 Shizuku 或修改系统设置 / 安全设置权限）。 */
    TOGGLE_DARK_MODE(117),

    /** 「飞行模式」：飞行模式开关（需要 Shizuku / root；否则执行器降级打开系统设置页）。 */
    TOGGLE_AIRPLANE(118),

    /** 「定位」：系统定位总开关（需要 Shizuku / root；否则降级打开系统定位设置页）。 */
    TOGGLE_LOCATION(119),

    /**
     * 「热点」：Wi-Fi 热点（网络共享）总开关。
     *
     * 系统没有公开 API 能开热点（`TetheringManager.startTethering` 要 signature 级权限），
     * 所以必须借特权进程（root / Shizuku）里直接调 `tethering` 服务；
     * 无特权时执行器降级打开系统无线设置页。
     */
    TOGGLE_HOTSPOT(120),

    /** 「放大镜」：系统无障碍放大，围绕触发点/手指实时放大，可重复触发关闭。 */
    MAGNIFIER(121),

    /** 指针专属：实时双指缩放（按住指针并移动 = 双指张合）。 */
    REALTIME_PINCH(122),

    /** 指针专属：实时滚动（按住指针并移动 = 连续短滑，推得越远滚得越快）。 */
    REALTIME_SCROLL(123),

    /** 「移动悬浮球」：进入自由挪球模式；长按悬浮球触发时可直接跟手拖动并吸附保存。 */
    MOVE_FLOAT_BALL(124),

    /** 「循环切换输入法」：在已启用的输入法之间依次切换。 */
    CYCLE_INPUT_METHOD(125),

    /** 「麦克风控制」：弹出控制菜单（切换、开启、静音）。 */
    MICROPHONE_MENU(126),

    /** 「响铃」：把铃声模式设成 / 切到响铃（菜单：切换 / 打开 / 关闭）。 */
    RINGER_RING(127),

    /** 「振动」：把铃声模式设成 / 切到振动（菜单：切换 / 打开 / 关闭）。 */
    RINGER_VIBRATE(128),

    /** 「静音」：把铃声模式设成 / 切到静音（菜单：切换 / 打开 / 关闭）。 */
    RINGER_SILENT(129),

    /**
     * 「浮动导航」：显示一条可拖动的返回 / 主屏 / 最近任务按钮条。
     *
     * 松手触发在抬手后显示；直接触发在越过触发距离时显示；持续触发在越过触发距离后进入
     * 跟手选择态，松手落在哪个键上就执行哪个导航键。
     */
    FLOAT_NAV(130),
    /** 小米私有迷你小窗（Shizuku）：挂起位置。 */
    XIAOMI_MINI_WINDOW(141),
    /** 组合动作里的等待步骤。 */
    DELAY(142),
    /** 智能长截图。 */
    LONG_SCREENSHOT(143),
    /** 「移动屏幕」：持续触发下抓一帧整屏截图，画面跟手平移，松手在准星落点模拟点击。 */
    MOVE_SCREEN(144),

    /** 「全局触控开关」：把「全局触控」页的多指手势总开关取反。 */
    TOGGLE_MULTI_TOUCH(145),

    /** 「微件组件」：按 componentType 弹出指定内置自定义组件独立悬浮窗。 */
    FLOAT_COMPONENT(147),

    /**
     * 「屏幕取色」：把「快捷菜单」里的吸管工具提成独立动作，绑定后一步直达取色页。
     *
     * 取色要一张冻结帧当底图（无障碍截图），所以依赖无障碍服务；宿主仍是
     * `QuickMenuOverlayWindow`（同一个 Session），只在打开时把页面预置成取色工具，
     * 不再要求用户先进工具列表再点一次。
     */
    SCREEN_COLOR_PICKER(148),

    /**
     * 「注入文本」：打开一个分组网格面板，点其中一条就把内容粘进当前输入框。
     *
     * 条目库是独立的小库（分组 + 条目，见 `InjectTextStore`）：纯文本直接注入，
     * Shell 条目跑完把**标准输出**注进去（典型用途：`curl` 取一段数据填进输入框）。
     * 无载荷：绑定只需要一个动作，具体用哪一条在面板里选。
     */
    INJECT_TEXT(149),

    /** 「最小化 Dock 栏」：Dock 内点击收起为边缘胶囊，全局触发在展开/收起间切换。 */
    TOGGLE_DOCK(150),

    /** 「Dock 栏开关」：切换 Dock 总开关（enabled），与设置页的“启用 Dock 栏”同语义。 */
    TOGGLE_DOCK_ENABLED(171),

    /** 「应用抽屉」：弹出悬浮应用网格抽屉，支持搜索与小窗/全屏启动。 */
    DOCK_APP_DRAWER(151),

    /**
     * 「系统扫码」：按厂商优先顺序拉起设备上已有的扫码器（ColorOS / 三星 / MIUI / 华为
     * → Google Play 服务 ML Kit 扫码界面 → ZXing）。本应用不内置扫码实现、不需要相机权限；
     * 这些都是厂商/谷歌的未公开入口，缺失时由执行器提示「未找到可用的扫码器」。
     */
    QR_SCAN(152),

    /**
     * 「快速分享」：打开 Google Play 服务 Quick Share / 附近分享的接收窗口
     * （`com.google.android.gms.nearby.sharing.UNIFIED`，**不携带任何内容**）；
     * GMS 入口不可用时退回三星 ShareLive / 小米互传的启动入口。均为未公开入口。
     */
    QUICK_SHARE(153),
    TEXT_UNDO(154),
    TEXT_REDO(155),
    TEXT_COPY(156),
    TEXT_CUT(157),
    TEXT_SELECT_ALL(159),
    TEXT_DELETE(160),
    SELECT_WORD_AT_CURSOR(161),
    EDIT_TOOLBAR(162),
    MOVE_CURSOR(163),
    TEXT_CLEAR_ALL(164),
    TEXT_CLEAR_BEFORE_CURSOR(165),
    SELECT_BEFORE_CURSOR(166),
    SELECT_AFTER_CURSOR(167),

    /**
     * 「钉图拼图」：把屏幕上所有钉图（钉住的图片）收集起来，作为图片源打开拼图工具。
     * 没有钉图时给提示，不打开空面板。
     */
    PIN_COLLAGE(168),

    /**
     * 「随选朗读」：显示或隐藏 Google Select to Speak 的控制面板。
     *
     * 只拉起 Android Accessibility Suite 的导出入口；服务未启用时由目标 App 引导开启。
     */
    SELECT_TO_SPEAK(169),

    /** 「即圈即搜」：通过移植自 MiCTS 的 LSPosed 链路唤起 Google Circle to Search。 */
    CIRCLE_TO_SEARCH(170),
    /** 「快速记待办」：直接打开待办页的新建待办悬浮窗。 */
    QUICK_TODO(174),

    /** 「待办侧边栏」：从屏幕侧边打开待办面板。 */
    TODO_SIDEBAR(175),

    /** 「待办识别」：识别屏幕文字并按规则/AI 场景新建待办。 */
    TODO_RECOGNIZE(172),

    /** 「语音转待办」：录音并离线转文字，再由 AI 生成待办。 */
    VOICE_TODO(173),

    /** 「媒体静音」：一键静音或取消静音媒体音量（`STREAM_MUSIC`）。 */
    MEDIA_MUTE(176),

    /** 「音乐识别」：优先通过 Shazam 后台磁贴静默识曲，否则小窗唤起 Google 听歌识曲。 */
    MUSIC_RECOGNITION(177),

    /** 「音视控制中心」：居中双 Tab 悬浮大面板（声音 / 显示）。 */
    AV_CONTROL_CENTER(178),

    /** 「双环齿轮启动器」：双同心圆环旋转启动器（支持多组齿轮与动作槽位）。 */
    DUAL_RING_LAUNCHER(179),

    /** 「一键隐身」：挂起看门狗并临时停用无障碍服务，避开银行/风控检测。 */
    MASTER_CLOAK(180),
    ;

    companion object {
        /**
         * 解析已保存的类型 id。158 曾被未发布的独立「文本粘贴」占用，
         * 现在统一回旧「粘贴」(86)，避免已保存的绑定变成无动作。
         */
        fun fromStoredId(id: Int): GestureActionType? =
            if (id == LEGACY_TEXT_PASTE_ID) CLIPBOARD_PASTE else entries.firstOrNull { it.id == id }

        fun fromId(id: Int): GestureActionType = fromStoredId(id) ?: NONE

        private const val LEGACY_TEXT_PASTE_ID = 158
    }
}

/**
 * 某一级轮盘的**形态覆盖方式**（呼出轮盘时用）。
 *
 * 单列成枚举是因为 `:core:gesture` 不依赖 `:core:overlay-layout`（避免模块循环），
 * 不能直接用那边的 `QuickWheelShape`；由调用方（浮层）做一次映射。
 */
enum class QuickWheelLaunchLevelShape {
    /** 跟随轮盘自身配置的该级形态。 */
    FOLLOW,

    /** 强制该级为圆形。 */
    CIRCLE,

    /** 强制该级为矩形。 */
    RECT,
}

/**
 * 绑定「快捷轮盘」动作时选择的**呼出形态**。
 *
 * - 四个组合值（[CIRCLE_CIRCLE] / [CIRCLE_RECT] / [RECT_CIRCLE] / [RECT_RECT]）读法固定为
 *   「**一级 + 二级**」：前一个词是一级形态，后一个是二级形态。例如 [CIRCLE_RECT] = 一级圆形、二级矩形。
 *   它们都**忽略**轮盘自身配置的形态，但仍沿用对应形态各自保存的那套外观参数
 *   （每个轮盘都同时存着圆形 / 矩形两套参数，因此两种形态的调参都不会丢）；
 * - [CIRCLE] / [RECT] 是**旧值**：只覆盖一级形态，二级继续跟随轮盘自身设置。保留原语义是为了
 *   让已保存的绑定行为不变（新绑定一般直接用上面的组合值）；
 * - [DEFAULT]：两级都跟随轮盘自身配置，载荷与旧版逐字节一致（仅 wheelId）。
 *
 * 之所以在 `:core:gesture` 内自定义而不直接用 `:core:overlay-layout` 的 `QuickWheelShape`，
 * 是因为 `:core:gesture` 不依赖 `:core:overlay-layout`（避免模块循环）。
 */
enum class QuickWheelLaunchShape {
    /** 两级都跟随轮盘设置（旧版默认）。 */
    DEFAULT,

    /** 一级圆形、二级圆形。 */
    CIRCLE_CIRCLE,

    /** 一级圆形、二级矩形。 */
    CIRCLE_RECT,

    /** 一级矩形、二级圆形。 */
    RECT_CIRCLE,

    /** 一级矩形、二级矩形。 */
    RECT_RECT,

    /** 旧值：只覆盖一级为圆形，二级跟随轮盘设置。 */
    CIRCLE,

    /** 旧值：只覆盖一级为矩形，二级跟随轮盘设置。 */
    RECT,
    ;

    /** 一级形态覆盖；[QuickWheelLaunchLevelShape.FOLLOW] 表示用轮盘自身的一级形态。 */
    val primaryLevel: QuickWheelLaunchLevelShape
        get() = when (this) {
            DEFAULT -> QuickWheelLaunchLevelShape.FOLLOW
            CIRCLE, CIRCLE_CIRCLE, CIRCLE_RECT -> QuickWheelLaunchLevelShape.CIRCLE
            RECT, RECT_CIRCLE, RECT_RECT -> QuickWheelLaunchLevelShape.RECT
        }

    /** 二级形态覆盖；[QuickWheelLaunchLevelShape.FOLLOW] 表示用轮盘自身的二级形态。 */
    val secondaryLevel: QuickWheelLaunchLevelShape
        get() = when (this) {
            DEFAULT, CIRCLE, RECT -> QuickWheelLaunchLevelShape.FOLLOW
            CIRCLE_CIRCLE, RECT_CIRCLE -> QuickWheelLaunchLevelShape.CIRCLE
            CIRCLE_RECT, RECT_RECT -> QuickWheelLaunchLevelShape.RECT
        }

    companion object {
        fun fromName(value: String?): QuickWheelLaunchShape =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * 轮盘呼出时**圆心的锚点**（动作绑定处可选，默认 [TOUCH_DOWN]）。
 *
 * - [TOUCH_DOWN]（默认）：圆心 = **手指按下的位置**。边缘触钮本来就在屏边，所以等于"从触钮长出来"；
 *   位置稳定、可预测（同一个触钮每次都在同一处）。代价：贴边时整圆必然越界，
 *   运行时的自适应求解会自动把扇区收窄成半圆 / 90°。
 * - [FOLLOW_FINGER]：圆心 = **动作被触发那一帧的手指位置**（出现后不再跟随手指，只有高亮跟随）。
 *   滑得越远圆心越靠内，能容纳更完整的圆；代价是位置随滑动距离 / 触发模式（即时 / 松手）漂移。
 * - [TRIGGER_CENTER]：圆心 = **本次命中的触钮 capture 条带的几何中心**（不含光晕的视觉外观）。
 *   与手指按下点、滑动距离、触发模式都无关，适合要「呼出位置绝对固定」的场景；多触钮时各自
 *   取自己那一条的中心。非手势入口拿不到触钮几何时退回按下点 / 触发点。
 *
 * 旧值 `EDGE`（投影到最近的一条边）已废弃：边缘触钮的按下点本来就在边上，再投影属于重复计算；
 * 读取旧记录时等价映射为 [TOUCH_DOWN]。
 */
enum class QuickWheelAnchorMode {
    /** 触发时的位置（旧称"跟手"）。 */
    FOLLOW_FINGER,

    /** 手指按下的位置（默认；旧值 `EDGE` 也映射到这里）。 */
    TOUCH_DOWN,

    /** 触钮 capture 条带的几何中心（固定圆心）。 */
    TRIGGER_CENTER,
    ;

    companion object {
        fun fromName(value: String?): QuickWheelAnchorMode = when (value) {
            // 旧记录「贴边」：边缘触钮的按下点本身贴边，映射到按下点即可。
            "EDGE" -> TOUCH_DOWN
            else -> entries.firstOrNull { it.name == value } ?: TOUCH_DOWN
        }
    }
}

sealed class GestureAction {
    abstract val type: GestureActionType
    abstract val payload: String

    data object OpenIndex : GestureAction() {
        override val type = GestureActionType.OPEN_INDEX
        override val payload = ""
    }

    data class LaunchApp(
        val packageName: String,
        /** 该绑定自己的启动形态；落库编码见 [com.slideindex.app.launcher.QuickLauncherItemCodec]。 */
        val windowMode: LaunchWindowMode = LaunchWindowMode.FOLLOW_GLOBAL,
        /** 0 = 主实例；>0 = 应用分身/工作资料所在的 user。 */
        val cloneUserId: Int = 0,
    ) : GestureAction() {
        override val type = GestureActionType.LAUNCH_APP
        override val payload = packageName
    }

    data class LaunchShortcut(
        val payloadKey: String,
        val label: String = "",
    ) : GestureAction() {
        override val type = GestureActionType.LAUNCH_SHORTCUT
        override val payload = payloadKey

        companion object {
            fun dynamic(packageName: String, shortcutId: String, label: String = "") =
                LaunchShortcut(
                    payloadKey = GestureShortcutPayload.encodeDynamic(packageName, shortcutId, label),
                    label = label,
                )

            fun component(componentFlat: String, label: String = "") =
                LaunchShortcut(
                    payloadKey = GestureShortcutPayload.encodeComponent(componentFlat, label),
                    label = label,
                )

            fun intent(intentUri: String, label: String = "", hostPackage: String? = null) =
                LaunchShortcut(
                    payloadKey = GestureShortcutPayload.encodeIntent(intentUri, label, hostPackage),
                    label = label,
                )

            fun intents(intentUris: List<String>, label: String = "", hostPackage: String? = null) =
                LaunchShortcut(
                    payloadKey = GestureShortcutPayload.encodeIntents(intentUris, label, hostPackage),
                    label = label,
                )

            fun fromPayload(payload: String): LaunchShortcut {
                val decoded = GestureShortcutPayload.decode(payload)
                return LaunchShortcut(
                    payloadKey = payload,
                    label = decoded?.label.orEmpty(),
                )
            }
        }
    }

    /**
     * 快速启动器面板。
     *
     * @param panelId 面板 id；空串表示取第一个面板。
     * @param pinned 钉住：呼出后面板常驻。点面板里的动作不再关闭面板，点面板外部也不关闭
     *   （外部触摸直接落到下面的应用），只有再划一次同一手势、面板上的关闭按钮或锁屏才收起。
     * @param pinCurrentApp 只钉在钉住那一刻的前台应用里：切走自动隐藏，切回原样恢复。
     *   仅在 [pinned] 为 true 时有意义。
     */
    data class QuickLauncher(
        val panelId: String = "",
        val pinned: Boolean = false,
        val pinCurrentApp: Boolean = false,
    ) : GestureAction() {
        override val type = GestureActionType.QUICK_LAUNCHER

        // 不钉住时载荷与旧版**完全一致**（仅 panelId），不影响已保存的记录；
        // 只有真的钉住时才追加第二段（1 = 钉住，2 = 钉住且只在本应用）。
        override val payload: String = buildString {
            append(panelId)
            if (!pinned) return@buildString
            append(PIN_SEP)
            append(if (pinCurrentApp) "2" else "1")
        }

        companion object {
            /** 载荷内各段的分隔符（SOH；面板 id 是 UUID，不会出现该控制字符）。 */
            private const val PIN_SEP = '\u0001'

            /** 从裸载荷解析；段缺失 / 非法时按「仅 panelId、不钉住」处理（向后兼容）。 */
            fun parse(raw: String): QuickLauncher {
                val parts = raw.split(PIN_SEP)
                val panelId = parts[0]
                return when (parts.getOrNull(1)?.trim()) {
                    "2" -> QuickLauncher(panelId = panelId, pinned = true, pinCurrentApp = true)
                    "1" -> QuickLauncher(panelId = panelId, pinned = true)
                    else -> QuickLauncher(panelId = panelId)
                }
            }
        }
    }

    data object TaskSwitcher : GestureAction() {
        override val type = GestureActionType.TASK_SWITCHER
        override val payload = ""
    }

    data object Back : GestureAction() {
        override val type = GestureActionType.BACK
        override val payload = ""
    }

    data object Home : GestureAction() {
        override val type = GestureActionType.HOME
        override val payload = ""
    }

    data object Recents : GestureAction() {
        override val type = GestureActionType.RECENTS
        override val payload = ""
    }

    /** 按组件类型弹出内置自定义组件独立悬浮窗（例如 `"hot_news"`）。 */
    data class FloatComponent(val componentType: String = "hot_news") : GestureAction() {
        override val type = GestureActionType.FLOAT_COMPONENT
        override val payload: String get() = componentType
    }

    data object CloseCurrentApp : GestureAction() {
        override val type = GestureActionType.CLOSE_CURRENT_APP
        override val payload = ""
    }

    /**
     * 强行停止当前前台应用。
     *
     * 与 [CloseCurrentApp] 的区别：后者只把任务从最近任务列表里移除（等同 OHO+ 划卡片），
     * 持有前台服务 / 正在播放媒体的应用仍会继续运行；本动作直接强杀进程。
     */
    data object ForceStopCurrentApp : GestureAction() {
        override val type = GestureActionType.FORCE_STOP_CURRENT_APP
        override val payload = ""
    }

    data class FreeWindowCurrentApp(
        /** 检测到已有小窗时：先把旧小窗恢复全屏，再把当前前台转小窗。 */
        val swapExisting: Boolean = false,
    ) : GestureAction() {
        override val type = GestureActionType.FREE_WINDOW_CURRENT_APP
        override val payload = if (swapExisting) "1" else ""
    }

    /** 小米私有迷你小窗（Shizuku）。 */
    data class XiaomiMiniWindow(
        val position: XiaomiMiniWindowPosition = XiaomiMiniWindowPosition.RIGHT_TOP,
    ) : GestureAction() {
        override val type = GestureActionType.XIAOMI_MINI_WINDOW
        override val payload = position.id.toString()
    }

    /** 组合动作里的固定等待。 */
    data class Delay(val durationMs: Int = 1000) : GestureAction() {
        override val type = GestureActionType.DELAY
        override val payload = durationMs.coerceIn(0, 120_000).toString()
    }

    data object LongScreenshot : GestureAction() {
        override val type = GestureActionType.LONG_SCREENSHOT
        override val payload = ""
    }

    data object ClickPassthrough : GestureAction() {
        override val type = GestureActionType.CLICK_PASSTHROUGH
        override val payload = ""
    }

    /** 「手电筒」：默认切换；也可指定打开 / 关闭（幂等目标态）。 */
    data class Flashlight(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.FLASHLIGHT
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    data object AdjustVolume : GestureAction() {
        override val type = GestureActionType.ADJUST_VOLUME
        override val payload = ""
    }

    data class AdjustBrightness(
        val curve: BrightnessCurve = BrightnessCurve.LINEAR,
    ) : GestureAction() {
        override val type = GestureActionType.ADJUST_BRIGHTNESS
        override val payload = curve.id.toString()
    }

    data object LaunchAssistant : GestureAction() {
        override val type = GestureActionType.LAUNCH_ASSISTANT
        override val payload = ""
    }

    data object CircleToSearch : GestureAction() {
        override val type = GestureActionType.CIRCLE_TO_SEARCH
        override val payload = ""
    }

    data object VoiceSearch : GestureAction() {
        override val type = GestureActionType.VOICE_SEARCH
        override val payload = ""
    }

    data object VoiceAssistant : GestureAction() {
        override val type = GestureActionType.VOICE_ASSISTANT
        override val payload = ""
    }

    /**
     * 「声音模式」：三档循环（响铃 → 振动 → 静音 → 响铃）。
     *
     * 新绑定只有「切换」一种用法（UI 不再提供档位菜单，档位各自由 [RingerRing] /
     * [RingerVibrate] / [RingerSilent] 承担）。保留 [ringerMode] 只为**旧数据兼容**：
     * 以前存下来的 payload 1/2/3 仍按"该档开关"执行（见 [RingerMode.resolve]）。
     */
    data class ToggleMute(
        override val ringerMode: RingerMode = RingerMode.TOGGLE,
    ) : GestureAction(), RingerCapable {
        override val type = GestureActionType.TOGGLE_MUTE
        override val payload = ringerMode.encoded
        override fun withRingerMode(mode: RingerMode) = copy(ringerMode = mode)
    }

    /**
     * 「响铃」独立动作：payload 是 [ToggleMode]。
     *
     * 打开 = 设成响铃；关闭 = 退出响铃（回静音）；切换 = 不在响铃就进、在响铃就退出。
     */
    data class RingerRing(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.RINGER_RING
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /**
     * 「振动」独立动作：payload 是 [ToggleMode]。
     *
     * 打开 = 设成振动；关闭 = 退出振动（回响铃）；切换 = 不在振动就进、在振动就退出。
     */
    data class RingerVibrate(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.RINGER_VIBRATE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /**
     * 「静音」独立动作：payload 是 [ToggleMode]。
     *
     * 打开 = 设成静音；关闭 = 退出静音（回响铃）；切换 = 不在静音就进、在静音就退出。
     */
    data class RingerSilent(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.RINGER_SILENT
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    data object MediaPlayPause : GestureAction() {
        override val type = GestureActionType.MEDIA_PLAY_PAUSE
        override val payload = ""
    }

    data object MediaPrevious : GestureAction() {
        override val type = GestureActionType.MEDIA_PREVIOUS
        override val payload = ""
    }

    data object MediaNext : GestureAction() {
        override val type = GestureActionType.MEDIA_NEXT
        override val payload = ""
    }

    data class MediaMute(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.MEDIA_MUTE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    data object MusicRecognition : GestureAction() {
        override val type = GestureActionType.MUSIC_RECOGNITION
        override val payload = ""
    }

    /** 音视控制中心大面板；[initialTab]：0=声音，1=显示。 */
    data class AvControlCenter(val initialTab: Int = 0) : GestureAction() {
        override val type = GestureActionType.AV_CONTROL_CENTER
        override val payload: String get() = initialTab.toString()

        companion object {
            fun fromPayload(raw: String): AvControlCenter =
                AvControlCenter(raw.toIntOrNull()?.coerceIn(0, 1) ?: 0)
        }
    }

    /** 双环齿轮启动器。 */
    data object DualRingLauncher : GestureAction() {
        override val type = GestureActionType.DUAL_RING_LAUNCHER
        override val payload = ""
    }

    /** 一键隐身 / 银行风控避嫌模式。 */
    data object MasterCloak : GestureAction() {
        override val type = GestureActionType.MASTER_CLOAK
        override val payload = ""
    }

    data object PreviousApp : GestureAction() {
        override val type = GestureActionType.PREVIOUS_APP
        override val payload = ""
    }

    data object OpenNotifications : GestureAction() {
        override val type = GestureActionType.OPEN_NOTIFICATIONS
        override val payload = ""
    }

    data object OpenQuickSettings : GestureAction() {
        override val type = GestureActionType.OPEN_QUICK_SETTINGS
        override val payload = ""
    }

    data object LockScreen : GestureAction() {
        override val type = GestureActionType.LOCK_SCREEN
        override val payload = ""
    }

    data object LockScreenAndSilenceRing : GestureAction() {
        override val type = GestureActionType.LOCK_SCREEN_AND_SILENCE_RING
        override val payload = ""
    }

    data object LockScreenAndMuteAll : GestureAction() {
        override val type = GestureActionType.LOCK_SCREEN_AND_MUTE_ALL
        override val payload = ""
    }

    data object Screenshot : GestureAction() {
        override val type = GestureActionType.SCREENSHOT
        override val payload = ""
    }

    /** Captures the full screen via accessibility screenshot and opens the text pick panel. */
    data object FullscreenScreenshotPick : GestureAction() {
        override val type = GestureActionType.FULLSCREEN_SCREENSHOT_PICK
        override val payload = ""
    }

    /** Opens the search panel overlay with text/image search. */
    data object SearchPanel : GestureAction() {
        override val type = GestureActionType.SEARCH_PANEL
        override val payload = ""
    }

    /** Opens the standalone file browser overlay. */
    data object FileBrowser : GestureAction() {
        override val type = GestureActionType.FILE_BROWSER
        override val payload = ""
    }

    data object PowerMenu : GestureAction() {
        override val type = GestureActionType.POWER_MENU
        override val payload = ""
    }

    data object KeepScreenOn : GestureAction() {
        override val type = GestureActionType.KEEP_SCREEN_ON
        override val payload = ""
    }

    data object ScrollToTop : GestureAction() {
        override val type = GestureActionType.SCROLL_TO_TOP
        override val payload = ""
    }

    data object ScrollToBottom : GestureAction() {
        override val type = GestureActionType.SCROLL_TO_BOTTOM
        override val payload = ""
    }

    data object ShellCommandPanel : GestureAction() {
        override val type = GestureActionType.SHELL_COMMAND_PANEL
        override val payload = ""
    }

    /** Opens an external URL, deeplink, or intent URI. */
    data class OpenLink(
        val url: String,
        val label: String = "",
    ) : GestureAction() {
        override val type = GestureActionType.OPEN_LINK
        override val payload = encodePayload(url, label)

        companion object {
            /** 勿用 \\u001F：与 [com.slideindex.app.launcher.QuickLauncherItemCodec] 多项拼接分隔符冲突。 */
            private const val SEP = '\u001D'
            private const val LEGACY_LABEL_SEP = '\u001F'

            fun encodePayload(url: String, label: String): String {
                val trimmedUrl = url.trim()
                val trimmedLabel = label.trim()
                return if (trimmedLabel.isBlank()) {
                    trimmedUrl
                } else {
                    "$trimmedUrl$SEP$trimmedLabel"
                }
            }

            fun fromPayload(payload: String): OpenLink {
                val separatorIndex = indexOfLabelSeparator(payload)
                if (separatorIndex < 0) {
                    return OpenLink(url = payload.trim())
                }
                return OpenLink(
                    url = payload.substring(0, separatorIndex).trim(),
                    label = payload.substring(separatorIndex + 1).trim(),
                )
            }

            private fun indexOfLabelSeparator(payload: String): Int {
                var best = -1
                for (sep in charArrayOf(SEP, LEGACY_LABEL_SEP)) {
                    val index = payload.indexOf(sep)
                    if (index >= 0 && (best < 0 || index < best)) {
                        best = index
                    }
                }
                return best
            }
        }
    }

    /** Runs a saved shell command when the gesture fires. */
    data class ExecuteShellCommand(
        val command: String = "",
    ) : GestureAction() {
        override val type = GestureActionType.EXECUTE_SHELL_COMMAND
        override val payload = command
    }

    /** Samsung OHO+ style quick-tools popup, rendered top-level via [com.slideindex.app.overlay.OhoQuickToolsOverlayWindow]. */
    data object QuickToolsOverlay : GestureAction() {
        override val type = GestureActionType.QUICK_TOOLS_OVERLAY
        override val payload = ""
    }

    /** 「快捷菜单」面板，由 `com.slideindex.app.overlay.quickmenu.QuickMenuOverlayWindow` 顶层渲染。 */
    data object QuickMenu : GestureAction() {
        override val type = GestureActionType.QUICK_MENU
        override val payload = ""
    }

    /**
     * 「屏幕取色」：直接打开快捷菜单面板并落在取色页（`QuickMenuTool.COLOR_PICKER`）。
     *
     * 无载荷：取色参数（取色速度、历史）都在那个工具页自己的存储里，绑定只需要一个动作。
     */
    data object ScreenColorPicker : GestureAction() {
        override val type = GestureActionType.SCREEN_COLOR_PICKER
        override val payload = ""
    }

    /**
     * 「注入文本」：面板里选条目 → 关面板 → 粘进聚焦输入框。
     *
     * [entryId] 非空表示**直接绑定某一条**：触发即注入，不再弹面板
     * （轮盘/手势里放一条常用文本时用这个）。
     */
    data class InjectText(val entryId: String = "") : GestureAction() {
        override val type = GestureActionType.INJECT_TEXT
        override val payload = entryId
    }

    data object TextUndo : GestureAction() {
        override val type = GestureActionType.TEXT_UNDO
        override val payload = ""
    }

    data object TextRedo : GestureAction() {
        override val type = GestureActionType.TEXT_REDO
        override val payload = ""
    }

    data object TextCopy : GestureAction() {
        override val type = GestureActionType.TEXT_COPY
        override val payload = ""
    }

    data object TextCut : GestureAction() {
        override val type = GestureActionType.TEXT_CUT
        override val payload = ""
    }

    data object TextSelectAll : GestureAction() {
        override val type = GestureActionType.TEXT_SELECT_ALL
        override val payload = ""
    }

    data object TextDelete : GestureAction() {
        override val type = GestureActionType.TEXT_DELETE
        override val payload = ""
    }

    data object TextClearAll : GestureAction() {
        override val type = GestureActionType.TEXT_CLEAR_ALL
        override val payload = ""
    }

    data object TextClearBeforeCursor : GestureAction() {
        override val type = GestureActionType.TEXT_CLEAR_BEFORE_CURSOR
        override val payload = ""
    }

    data object SelectBeforeCursor : GestureAction() {
        override val type = GestureActionType.SELECT_BEFORE_CURSOR
        override val payload = ""
    }

    data object SelectAfterCursor : GestureAction() {
        override val type = GestureActionType.SELECT_AFTER_CURSOR
        override val payload = ""
    }

    data object SelectWordAtCursor : GestureAction() {
        override val type = GestureActionType.SELECT_WORD_AT_CURSOR
        override val payload = ""
    }

    data object EditToolbar : GestureAction() {
        override val type = GestureActionType.EDIT_TOOLBAR
        override val payload = ""
    }

    data class MoveCursor(val movement: CursorMovement = CursorMovement.NEXT_CHARACTER) : GestureAction() {
        override val type = GestureActionType.MOVE_CURSOR
        override val payload: String get() = movement.name
    }

    /** 「最小化 Dock 栏」：收起为边缘胶囊，再次全局触发可展开。 */
    data object ToggleDock : GestureAction() {
        override val type = GestureActionType.TOGGLE_DOCK
        override val payload: String = ""
    }

    /** 「Dock 栏开关」：持久化切换 Dock 总开关，不碰折叠/展开状态。 */
    data object ToggleDockEnabled : GestureAction() {
        override val type = GestureActionType.TOGGLE_DOCK_ENABLED
        override val payload: String = ""
    }

    /** 「应用抽屉」：弹出悬浮应用网格抽屉。 */
    data object DockAppDrawer : GestureAction() {
        override val type = GestureActionType.DOCK_APP_DRAWER
        override val payload: String = ""
    }

    /**
     * 「晃动菜单」：打开一张预置的方向动作表，并进入菜单状态。
     *
     * payload 是菜单 id（见 `ShakeMenu`）。选中后由晃动浮层列出该菜单的各方向功能，
     * 用户再按方向晃动一次才执行具体动作；菜单里没配置的方向什么都不做。
     */
    data class OpenShakeMenu(
        val menuId: String = "",
    ) : GestureAction() {
        override val type = GestureActionType.SHAKE_MENU
        override val payload = menuId
    }

    /**
     * 「运行宏」：把一条宏重放到它自己的目标 App 里。
     *
     * 只保存宏 id —— 宏本体在独立存储里（见 `com.slideindex.app.macro.MacroStore`），
     * 所以宏改名/改步骤不需要动任何绑定；宏被删掉后绑定会退化成无效动作。
     */
    data class RunMacro(
        val macroId: String = "",
    ) : GestureAction() {
        override val type = GestureActionType.RUN_MACRO
        override val payload = macroId
    }

    /**
     * 「页面滚动」：打开一个竖排控制条，并用**被持续续接的划动手势**让页面平滑滚动。
     *
     * 松手后继续滚（用控制条改方向 / 调速 / 暂停 / 关闭）；速度 7 档，默认第 3 档。
     * 运行时实现见 `com.slideindex.app.pagescroll`。
     */
    /**
     * 「组合动作」：按顺序执行多个动作。
     *
     * 不允许嵌套（编码/解码和选择器都会过滤 Composite）；空组合等价于无动作。
     * payload 采用「typeId + 长度 + 正文」拼接，避免子动作正文里的分隔符歧义。
     */
    data class Composite(
        val actions: List<GestureAction> = emptyList(),
    ) : GestureAction() {
        override val type = GestureActionType.COMPOSITE
        override val payload: String = encodeChildren(actions)

        companion object {
            /**
             * 子动作分隔符。
             *
             * ⚠️ 不能用 `\u001F`：它同时是 `GestureRuleCodec`（触钮规则）的字段分隔符，
             * 组合 2 个以上动作时 payload 会多出分隔符，规则解码按段数判断就会失败，
             * 动作变成 None（反馈：触钮里配两个动作后“没选中组合动作”）。
             * `\u0003` 在动作正文里不会被任何编码器使用。
             */
            private const val CHILD_SEP = '\u0003'
            private const val FIELD_SEP = '\u001E'

            fun encodeChildren(actions: List<GestureAction>): String =
                actions
                    .filter { it.type != GestureActionType.NONE && it !is Composite }
                    .joinToString(CHILD_SEP.toString()) { child ->
                        // 复用 QuickLauncherItemCodec 的正文编码：LaunchApp 会把 cloneUserId 与
                        // LaunchWindowMode 一并编进正文。直接用 child.payload 只有包名，
                        // 小窗形态会在组合保存时被静默丢弃，运行时回落 FOLLOW_GLOBAL（全屏）。
                        val body = com.slideindex.app.launcher.QuickLauncherItemCodec
                            .encodeActionBody(child)
                        "${child.type.id}$FIELD_SEP${body.length}$FIELD_SEP$body"
                    }

            fun parse(payload: String): Composite {
                if (payload.isBlank()) return Composite()
                val children = payload.split(CHILD_SEP).mapNotNull { part ->
                    val first = part.indexOf(FIELD_SEP)
                    if (first <= 0) return@mapNotNull null
                    val second = part.indexOf(FIELD_SEP, first + 1)
                    if (second <= first) return@mapNotNull null
                    val typeId = part.substring(0, first).toIntOrNull() ?: return@mapNotNull null
                    val length = part.substring(first + 1, second).toIntOrNull() ?: return@mapNotNull null
                    val body = part.substring(second + 1)
                    if (body.length != length) return@mapNotNull null
                    // 旧版 DELAY(132) / XIAOMI_MINI_WINDOW(131) 与 COMPOSITE_REF / COMPOSITE
                    // 共用过 id。纯数字正文只能来自这两个新动作，先按旧 id 兼容解析。
                    if (typeId == 132) {
                        body.toIntOrNull()?.let { return@mapNotNull Delay(it) }
                    }
                    if (typeId == 131) {
                        body.toIntOrNull()?.let {
                            return@mapNotNull XiaomiMiniWindow(XiaomiMiniWindowPosition.fromId(it))
                        }
                    }
                    val childType = GestureActionType.fromStoredId(typeId)
                        ?: return@mapNotNull null
                    if (childType == GestureActionType.COMPOSITE) return@mapNotNull null
                    // 与 encodeChildren 同源：LaunchApp 的 clone/启动形态后缀在这里解析回来。
                    com.slideindex.app.launcher.QuickLauncherItemCodec
                        .decodeActionBody(childType, body)
                }
                return Composite(children)
            }
        }
    }

    /**
     * 引用组合库里的组合：payload = 组合 id。
     *
     * 执行时按 id 去库里取步骤（改库全局生效）；找不到时按无动作处理。
     */
    data class CompositeRef(
        val presetId: String,
    ) : GestureAction() {
        override val type = GestureActionType.COMPOSITE_REF
        override val payload = presetId
    }

    data object PageScroll : GestureAction() {
        override val type = GestureActionType.PAGE_SCROLL
        override val payload = ""
    }

    /**
     * 「放大镜」：调用系统无障碍放大（`MagnificationController`），把触发点周围实时放大。
     *
     * 不抓屏、不弹录屏授权。普通触发（松手/即时）= 开关式；持续触发 = 按住放大、松手恢复。
     */
    data object Magnifier : GestureAction() {
        override val type = GestureActionType.MAGNIFIER
        override val payload = ""
    }

    /**
     * 「随选朗读」：切换 Google Select to Speak 的悬浮控制面板。
     *
     * 目标 App 未启用无障碍服务时会跳自己的欢迎页；本应用不修改该服务的开关。
     */
    data object SelectToSpeak : GestureAction() {
        override val type = GestureActionType.SELECT_TO_SPEAK
        override val payload = ""
    }

    /** 指针专属：实时双指缩放。 */
    data object PointerPinchZoom : GestureAction() {
        override val type = GestureActionType.REALTIME_PINCH
        override val payload = ""
    }

    /** 指针专属：实时滚动。 */
    data object PointerRealtimeScroll : GestureAction() {
        override val type = GestureActionType.REALTIME_SCROLL
        override val payload = ""
    }

    /**
     * Samsung OHO+ style widget popup hosting system App Widgets via
     * [com.slideindex.app.overlay.WidgetPopupOverlayWindow].
     *
     * @param panelId 打开时停在哪一页（`WidgetPanelPage.id` 的十进制字符串）。
     *   空串 = 第一页：旧数据没有这个字段，解析出来就是空串，行为与以前一致。
     */
    data class WidgetPopupOverlay(val panelId: String = "") : GestureAction() {
        override val type = GestureActionType.WIDGET_POPUP_OVERLAY
        override val payload = panelId
    }
    /** Edge-gesture regional screenshot & text pick (no persistent float ball). */
    data object RegionalScreenshotPick : GestureAction() {
        override val type = GestureActionType.REGIONAL_SCREENSHOT_PICK
        override val payload = ""
    }

    /**
     * 「钉图拼图」：收集屏幕上所有钉图中的图片（按钉图顺序），打开拼图工具并预置这些图片。
     */
    data object PinCollage : GestureAction() {
        override val type = GestureActionType.PIN_COLLAGE
        override val payload = ""
    }

    /** Opens the float-ball stash panel via [com.slideindex.app.overlay.FloatBallStashPanel]. */
    data object StashPanel : GestureAction() {
        override val type = GestureActionType.OPEN_STASH_PANEL
        override val payload = ""
    }

    data object QuickTodo : GestureAction() {
        override val type = GestureActionType.QUICK_TODO
        override val payload = ""
    }

    data object TodoSidebar : GestureAction() {
        override val type = GestureActionType.TODO_SIDEBAR
        override val payload = ""
    }

    data object TodoRecognize : GestureAction() {
        override val type = GestureActionType.TODO_RECOGNIZE
        override val payload = ""
    }

    data object VoiceTodo : GestureAction() {
        override val type = GestureActionType.VOICE_TODO
        override val payload = ""
    }

    /** Opens the float-ball clipboard tab via [com.slideindex.app.overlay.FloatBallStashPanel]. */
    data object ClipboardPanel : GestureAction() {
        override val type = GestureActionType.OPEN_CLIPBOARD_PANEL
        override val payload = ""
    }

    /** Opens the built-in floating clipboard component. */
    data object ClipboardFloat : GestureAction() {
        override val type = GestureActionType.OPEN_CLIPBOARD_FLOAT
        override val payload = ""
    }

    /** Reads the current system clipboard and opens the text pick panel. */
    data object ClipboardPick : GestureAction() {
        override val type = GestureActionType.CLIPBOARD_PICK
        override val payload = ""
    }

    /** Pastes the current system clipboard content; multiple fields open a tap-to-pick overlay. */
    data object ClipboardPaste : GestureAction() {
        override val type = GestureActionType.CLIPBOARD_PASTE
        override val payload = ""
    }

    /** Virtual joystick + on-screen pointer; tap joystick to click at pointer via accessibility. */
    data object FloatingPointer : GestureAction() {
        override val type = GestureActionType.FLOATING_POINTER
        override val payload = ""
    }

    /**
     * 浮动导航按钮条：返回 / 主屏 / 最近任务，可拖动。
     *
     * 浮条是独立常驻窗口，不随边缘会话结束而收起；持续触发时由手势会话按屏幕坐标
     * 命中按钮，松手执行对应导航键。
     */
    data object FloatNav : GestureAction() {
        override val type = GestureActionType.FLOAT_NAV
        override val payload = ""
    }

    /**
     * 「移动屏幕」：持续触发下抓一帧整屏截图，整屏画面按设置的「移动速率」跟手平移；
     * 顶部取景圈显示准星落点，松手在落点注入单击/双击/长按。
     *
     * 只支持 [GestureTriggerMode.CONTINUOUS]（需要按住拖动阶段才能持续平移）。
     */
    data object MoveScreen : GestureAction() {
        override val type = GestureActionType.MOVE_SCREEN
        override val payload = ""
    }

    /** Simulates a swipe starting at the floating pointer position. */
    data class SimulatePointerSwipe(
        val config: PointerSwipeConfig = PointerSwipeConfig.DEFAULT,
    ) : GestureAction() {
        override val type = GestureActionType.SIMULATE_POINTER_SWIPE
        override val payload = PointerSwipeConfigCodec.encode(config)

        companion object {
            fun fromPayload(payload: String) =
                SimulatePointerSwipe(PointerSwipeConfigCodec.decode(payload))
        }
    }

    /** Starts the pointer gesture recorder: samples the pointer path and replays it on release. */
    data object PointerGestureRecorder : GestureAction() {
        override val type = GestureActionType.POINTER_GESTURE_RECORDER
        override val payload = ""
    }

    /** Starts the real-time gesture: the pointer follows the finger via continueStroke. */
    data object PointerRealtimeGesture : GestureAction() {
        override val type = GestureActionType.POINTER_REALTIME_GESTURE
        override val payload = ""
    }

    /** Opens the floating pointer radial action ring. */
    data object OpenFloatingPointerRadialMenu : GestureAction() {
        override val type = GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU
        override val payload = ""
    }

    /** 「勿扰模式」：默认切换；也可指定打开 / 关闭（打开 = 仅优先，与历史行为一致）。 */
    data class ToggleDnd(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_DND
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    data object TimedDnd : GestureAction() {
        override val type = GestureActionType.TIMED_DND
        override val payload = ""
    }

    data object ScreenSearch : GestureAction() {
        override val type = GestureActionType.SCREEN_SEARCH
        override val payload = ""
    }


    data object SmartScreenshot : GestureAction() {
        override val type = GestureActionType.SMART_SCREENSHOT
        override val payload = ""
    }

    /**
     * 快速启动轮盘。
     *
     * @param wheelId 轮盘 id；空串表示取第一个轮盘。
     * @param shape 呼出形态：[QuickWheelLaunchShape.DEFAULT] 两级都跟随轮盘自身配置；
     *   [QuickWheelLaunchShape.CIRCLE_CIRCLE] 等四个组合值按「一级 + 二级」强制形态；
     *   [QuickWheelLaunchShape.CIRCLE] / [QuickWheelLaunchShape.RECT] 是只覆盖一级的旧值。
     * @param manualSectorMask 一级**圆形**轮盘的手动扇区掩码（1..15）；`null`（默认）= 不指定，
     *   由运行时按触发位置自适应求解（= "我什么都不想配，程序自动"）。动作页只在绑定了非默认
     *   [shape] 时提供该选择；跟随轮盘自身配置时一律为 `null`。二级与矩形基准角始终自适应。
     * @param anchorMode 圆心锚点（[QuickWheelAnchorMode]）；默认 [QuickWheelAnchorMode.TOUCH_DOWN]
     *   （手指按下的位置；旧值 `EDGE` 也读成它）。
     */
    data class QuickWheel(
        val wheelId: String = "",
        val shape: QuickWheelLaunchShape = QuickWheelLaunchShape.DEFAULT,
        val manualSectorMask: Int? = null,
        val anchorMode: QuickWheelAnchorMode = QuickWheelAnchorMode.TOUCH_DOWN,
    ) : GestureAction() {
        override val type = GestureActionType.QUICK_WHEEL

        // 形态、扇区、锚点都为默认时载荷与旧版**完全一致**（仅 wheelId），不影响已保存的记录；
        // 手动扇区只在用户真的选了扇区时才追加第三段（因此不需要数据迁移）。
        override val payload: String = buildString {
            append(wheelId)
            val isAllDefault = shape == QuickWheelLaunchShape.DEFAULT &&
                manualSectorMask == null &&
                anchorMode == QuickWheelAnchorMode.TOUCH_DOWN
            if (isAllDefault) return@buildString
            append(SHAPE_SEP)
            append(shape.name)
            if (anchorMode == QuickWheelAnchorMode.TOUCH_DOWN) {
                manualSectorMask?.let {
                    append(SHAPE_SEP)
                    append(it)
                }
            } else {
                // 非默认锚点需要写第 4 段 → 扇区段必须占位（`0` 解析回"自动"），否则段位有歧义。
                append(SHAPE_SEP)
                append(manualSectorMask ?: 0)
                append(SHAPE_SEP)
                append(anchorMode.name)
            }
        }

        companion object {
            /** 载荷内各段的分隔符（SOH；UUID 中不会出现该控制字符）。 */
            private const val SHAPE_SEP = '\u0001'

            /** 扇区掩码的合法范围（4 个扇区；0 = 一个都没选 → 按"自动"处理）。 */
            private val SECTOR_MASK_RANGE = 1..0xF

            /** 从裸载荷解析；段缺失 / 非法时按"仅 wheelId、默认形态、自动扇区、跟手"处理（向后兼容）。 */
            fun parse(raw: String): QuickWheel {
                val parts = raw.split(SHAPE_SEP)
                if (parts.size < 2) return QuickWheel(raw)
                return QuickWheel(
                    wheelId = parts[0],
                    shape = QuickWheelLaunchShape.fromName(parts[1]),
                    manualSectorMask = parts.getOrNull(2)
                        ?.trim()
                        ?.toIntOrNull()
                        ?.takeIf { it in SECTOR_MASK_RANGE },
                    anchorMode = QuickWheelAnchorMode.fromName(parts.getOrNull(3)),
                )
            }
        }
    }

    data object ScreenRecord : GestureAction() {
        override val type = GestureActionType.SCREEN_RECORD
        override val payload = ""
    }

    /** 「Wi-Fi 开关」：默认切换；也可指定打开 / 关闭（幂等目标态）。 */
    data class ToggleWifi(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_WIFI
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「移动数据开关」：默认切换；也可指定打开 / 关闭。 */
    data class ToggleMobileData(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_MOBILE_DATA
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「NFC 开关」：优先进程内反射（需 `WRITE_SECURE_SETTINGS`，可由 Shizuku/Root 代授），
     *  其次 Shizuku binder，否则打开系统 NFC 设置页。默认切换，也可指定打开 / 关闭。 */
    data class ToggleNfc(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_NFC
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「蓝牙开关」：需 Shizuku / Root（`cmd bluetooth_manager`）；无特权时执行器打开蓝牙设置页。 */
    data class ToggleBluetooth(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_BLUETOOTH
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「自动同步」：系统账号的后台自动同步总开关；普通权限，无降级路径。 */
    data class ToggleSync(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_SYNC
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「夜间模式」：系统深色主题；需要 Shizuku / 修改系统设置 / `WRITE_SECURE_SETTINGS`。 */
    data class ToggleDarkMode(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_DARK_MODE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「飞行模式」：需要 Shizuku / root（`cmd connectivity airplane-mode`）；否则跳系统设置页。 */
    data class ToggleAirplane(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_AIRPLANE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「定位」：需要 Shizuku / root（`cmd location set-location-enabled`）；否则跳系统定位设置页。 */
    data class ToggleLocation(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_LOCATION
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /**
     * 「热点」：Wi-Fi 热点开关。
     *
     * 没有 shell 命令等价物（`svc` / `cmd connectivity` 都没有 tether 子命令），
     * 只能由特权进程（root 守护进程 / Shizuku 用户服务）调 `tethering` 服务；
     * 无特权时执行器降级打开系统无线设置页。
     */
    data class ToggleHotspot(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_HOTSPOT
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「晃动手势」：默认切换；也可指定打开 / 关闭。 */
    data class ToggleShakeGesture(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_SHAKE_GESTURE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「悬浮球显示」：默认切换；也可指定显示 / 隐藏。 */
    data class ToggleFloatBall(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_FLOAT_BALL
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 「全局触控开关」：默认切换；也可指定打开 / 关闭。 */
    data class ToggleMultiTouch(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_MULTI_TOUCH
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /**
     * 「阅读消息」：打开通知栏里**最新一条**可点开的通知。
     *
     * 目标通知在运行时现找，动作本身不带参数；真正打开走的是消息提醒那套执行器，
     * 所以「小窗回落全屏」「阅读后返回键」等行为与卡片上的「阅读」完全一致。
     */
    data object ReadLatestMessage : GestureAction() {
        override val type = GestureActionType.READ_LATEST_MESSAGE
        override val payload = ""
    }

    /** 「小窗阅读消息」：同 [ReadLatestMessage]，但优先在小窗里打开。 */
    data object ReadLatestMessageInSmallWindow : GestureAction() {
        override val type = GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW
        override val payload = ""
    }

    /** 「清空通知」：清空通知栏（跳过常驻/不可清除的），并收起所有消息提醒浮层。 */
    data object ClearNotifications : GestureAction() {
        override val type = GestureActionType.CLEAR_NOTIFICATIONS
        override val payload = ""
    }

    data object SwitchInputMethod : GestureAction() {
        override val type = GestureActionType.SWITCH_INPUT_METHOD
        override val payload = ""
    }

    data object None : GestureAction() {
        override val type = GestureActionType.NONE
        override val payload = ""
    }

    /** 底角轮盘内环空白：松手取消轮盘。 */
    data object CornerInnerCancel : GestureAction() {
        override val type = GestureActionType.CORNER_INNER_CANCEL
        override val payload = ""
    }

    /** 底角轮盘内环空白：松手后轮盘驻留，直至点槽位/轮盘外/再次点内环。 */
    data object CornerInnerPinWheel : GestureAction() {
        override val type = GestureActionType.CORNER_INNER_PIN_WHEEL
        override val payload = ""
    }

    /** 临时隐藏触钮、边角轮盘与悬浮球。 */
    data object SnoozeOverlays : GestureAction() {
        override val type = GestureActionType.SNOOZE_OVERLAYS
        override val payload = ""
    }

    /** 蜂窝布局应用启动器，按住滑选后松手启动。 */
    data object HoneycombLauncher : GestureAction() {
        override val type = GestureActionType.HONEYCOMB_LAUNCHER
        override val payload = ""
    }

    /** FV 风格贴边半圆圆环启动器，按住滑选后松手启动。 */
    data object RingLauncher : GestureAction() {
        override val type = GestureActionType.APP_RING_LAUNCHER
        override val payload = ""
    }

    /** 独立应用切换器：卡片轮播与自适应 Squircle 大图标，支持持续/松手/即时触发。 */
    data object AppCarouselSwitcher : GestureAction() {
        override val type = GestureActionType.APP_CAROUSEL_SWITCHER
        override val payload = ""
    }

    /** 触钮手势指尖轮盘：在手指位置弹出轮盘槽位菜单。 */
    data object FingertipRing : GestureAction() {
        override val type = GestureActionType.FINGERTIP_RING
        override val payload = ""
    }

    /** 全屏 3D 球应用启动器，弹出后拖拽旋转、点击图标启动。 */
    data object HolographicLauncher : GestureAction() {
        override val type = GestureActionType.HOLOGRAPHIC_LAUNCHER
        override val payload = ""
    }

    /** 弹出音量面板，同时调节闹钟/铃声/媒体音量与亮度。 */
    data object VolumePanel : GestureAction() {
        override val type = GestureActionType.VOLUME_PANEL
        override val payload = ""
    }

    /** 媒体音量增加一级，同时弹出系统音量面板。 */
    data object VolumeUp : GestureAction() {
        override val type = GestureActionType.VOLUME_UP
        override val payload = ""
    }

    /** 媒体音量减小一级，同时弹出系统音量面板。 */
    data object VolumeDown : GestureAction() {
        override val type = GestureActionType.VOLUME_DOWN
        override val payload = ""
    }

    /** 屏幕翻译：在原位覆盖译文（开关式）。 */
    data object ScreenTranslate : GestureAction() {
        override val type = GestureActionType.SCREEN_TRANSLATE
        override val payload = ""
    }

    /** 触发后弹出时长选择，设置 N 分钟后闹钟。 */
    data object Remind : GestureAction() {
        override val type = GestureActionType.REMIND
        override val payload = ""
    }

    data object Remind1m : GestureAction() {
        override val type = GestureActionType.REMIND_1M
        override val payload = ""
    }

    data object Remind3m : GestureAction() {
        override val type = GestureActionType.REMIND_3M
        override val payload = ""
    }

    data object Remind5m : GestureAction() {
        override val type = GestureActionType.REMIND_5M
        override val payload = ""
    }

    data object Remind10m : GestureAction() {
        override val type = GestureActionType.REMIND_10M
        override val payload = ""
    }

    data object Remind15m : GestureAction() {
        override val type = GestureActionType.REMIND_15M
        override val payload = ""
    }

    /** Google Lens 风格全局复制：高亮框选屏幕文本后复制。 */
    data object UniversalCopy : GestureAction() {
        override val type = GestureActionType.UNIVERSAL_COPY
        override val payload = ""
    }

    /** 打开冰箱应用管理页。 */
    data object FreezerPanel : GestureAction() {
        override val type = GestureActionType.FREEZER_PANEL
        override val payload = ""
    }

    /** 一键重冻冰箱列表中已启用的应用。 */
    data object Refreeze : GestureAction() {
        override val type = GestureActionType.REFREEZE
        override val payload = ""
    }

    /** 自动亮度：默认切换；也可指定打开 / 关闭。 */
    data class ToggleAutoBrightness(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_AUTO_BRIGHTNESS
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 屏幕自动旋转：默认切换；也可指定打开 / 关闭。 */
    data class ToggleAutoRotate(
        override val mode: ToggleMode = ToggleMode.TOGGLE,
    ) : GestureAction(), ToggleCapable {
        override val type = GestureActionType.TOGGLE_AUTO_ROTATE
        override val payload = mode.encoded
        override fun withToggleMode(mode: ToggleMode) = copy(mode = mode)
    }

    /** 锁定屏幕为竖屏方向。 */
    data object ForcePortrait : GestureAction() {
        override val type = GestureActionType.FORCE_PORTRAIT
        override val payload = ""
    }

    /** 锁定屏幕为横屏方向。 */
    data object ForceLandscape : GestureAction() {
        override val type = GestureActionType.FORCE_LANDSCAPE
        override val payload = ""
    }

    /** 打开原生网络连接面板（Wi-Fi/移动网络）。 */
    data object OpenInternetPanel : GestureAction() {
        override val type = GestureActionType.OPEN_INTERNET_PANEL
        override val payload = ""
    }

    /** 调出系统原生声音调节面板（设置页样式的多路滑块）。 */
    data object OpenVolumePanel : GestureAction() {
        override val type = GestureActionType.OPEN_VOLUME_PANEL
        override val payload = ""
    }

    /** 弹出系统音量条（与音量键同款），但不改变音量。 */
    data object OpenVolumeSlider : GestureAction() {
        override val type = GestureActionType.OPEN_VOLUME_SLIDER
        override val payload = ""
    }

    /** 打开当前前台应用信息页面。 */
    data object CurrentAppInfo : GestureAction() {
        override val type = GestureActionType.CURRENT_APP_INFO
        override val payload = ""
    }

    /** 息屏挂机 / 伪息屏（全屏黑屏+最低亮度+保持唤醒+双击/音量键解除）。 */
    data object ScreenOffKeepAwake : GestureAction() {
        override val type = GestureActionType.SCREEN_OFF_KEEP_AWAKE
        override val payload = ""
    }

    /** 禁止触摸：全屏吞掉所有触摸，画一个闭合的圈解除。 */
    data object TouchBlock : GestureAction() {
        override val type = GestureActionType.TOUCH_BLOCK
        override val payload = ""
    }

    /** 屏幕控制：悬浮触控板 + 指针 + 方向键/导航键。 */
    data object ScreenControl : GestureAction() {
        override val type = GestureActionType.SCREEN_CONTROL
        override val payload = ""
    }

    /** 屏幕绘制：全屏实时标注 + 浮动工具栏。 */
    data object ScreenDraw : GestureAction() {
        override val type = GestureActionType.SCREEN_DRAW
        override val payload = ""
    }

    /** 微信扫一扫：直接唤起微信扫一扫取景界面。 */
    data object WechatScan : GestureAction() {
        override val type = GestureActionType.WECHAT_SCAN
        override val payload = ""
    }

    /** 微信付款码：直接唤起微信付款码（离线钱包）。 */
    data object WechatPayCode : GestureAction() {
        override val type = GestureActionType.WECHAT_PAY_CODE
        override val payload = ""
    }

    /** 支付宝付款码：直接唤起支付宝当面付/付款码。 */
    data object AlipayPayCode : GestureAction() {
        override val type = GestureActionType.ALIPAY_PAY_CODE
        override val payload = ""
    }

    /** 支付宝扫一扫：直接唤起支付宝扫码界面。 */
    data object AlipayScan : GestureAction() {
        override val type = GestureActionType.ALIPAY_SCAN
        override val payload = ""
    }

    /** 系统扫码：按厂商优先顺序拉起设备上已有的扫码器。 */
    data object QrScan : GestureAction() {
        override val type = GestureActionType.QR_SCAN
        override val payload = ""
    }

    /** 快速分享：打开 Quick Share / 附近分享的接收窗口，不携带内容。 */
    data object QuickShare : GestureAction() {
        override val type = GestureActionType.QUICK_SHARE
        override val payload = ""
    }

    /** 相册图片编辑：系统选一张图 → 内置图片编辑器。 */
    data object GalleryImageEdit : GestureAction() {
        override val type = GestureActionType.GALLERY_IMAGE_EDIT
        override val payload = ""
    }

    /** 钉到屏幕（轻量弹窗选择文本或图片，生成悬浮便签或图片置顶）。 */
    data object PinToScreen : GestureAction() {
        override val type = GestureActionType.PIN_TO_SCREEN
        override val payload = ""
    }

    /** 移动悬浮球：进入自由挪球模式。 */
    data object MoveFloatBall : GestureAction() {
        override val type = GestureActionType.MOVE_FLOAT_BALL
        override val payload = ""
    }

    /** 循环切换输入法：在已启用的键盘间轮流切换。 */
    data object CycleInputMethod : GestureAction() {
        override val type = GestureActionType.CYCLE_INPUT_METHOD
        override val payload = ""
    }

    /** 麦克风控制：弹出麦克风控制菜单（切换、开启、静音）。 */
    data object MicrophoneMenu : GestureAction() {
        override val type = GestureActionType.MICROPHONE_MENU
        override val payload = ""
    }

    /** 实时前台活动探测悬浮窗（显示当前前台应用包名与 Activity 类名）。 */
    data object ForegroundActivityInspector : GestureAction() {
        override val type = GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR
        override val payload = ""
    }

    /** 模拟按键事件（支持自定义 KeyCode 与长按）。 */
    data class SimulateKeyEvent(
        val keyCode: Int = 82,
        val keyName: String = "",
        val isLongPress: Boolean = false,
    ) : GestureAction() {
        override val type = GestureActionType.SIMULATE_KEY_EVENT
        override val payload: String
            get() = "$keyCode:$isLongPress:$keyName"

        companion object {
            fun fromPayload(payload: String): SimulateKeyEvent {
                if (payload.isBlank()) return SimulateKeyEvent(82, "KEYCODE_MENU", false)
                val parts = payload.split(":", limit = 3)
                val code = parts.getOrNull(0)?.toIntOrNull() ?: 82
                val longPress = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
                val name = parts.getOrNull(2).orEmpty()
                return SimulateKeyEvent(code, name, longPress)
            }
        }
    }

    companion object {
        /** Actions that support [GestureTriggerMode.CONTINUOUS] on compatible triggers. */
        val continuousTrackingActions: List<GestureAction> by lazy {
            listOf(
                OpenIndex,
                QuickLauncher(),
                TaskSwitcher,
                ShellCommandPanel,
                HoneycombLauncher,
                RingLauncher,
                DualRingLauncher,
                AppCarouselSwitcher,
                FingertipRing,
                AdjustVolume,
                AdjustBrightness(),
                FloatingPointer,
                // 浮条在持续触发下进入跟手选择态，松手落在哪个键上执行哪个导航键。
                FloatNav,
                RegionalScreenshotPick,
                QuickWheel(),
                // 「注入文本」面板：长按阈值处打开、后续滑动仍跟手，松手按落点确认。
                InjectText(),
                // 「页面滚动」在持续触发下 = 按住并拖动（逐页滚动），所以它也算支持持续跟踪的动作。
                PageScroll,
                // 「放大镜」持续触发 = 按住放大、手指移动跟随、松手恢复。
                Magnifier,
                // 「移动屏幕」持续触发 = 抓一帧截图后整屏跟手平移，松手在准星落点点击。
                MoveScreen,
            )
        }

        fun from(type: GestureActionType, payload: String): GestureAction =
            when (type) {
                GestureActionType.OPEN_INDEX -> OpenIndex
                GestureActionType.LAUNCH_APP -> {
                    // 兼容带 clone 后缀的正文（部分存储路径只保留 body）；裸包名解析为 user 0。
                    val target = com.slideindex.app.launcher.AppTarget.parse(payload)
                    LaunchApp(target.packageName, cloneUserId = target.cloneUserId)
                }
                GestureActionType.LAUNCH_SHORTCUT -> LaunchShortcut.fromPayload(payload)
                GestureActionType.QUICK_LAUNCHER -> QuickLauncher.parse(payload)
                GestureActionType.TASK_SWITCHER -> TaskSwitcher
                GestureActionType.BACK -> Back
                GestureActionType.HOME -> Home
                GestureActionType.RECENTS -> Recents
                GestureActionType.CLOSE_CURRENT_APP -> CloseCurrentApp
                GestureActionType.FORCE_STOP_CURRENT_APP -> ForceStopCurrentApp
                GestureActionType.FREE_WINDOW_CURRENT_APP -> FreeWindowCurrentApp(payload == "1")
                GestureActionType.XIAOMI_MINI_WINDOW ->
                    XiaomiMiniWindow(XiaomiMiniWindowPosition.fromId(payload.toIntOrNull() ?: 2))
                GestureActionType.DELAY -> Delay(payload.toIntOrNull() ?: 1000)
                GestureActionType.LONG_SCREENSHOT -> LongScreenshot
                GestureActionType.FLOAT_COMPONENT -> FloatComponent(payload.ifBlank { "hot_news" })
                GestureActionType.CLICK_PASSTHROUGH -> ClickPassthrough
                GestureActionType.FLASHLIGHT -> Flashlight(ToggleMode.decode(payload))
                GestureActionType.ADJUST_VOLUME -> AdjustVolume
                GestureActionType.ADJUST_BRIGHTNESS ->
                    AdjustBrightness(BrightnessCurve.fromId(payload.toIntOrNull() ?: 0))
                GestureActionType.LAUNCH_ASSISTANT -> LaunchAssistant
                GestureActionType.CIRCLE_TO_SEARCH -> CircleToSearch
                GestureActionType.VOICE_SEARCH -> VoiceSearch
                GestureActionType.VOICE_ASSISTANT -> VoiceAssistant
                GestureActionType.TOGGLE_AUTO_ROTATE -> ToggleAutoRotate(ToggleMode.decode(payload))
                GestureActionType.FORCE_PORTRAIT -> ForcePortrait
                GestureActionType.FORCE_LANDSCAPE -> ForceLandscape
                GestureActionType.TOGGLE_MUTE -> ToggleMute(RingerMode.decode(payload))
                GestureActionType.RINGER_RING -> RingerRing(ToggleMode.decode(payload))
                GestureActionType.RINGER_VIBRATE -> RingerVibrate(ToggleMode.decode(payload))
                GestureActionType.RINGER_SILENT -> RingerSilent(ToggleMode.decode(payload))
                GestureActionType.MEDIA_PLAY_PAUSE -> MediaPlayPause
                GestureActionType.MEDIA_PREVIOUS -> MediaPrevious
                GestureActionType.MEDIA_NEXT -> MediaNext
                GestureActionType.MEDIA_MUTE -> MediaMute(ToggleMode.decode(payload))
                GestureActionType.MUSIC_RECOGNITION -> MusicRecognition
                GestureActionType.AV_CONTROL_CENTER -> AvControlCenter.fromPayload(payload)
                GestureActionType.DUAL_RING_LAUNCHER -> DualRingLauncher
                GestureActionType.MASTER_CLOAK -> MasterCloak
                GestureActionType.PREVIOUS_APP -> PreviousApp
                GestureActionType.OPEN_NOTIFICATIONS -> OpenNotifications
                GestureActionType.READ_LATEST_MESSAGE -> ReadLatestMessage
                GestureActionType.READ_LATEST_MESSAGE_SMALL_WINDOW -> ReadLatestMessageInSmallWindow
                GestureActionType.CLEAR_NOTIFICATIONS -> ClearNotifications
                GestureActionType.OPEN_QUICK_SETTINGS -> OpenQuickSettings
                GestureActionType.LOCK_SCREEN -> LockScreen
                GestureActionType.LOCK_SCREEN_AND_SILENCE_RING -> LockScreenAndSilenceRing
                GestureActionType.LOCK_SCREEN_AND_MUTE_ALL -> LockScreenAndMuteAll
                GestureActionType.SCREENSHOT -> Screenshot
                GestureActionType.FULLSCREEN_SCREENSHOT_PICK -> FullscreenScreenshotPick
                GestureActionType.REGIONAL_SCREENSHOT_PICK -> RegionalScreenshotPick
                GestureActionType.SEARCH_PANEL -> SearchPanel
                GestureActionType.FILE_BROWSER -> FileBrowser
                GestureActionType.POWER_MENU -> PowerMenu
                GestureActionType.KEEP_SCREEN_ON -> KeepScreenOn
                GestureActionType.SCROLL_TO_TOP -> ScrollToTop
                GestureActionType.SCROLL_TO_BOTTOM -> ScrollToBottom
                GestureActionType.SHELL_COMMAND_PANEL -> ShellCommandPanel
                GestureActionType.EXECUTE_SHELL_COMMAND -> ExecuteShellCommand(payload)
                GestureActionType.RUN_MACRO -> RunMacro(payload)
                GestureActionType.COMPOSITE -> Composite.parse(payload)
                GestureActionType.COMPOSITE_REF -> CompositeRef(payload)
                GestureActionType.PAGE_SCROLL -> PageScroll
                GestureActionType.MAGNIFIER -> Magnifier
                GestureActionType.SELECT_TO_SPEAK -> SelectToSpeak
                GestureActionType.MOVE_SCREEN -> MoveScreen
                GestureActionType.REALTIME_PINCH -> PointerPinchZoom
                GestureActionType.REALTIME_SCROLL -> PointerRealtimeScroll
                GestureActionType.OPEN_LINK -> OpenLink.fromPayload(payload)
                GestureActionType.QUICK_TOOLS_OVERLAY -> QuickToolsOverlay
                GestureActionType.QUICK_MENU -> QuickMenu
                GestureActionType.SCREEN_COLOR_PICKER -> ScreenColorPicker
                GestureActionType.INJECT_TEXT -> InjectText(payload)
                GestureActionType.TEXT_UNDO -> TextUndo
                GestureActionType.TEXT_REDO -> TextRedo
                GestureActionType.TEXT_COPY -> TextCopy
                GestureActionType.TEXT_CUT -> TextCut
                GestureActionType.TEXT_SELECT_ALL -> TextSelectAll
                GestureActionType.TEXT_DELETE -> TextDelete
                GestureActionType.TEXT_CLEAR_ALL -> TextClearAll
                GestureActionType.TEXT_CLEAR_BEFORE_CURSOR -> TextClearBeforeCursor
                GestureActionType.SELECT_BEFORE_CURSOR -> SelectBeforeCursor
                GestureActionType.SELECT_AFTER_CURSOR -> SelectAfterCursor
                GestureActionType.SELECT_WORD_AT_CURSOR -> SelectWordAtCursor
                GestureActionType.EDIT_TOOLBAR -> EditToolbar
                GestureActionType.MOVE_CURSOR -> MoveCursor(CursorMovement.entries.firstOrNull { it.name == payload } ?: CursorMovement.NEXT_CHARACTER)
                GestureActionType.TOGGLE_DOCK -> ToggleDock
                GestureActionType.TOGGLE_DOCK_ENABLED -> ToggleDockEnabled
                GestureActionType.DOCK_APP_DRAWER -> DockAppDrawer
                GestureActionType.SHAKE_MENU -> OpenShakeMenu(payload)
                GestureActionType.WIDGET_POPUP_OVERLAY -> WidgetPopupOverlay(payload)
                GestureActionType.OPEN_STASH_PANEL -> StashPanel
                GestureActionType.PIN_COLLAGE -> PinCollage
                GestureActionType.QUICK_TODO -> QuickTodo
                GestureActionType.TODO_SIDEBAR -> TodoSidebar
                GestureActionType.TODO_RECOGNIZE -> TodoRecognize
                GestureActionType.VOICE_TODO -> VoiceTodo
                GestureActionType.OPEN_CLIPBOARD_PANEL -> ClipboardPanel
                GestureActionType.OPEN_CLIPBOARD_FLOAT -> ClipboardFloat
                GestureActionType.CLIPBOARD_PICK -> ClipboardPick
                GestureActionType.CLIPBOARD_PASTE -> ClipboardPaste
                GestureActionType.FLOATING_POINTER -> FloatingPointer
                GestureActionType.FLOAT_NAV -> FloatNav
                GestureActionType.SIMULATE_POINTER_SWIPE -> SimulatePointerSwipe.fromPayload(payload)
                GestureActionType.POINTER_GESTURE_RECORDER -> PointerGestureRecorder
                GestureActionType.POINTER_REALTIME_GESTURE -> PointerRealtimeGesture
                GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU -> OpenFloatingPointerRadialMenu
                GestureActionType.TOGGLE_DND -> ToggleDnd(ToggleMode.decode(payload))
                GestureActionType.TIMED_DND -> TimedDnd
                GestureActionType.SCREEN_SEARCH -> ScreenSearch
                GestureActionType.SMART_SCREENSHOT -> SmartScreenshot
                GestureActionType.QUICK_WHEEL -> QuickWheel.parse(payload)
                GestureActionType.SCREEN_RECORD -> ScreenRecord
                GestureActionType.TOGGLE_WIFI -> ToggleWifi(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_SHAKE_GESTURE -> ToggleShakeGesture(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_FLOAT_BALL -> ToggleFloatBall(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_MULTI_TOUCH -> ToggleMultiTouch(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_MOBILE_DATA -> ToggleMobileData(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_NFC -> ToggleNfc(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_BLUETOOTH -> ToggleBluetooth(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_SYNC -> ToggleSync(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_DARK_MODE -> ToggleDarkMode(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_AIRPLANE -> ToggleAirplane(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_LOCATION -> ToggleLocation(ToggleMode.decode(payload))
                GestureActionType.TOGGLE_HOTSPOT -> ToggleHotspot(ToggleMode.decode(payload))
                GestureActionType.SWITCH_INPUT_METHOD -> SwitchInputMethod
                GestureActionType.CORNER_INNER_CANCEL -> CornerInnerCancel
                GestureActionType.CORNER_INNER_PIN_WHEEL -> CornerInnerPinWheel
                GestureActionType.SNOOZE_OVERLAYS -> SnoozeOverlays
                GestureActionType.HONEYCOMB_LAUNCHER -> HoneycombLauncher
                GestureActionType.APP_RING_LAUNCHER -> RingLauncher
                GestureActionType.APP_CAROUSEL_SWITCHER -> AppCarouselSwitcher
                GestureActionType.FINGERTIP_RING -> FingertipRing
                GestureActionType.HOLOGRAPHIC_LAUNCHER -> HolographicLauncher
                GestureActionType.VOLUME_PANEL -> VolumePanel
                GestureActionType.VOLUME_UP -> VolumeUp
                GestureActionType.VOLUME_DOWN -> VolumeDown
                GestureActionType.SCREEN_TRANSLATE -> ScreenTranslate
                GestureActionType.REMIND -> Remind
                GestureActionType.REMIND_1M,
                GestureActionType.REMIND_3M,
                GestureActionType.REMIND_5M,
                GestureActionType.REMIND_10M,
                GestureActionType.REMIND_15M,
                -> Remind
                GestureActionType.UNIVERSAL_COPY -> UniversalCopy
                GestureActionType.FREEZER_PANEL -> FreezerPanel
                GestureActionType.REFREEZE -> Refreeze
                GestureActionType.TOGGLE_AUTO_BRIGHTNESS -> ToggleAutoBrightness(ToggleMode.decode(payload))
                GestureActionType.OPEN_INTERNET_PANEL -> OpenInternetPanel
                GestureActionType.OPEN_VOLUME_PANEL -> OpenVolumePanel
                GestureActionType.OPEN_VOLUME_SLIDER -> OpenVolumeSlider
                GestureActionType.CURRENT_APP_INFO -> CurrentAppInfo
                GestureActionType.SIMULATE_KEY_EVENT -> SimulateKeyEvent.fromPayload(payload)
                GestureActionType.SCREEN_OFF_KEEP_AWAKE -> ScreenOffKeepAwake
                GestureActionType.TOUCH_BLOCK -> TouchBlock
                GestureActionType.SCREEN_CONTROL -> ScreenControl
                GestureActionType.SCREEN_DRAW -> ScreenDraw
                GestureActionType.WECHAT_SCAN -> WechatScan
                GestureActionType.WECHAT_PAY_CODE -> WechatPayCode
                GestureActionType.ALIPAY_PAY_CODE -> AlipayPayCode
                GestureActionType.ALIPAY_SCAN -> AlipayScan
                GestureActionType.QR_SCAN -> QrScan
                GestureActionType.QUICK_SHARE -> QuickShare
                GestureActionType.GALLERY_IMAGE_EDIT -> GalleryImageEdit
                GestureActionType.PIN_TO_SCREEN -> PinToScreen
                GestureActionType.MOVE_FLOAT_BALL -> MoveFloatBall
                GestureActionType.CYCLE_INPUT_METHOD -> CycleInputMethod
                GestureActionType.MICROPHONE_MENU -> MicrophoneMenu
                GestureActionType.FOREGROUND_ACTIVITY_INSPECTOR -> ForegroundActivityInspector
                GestureActionType.NONE -> None
            }.normalized()

        fun remindMinutes(type: GestureActionType): Int? = when (type) {
            GestureActionType.REMIND_1M -> 1
            GestureActionType.REMIND_3M -> 3
            GestureActionType.REMIND_5M -> 5
            GestureActionType.REMIND_10M -> 10
            GestureActionType.REMIND_15M -> 15
            else -> null
        }

        val legacyRemindTypes: Set<GestureActionType> = setOf(
            GestureActionType.REMIND_1M,
            GestureActionType.REMIND_3M,
            GestureActionType.REMIND_5M,
            GestureActionType.REMIND_10M,
            GestureActionType.REMIND_15M,
        )
    }
}

fun GestureAction.isEffective(): Boolean = type != GestureActionType.NONE

/** 将旧版固定档位延时提醒迁移为统一的 [GestureAction.Remind]。 */
fun GestureAction.normalized(): GestureAction =
    if (type in GestureAction.legacyRemindTypes) GestureAction.Remind else this

fun GestureAction.isRemindAction(): Boolean = when (this) {
    GestureAction.Remind,
    GestureAction.Remind1m,
    GestureAction.Remind3m,
    GestureAction.Remind5m,
    GestureAction.Remind10m,
    GestureAction.Remind15m,
    -> true
    else -> false
}

fun GestureAction.isCornerInnerZoneOnly(): Boolean =
    this is GestureAction.CornerInnerCancel || this is GestureAction.CornerInnerPinWheel

/** Actions that only work with [GestureTriggerMode.CONTINUOUS] (not on-release / immediate). */
fun GestureAction.requiresContinuousTriggerOnly(): Boolean =
    this is GestureAction.RegionalScreenshotPick || this is GestureAction.MoveScreen

/**
 * 触发瞬间会抓屏的动作。
 *
 * 这类动作执行前不能弹任何浮层：提示胶囊是 `TYPE_ACCESSIBILITY_OVERLAY`，
 * 会被 `AccessibilityService.takeScreenshot` 一起拍进结果里（issue #60）。
 */
val GestureAction.capturesScreen: Boolean
    get() = when (this) {
        GestureAction.Screenshot,
        GestureAction.SmartScreenshot,
        GestureAction.FullscreenScreenshotPick,
        GestureAction.RegionalScreenshotPick,
        GestureAction.MoveScreen,
        GestureAction.ScreenSearch,
        GestureAction.ScreenTranslate,
        GestureAction.UniversalCopy,
        -> true
        else -> false
    }

/** [GestureAction.continuousTrackingActions] membership by action kind (not payload). */
fun GestureAction.isContinuousTrackingKind(): Boolean =
    GestureAction.continuousTrackingActions.any { ref ->
        when (ref) {
            is GestureAction.QuickLauncher -> this is GestureAction.QuickLauncher
            is GestureAction.QuickWheel -> this is GestureAction.QuickWheel
            is GestureAction.InjectText -> this is GestureAction.InjectText
            else -> this == ref
        }
    }

fun GestureAction.supportsContinuousTracking(trigger: GestureTriggerType): Boolean {
    if (!isContinuousTrackingKind()) return false
    if (this is GestureAction.Magnifier) return true
    return when (this) {
        // 索引与面板类动作同语义：长按阈值处先打开，后续滑动继续跟手，松手按落点确认。
        // 不加这一条时长按槽位只能「松手开面板」或「即时开面板」，选不到持续触发。
        GestureAction.OpenIndex,
        GestureAction.RingLauncher,
        GestureAction.DualRingLauncher,
        GestureAction.AppCarouselSwitcher,
        GestureAction.FingertipRing,
        GestureAction.HoneycombLauncher,
        GestureAction.FloatNav,
        is GestureAction.QuickLauncher,
        is GestureAction.QuickWheel,
        GestureAction.ShellCommandPanel,
        is GestureAction.InjectText,
        -> trigger.isLongPress || !trigger.isPressOrTap
        else -> !trigger.isPressOrTap
    }
}

fun GestureAction.preferredTriggerMode(trigger: GestureTriggerType): GestureTriggerMode? =
    when (this) {
        GestureAction.OpenIndex ->
            if (!trigger.isPressOrTap) GestureTriggerMode.CONTINUOUS else null
        is GestureAction.QuickLauncher, GestureAction.ShellCommandPanel, GestureAction.HoneycombLauncher,
        GestureAction.RingLauncher, GestureAction.DualRingLauncher, GestureAction.FingertipRing,
        is GestureAction.QuickWheel,
        ->
            when {
                trigger.isLongPress -> GestureTriggerMode.CONTINUOUS
                trigger.supportsIndex -> GestureTriggerMode.CONTINUOUS
                else -> null
            }
        GestureAction.AdjustVolume, is GestureAction.AdjustBrightness ->
            if (!trigger.isPressOrTap) GestureTriggerMode.ON_RELEASE else null
        GestureAction.AppCarouselSwitcher,
        GestureAction.FingertipRing,
        GestureAction.RegionalScreenshotPick,
        GestureAction.FloatingPointer,
        GestureAction.MoveScreen,
        ->
            if (!trigger.isPressOrTap) GestureTriggerMode.CONTINUOUS else null
        else -> null
    }

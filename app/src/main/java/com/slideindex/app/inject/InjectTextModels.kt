package com.slideindex.app.inject

/**
 * 「注入文本」条目的类型。
 *
 * - [TEXT]：内容原样注入；
 * - [SHELL]：内容当命令跑，把**标准输出**注入（典型用途：`curl` 取一段数据再填进输入框）。
 * - [AI]：内容是一句给 AI 的问题；调用已配置的 AI 服务，把模型回答注入（可选流式）。
 */
enum class InjectTextEntryType(val storageKey: String) {
    TEXT("text"),
    SHELL("shell"),
    AI("ai"),
    IMAGE("image"),
    VIDEO("video"),
    FILE("file"),
    ;

    companion object {
        fun fromStorageKey(key: String?): InjectTextEntryType =
            entries.firstOrNull { it.storageKey == key } ?: TEXT
    }
}

/** 一条可注入的文本条目（[order] 是组内排序，越小越靠前）。 */
data class InjectTextEntry(
    val id: String,
    val groupId: String,
    val name: String,
    val type: InjectTextEntryType = InjectTextEntryType.TEXT,
    /** 纯文本：要注入的文本；Shell：要执行的命令；AI：给 AI 的问题。 */
    val content: String = "",
    /** 仅 Shell 用：超时秒数（到点就放弃注入，避免把面板卡住）。 */
    val timeoutSeconds: Int = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
    /** 仅 AI 用：true = 模型响应逐段写入当前输入框。 */
    val streamInjection: Boolean = false,
    /** 触发词（每行一个正则）：任意应用输入框内容命中时弹出「快速输入悬浮窗」。空 = 不触发。 */
    val triggerWords: String = "",
    /** 所属标签 id：null = 直接属于分组；非空 = 第一层或第二层标签。 */
    val tagId: String? = null,
    /** 组内顺序（长按拖动排序后重排）。 */
    val order: Int = 0,
    /** 正则文本提取：待匹配文本（支持普通占位符）。 */
    val regexText: String = "",
    /** 正则文本提取：正则匹配式，分组用 `${1}`、`${2}` 在 content 中引用。 */
    val regexPattern: String = "",
    /** 子项：右滑单选后注入其中一个子项的内容（仅纯文本 / Shell / AI 条目使用）。 */
    val subItems: List<InjectTextSubItem> = emptyList(),
)

/** 条目子项：名称用于单选列表展示，内容支持占位符并沿用条目的执行类型。 */
data class InjectTextSubItem(
    val name: String = "",
    val content: String = "",
)

/** 分组（面板顶部的标签；[order] 越小越靠左）。 */
data class InjectTextGroup(
    val id: String,
    val name: String,
    val order: Int = 0,
    /** false = 不在悬浮面板里显示（设置页仍然列出来，方便重新打开）。 */
    val visible: Boolean = true,
    /** 触发词（每行一个正则）：命中时显示该分组下全部条目。 */
    val triggerWords: String = "",
    /** 快速输入中是否显示该分组条目的输入框内容；标签可覆盖此设置。 */
    val showEntryContent: Boolean = true,
)

/**
 * 分组内的两层标签（面板顶部）：
 * - `parentId == null` → 第一层标签；
 * - `parentId != null` → 第二层标签，指向所属的第一层标签 id；
 * - [order] 只在同层级（同分组、同 parentId）内比较。
 */
data class InjectTextTag(
    val id: String,
    val groupId: String,
    val parentId: String? = null,
    val name: String,
    val order: Int = 0,
    /** 触发词（每行一个正则）：命中时显示该标签下全部条目。 */
    val triggerWords: String = "",
    /** 快速输入中是否显示该标签条目的输入框内容；覆盖分组设置。 */
    val showEntryContent: Boolean = true,
)

/** 毛玻璃作用范围。 */
enum class InjectTextBlurScope {
    /** 整块屏幕背景都模糊（窗口级 FLAG_BLUR_BEHIND）。 */
    SCREEN,
    /** 只在悬浮面板窗口区域内模糊（用打开前的屏幕截图作面板背景）。 */
    PANEL,
}

/** 面板外观（扩展里可调；存进同一份库 prefs，所以随备份一起走）。 */
data class InjectTextPanelSettings(
    val widthPercent: Float = 0.94f,
    /** 手动选择的底色；[followSystemTheme] 为 true 时不生效。 */
    val tintArgb: Long = 0xFF202124,
    /** 自动适配系统亮/暗主题：亮色用浅底、暗色用深底。默认开启。 */
    val followSystemTheme: Boolean = true,
    val opacity: Float = 1f,
    /** 毛玻璃模糊（dp）。0 = 关；作用范围见 [blurScope]。 */
    val blurRadiusDp: Float = 0f,
    /** 毛玻璃作用范围；默认沿用旧版的屏幕背景模糊。 */
    val blurScope: InjectTextBlurScope = InjectTextBlurScope.SCREEN,
    val gridColumns: Int = 3,
    /** 悬浮面板里分组标签显示几行（1–3）；超出可横向滑动。 */
    val groupRows: Int = 2,
    /** 面板距屏幕**顶部**的距离（占屏幕高度的比例，0–0.9）。百分比跟着屏幕走，换设备不用重调。 */
    val topMarginPercent: Float = 0f,
    /** 悬浮面板的最大高度（占屏幕高度的比例，0.2–0.95）：条目多时面板不顶满整屏，条目区内部滚动。 */
    val maxHeightPercent: Float = 0.6f,
    /** 单个条目格子的高度（dp）。 */
    val entryHeightDp: Float = 84f,
    /** 条目高度强制统一：开启后所有条目高度固定为 entryHeightDp，不随内容/预览变化。 */
    val entryHeightUniform: Boolean = true,
    /** 条目名称的字号（sp）。格子变小的时候名字也要能一起缩。 */
    val entryNameSizeSp: Float = 13f,
    /** 面板条目里附件预览图的大小（dp）。 */
    val panelPreviewSizeDp: Float = 44f,
    /** 快速输入悬浮窗里附件预览图的大小（dp）。 */
    val quickPreviewSizeDp: Float = 32f,
    /** 注入方式开关：开启后才参与注入链路（默认只开无障碍方式）。 */
    val injectMethodAccessibility: Boolean = true,
    val injectMethodShellInput: Boolean = false,
    val injectMethodKeyEvents: Boolean = false,
    val injectMethodClipboard: Boolean = false,
    /** 注入失败/超时后自动把内容复制到剪贴板（用户可手动粘贴）。 */
    val fallbackToClipboard: Boolean = true,
    /** 注入等待上限（秒）：超过就判定失败，走 [fallbackToClipboard]。 */
    val injectTimeoutSeconds: Int = 3,
    /** 注入后不关面板：可以连着点好几条，拼完再关。 */
    val keepOpenAfterInject: Boolean = false,
    /** 是否启用快速输入悬浮窗（触发词命中时弹出）。 */
    val quickInputEnabled: Boolean = true,
    /** 快速输入悬浮窗：是否显示条目输入内容（默认开启）。 */
    val quickShowEntryContent: Boolean = true,
    /** 快速输入悬浮窗：是否显示附件预览缩略图（默认开启）。 */
    val quickShowPreviewThumbnail: Boolean = true,
    /** 快速输入悬浮窗：条目名称 / 注入内容的字号（sp）。 */
    val quickNameSizeSp: Float = 14f,
    val quickContentSizeSp: Float = 12f,
    /** 快速输入悬浮窗的缩放倍数（旧版按比例缩放，现由 width/height 自由尺寸取代）。 */
    val quickScale: Float = 1f,
    /** 快速输入悬浮窗宽度（dp），由右下角拖动自由调整。 */
    val quickWidthDp: Float = 260f,
    /** 快速输入悬浮窗内条目的统一高度（dp）。 */
    val quickEntryHeightDp: Float = 44f,
    /** 快速输入悬浮窗高度（dp）：0 = 自适应内容，>0 = 用户向下拖拉固定高度。 */
    val quickWindowHeightDp: Float = 0f,
)

object InjectTextPanelLimits {
    const val MIN_WIDTH_PERCENT = 0.6f
    const val MAX_WIDTH_PERCENT = 1f
    const val MIN_OPACITY = 0.35f
    const val MAX_OPACITY = 1f
    const val MIN_BLUR_DP = 0f
    const val MAX_BLUR_DP = 40f
    const val MIN_GRID_COLUMNS = 2
    const val MAX_GRID_COLUMNS = 6

    const val MIN_GROUP_ROWS = 1
    const val MAX_GROUP_ROWS = 3

    const val MIN_TOP_MARGIN_PERCENT = 0f
    const val MAX_TOP_MARGIN_PERCENT = 0.9f

    const val MIN_PANEL_HEIGHT_PERCENT = 0.2f
    const val MAX_PANEL_HEIGHT_PERCENT = 0.95f

    const val MIN_ENTRY_HEIGHT_DP = 36f
    const val MAX_ENTRY_HEIGHT_DP = 140f

    const val MIN_ENTRY_NAME_SIZE_SP = 8f
    const val MIN_ATTACHMENT_PREVIEW_DP = 16f
    const val MAX_ATTACHMENT_PREVIEW_DP = 72f
    const val MAX_ENTRY_NAME_SIZE_SP = 22f

    const val MIN_INJECT_TIMEOUT_SECONDS = 1
    const val MAX_INJECT_TIMEOUT_SECONDS = 15

    /** 跟随系统主题时的默认底色（亮色 / 暗色）。 */
    const val AUTO_LIGHT_TINT_ARGB: Long = 0xFFF4F4F7
    const val AUTO_DARK_TINT_ARGB: Long = 0xFF1C1C1E

    /**
     * 常用底色：中性深灰 → 纯黑 → 冷/暖/紫/绿调 → 品牌色系 → 浅色。
     *
     * 两排各 8 个，设置页按 8 个一行铺开（不滚动）。
     */
    val TINTS: List<Long> = listOf(
        // 第一排：中性 / 明暗
        0xFF202124, 0xFF000000, 0xFF3A3A3A, 0xFFF2F2F2,
        0xFFE7E0EC, 0xFF121212, 0xFF2B2B2B, 0xFFFAFAFA,
        // 第二排：偏色调
        0xFF1E2A38, 0xFF2A1E38, 0xFF38201E, 0xFF1F2E23,
        0xFF14252B, 0xFF2B2415, 0xFF2E1B2E, 0xFF1B1B2E,
    )
}

object InjectTextLimits {
    /** 超时范围：2 秒够本地命令，60 秒给慢速网络请求留余量。 */
    const val MIN_TIMEOUT_SECONDS = 2
    const val MAX_TIMEOUT_SECONDS = 60
    const val DEFAULT_TIMEOUT_SECONDS = 10

    /** 条目名、分组名的长度上限（面板网格里放不下更长的）。 */
    const val MAX_NAME_LENGTH = 24
    const val MAX_GROUP_NAME_LENGTH = 12
}

/** 面板实际生效的底色：跟随系统时按亮/暗主题取浅底/深底，否则用用户手选的色。 */
fun InjectTextPanelSettings.effectiveTintArgb(isDark: Boolean): Long =
    if (followSystemTheme) {
        if (isDark) {
            InjectTextPanelLimits.AUTO_DARK_TINT_ARGB
        } else {
            InjectTextPanelLimits.AUTO_LIGHT_TINT_ARGB
        }
    } else {
        tintArgb
    }

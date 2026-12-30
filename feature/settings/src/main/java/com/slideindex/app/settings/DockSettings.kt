package com.slideindex.app.settings

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItemCodec

enum class DockEdge(val wireName: String) {
    BOTTOM("Bottom"),
    TOP("Top"),
    LEFT("Left"),
    RIGHT("Right"),
    ;

    val isVertical: Boolean
        get() = this == LEFT || this == RIGHT

    companion object {
        fun fromWireName(name: String?): DockEdge = when (name) {
            "Top" -> TOP
            "Left" -> LEFT
            "Right" -> RIGHT
            else -> BOTTOM
        }
    }
}

enum class DockBarAlignment(val wireName: String) {
    START("Start"),
    CENTER("Center"),
    END("End"),
    ;

    companion object {
        fun fromWireName(name: String?): DockBarAlignment = when (name) {
            "Start" -> START
            "End" -> END
            else -> CENTER
        }
    }
}

enum class DockThemeMode {
    SOLID,
    PATTERN,
    AUTO,
}

data class DockPinnedItem(
    val id: String,
    val actionTypeId: Int,
    val actionPayload: String = "",
    val label: String = "",
    val enabled: Boolean = true,
) {
    fun toGestureAction(): GestureAction {
        val type = GestureActionType.fromId(actionTypeId)
        // Dock 的 actionPayload 与其它动作存储同口径（QuickLauncherItemCodec.encodeActionBody）：
        // LaunchApp 的 cloneUserId 与启动形态都在正文后缀里；旧数据（裸包名）也由它兼容解析。
        return QuickLauncherItemCodec.decodeActionBody(type, actionPayload)
            ?: GestureAction.from(type, actionPayload)
    }

    val actionType: GestureActionType
        get() = GestureActionType.fromId(actionTypeId)
}

data class DockConfig(
    val enabled: Boolean = false,
    val edge: DockEdge = DockEdge.BOTTOM,
    /** 展开态 Dock 栏体沿所在长边的对齐档位（左/中/右 或 上/中/下）。 */
    val barAlignment: DockBarAlignment = DockBarAlignment.CENTER,
    val backgroundColor: String = DEFAULT_BACKGROUND_COLOR,
    val showPinnedActions: Boolean = true,
    val maxPinnedItems: Int = DEFAULT_MAX_PINNED_ITEMS,
    val pinnedItems: List<DockPinnedItem> = defaultPinnedItems(),
    val showRecentApps: Boolean = true,
    val maxRecentApps: Int = DEFAULT_MAX_RECENT_APPS,
    val iconSizeDp: Float = DEFAULT_ICON_SIZE_DP,
    val backgroundAlpha: Float = DEFAULT_BACKGROUND_ALPHA,
    val collapseOnOutsideTouch: Boolean = false,
    val capsuleLengthDp: Float = DEFAULT_CAPSULE_LENGTH_DP,
    val capsuleThicknessDp: Float = DEFAULT_CAPSULE_THICKNESS_DP,
    val capsuleEdgeMarginDp: Float = DEFAULT_CAPSULE_EDGE_MARGIN_DP,
    /** 胶囊沿所在边缘方向的相对位置（0.0 = 左/上端，0.5 = 居中，1.0 = 右/下端）。 */
    val capsuleAlongFraction: Float = DEFAULT_CAPSULE_ALONG_FRACTION,
    val capsuleAlpha: Float = DEFAULT_CAPSULE_ALPHA,
    val hideInLandscape: Boolean = true,
    val hideWhenImeVisible: Boolean = true,
    /** 锁屏界面是否自动隐藏 Dock 栏（解锁后自动恢复）。 */
    val hideOnLockScreen: Boolean = true,
    val appLongPressMenuEnabled: Boolean = true,
    /** 长按 Dock 应用图标弹出的快捷菜单中，是否一并列出该应用的 Android 原生快捷方式（#202）。 */
    val showAppShortcutsInMenu: Boolean = false,
    val showStatusBar: Boolean = true,
    val showToolbar: Boolean = true,
    /** Dock 栏点击、拖动与长按的触感反馈；仍受全局「震动」总开关约束。 */
    val dockHapticEnabled: Boolean = true,
) {
    val themeMode: DockThemeMode
        get() {
            val raw = backgroundColor.trim()
            return when {
                raw.isEmpty() || raw.equals("auto", ignoreCase = true) -> DockThemeMode.AUTO
                raw.startsWith(PATTERN_PREFIX) -> DockThemeMode.PATTERN
                else -> DockThemeMode.SOLID
            }
        }

    fun normalized(): DockConfig {
        val effectivePinned = if (!showPinnedActions && !showRecentApps) true else showPinnedActions
        return copy(
            showPinnedActions = effectivePinned,
            maxPinnedItems = maxPinnedItems.coerceIn(MIN_MAX_COUNT, MAX_MAX_COUNT),
            maxRecentApps = maxRecentApps.coerceIn(MIN_MAX_COUNT, MAX_MAX_COUNT),
            iconSizeDp = iconSizeDp.coerceIn(MIN_ICON_SIZE_DP, MAX_ICON_SIZE_DP),
            backgroundAlpha = backgroundAlpha.coerceIn(MIN_BACKGROUND_ALPHA, MAX_BACKGROUND_ALPHA),
            capsuleLengthDp = capsuleLengthDp.coerceIn(MIN_CAPSULE_LENGTH_DP, MAX_CAPSULE_LENGTH_DP),
            capsuleThicknessDp = capsuleThicknessDp.coerceIn(MIN_CAPSULE_THICKNESS_DP, MAX_CAPSULE_THICKNESS_DP),
            capsuleEdgeMarginDp = capsuleEdgeMarginDp.coerceIn(MIN_CAPSULE_EDGE_MARGIN_DP, MAX_CAPSULE_EDGE_MARGIN_DP),
            capsuleAlongFraction = capsuleAlongFraction.coerceIn(MIN_CAPSULE_ALONG_FRACTION, MAX_CAPSULE_ALONG_FRACTION),
            capsuleAlpha = capsuleAlpha.coerceIn(MIN_CAPSULE_ALPHA, MAX_CAPSULE_ALPHA),
        )
    }

    companion object {
        const val PATTERN_PREFIX = "texture:"
        const val DEFAULT_BACKGROUND_PATTERN = "aurora_mist"
        const val DEFAULT_BACKGROUND_COLOR = PATTERN_PREFIX + DEFAULT_BACKGROUND_PATTERN
        const val DEFAULT_SOLID_COLOR = "#1C1C1E"
        const val AUTO_THEME_VALUE = "auto"

        const val DEFAULT_MAX_PINNED_ITEMS = 4
        const val DEFAULT_MAX_RECENT_APPS = 4
        const val MIN_MAX_COUNT = 1
        const val MAX_MAX_COUNT = 12

        const val DEFAULT_ICON_SIZE_DP = 44f
        const val MIN_ICON_SIZE_DP = 24f
        const val MAX_ICON_SIZE_DP = 56f

        const val DEFAULT_BACKGROUND_ALPHA = 0.85f
        const val MIN_BACKGROUND_ALPHA = 0.20f
        const val MAX_BACKGROUND_ALPHA = 1.0f

        const val DEFAULT_CAPSULE_LENGTH_DP = 72f
        const val MIN_CAPSULE_LENGTH_DP = 36f
        const val MAX_CAPSULE_LENGTH_DP = 160f

        const val DEFAULT_CAPSULE_THICKNESS_DP = 6f
        const val MIN_CAPSULE_THICKNESS_DP = 4f
        const val MAX_CAPSULE_THICKNESS_DP = 14f

        const val DEFAULT_CAPSULE_EDGE_MARGIN_DP = 2f
        const val MIN_CAPSULE_EDGE_MARGIN_DP = 0f
        const val MAX_CAPSULE_EDGE_MARGIN_DP = 96f

        const val DEFAULT_CAPSULE_ALONG_FRACTION = 0.5f
        const val MIN_CAPSULE_ALONG_FRACTION = 0.05f
        const val MAX_CAPSULE_ALONG_FRACTION = 0.95f

        const val DEFAULT_CAPSULE_ALPHA = 0.55f
        const val MIN_CAPSULE_ALPHA = 0.05f
        const val MAX_CAPSULE_ALPHA = 0.95f

        val PRESET_COLORS: List<String> = listOf(
            "#1C1C1E",
            "#FFFFFF",
            "#0D0E12",
            "#1E293B",
            "#134E4A",
            "#312E81",
            "#7F1D1D",
            "#78350F",
            "#14532D",
            "#3F3F46",
        )

        val PRESET_PATTERNS: List<String> = listOf(
            DEFAULT_BACKGROUND_PATTERN,
            "ocean_glass",
            "sunset_silk",
            "emerald_wave",
            "obsidian_grid",
            "linen_paper",
        )

        fun defaultPinnedItems(): List<DockPinnedItem> = listOf(
            DockPinnedItem(
                id = "default_home",
                actionTypeId = GestureActionType.HOME.id,
            ),
            DockPinnedItem(
                id = "default_back",
                actionTypeId = GestureActionType.BACK.id,
            ),
            DockPinnedItem(
                id = "default_recents",
                actionTypeId = GestureActionType.RECENTS.id,
            ),
            DockPinnedItem(
                id = "default_app_drawer",
                actionTypeId = GestureActionType.DOCK_APP_DRAWER.id,
            ),
            // 默认不提供最小化；保留在列表里关掉，用户需要时可在固定功能页打开。
            DockPinnedItem(
                id = "default_toggle_dock",
                actionTypeId = GestureActionType.TOGGLE_DOCK.id,
                enabled = false,
            ),
        )
    }
}

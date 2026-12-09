package com.slideindex.app.widget.component.launcher

import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Offset
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.overlay.TaskSwitcherMenuItem

/**
 * 应用启动器微件数据模型。
 */
data class LauncherAppEntry(
    val key: String,
    val packageName: String,
    val cloneUserId: Int,
    val name: String,
    val letter: Char,
    val pinyinFirst: String,
    val pinyinFull: String,
    val isSystem: Boolean,
    val isFrozen: Boolean,
    val icon: Drawable?,
    val clickCount: Int = 0,
    val lastLaunchTime: Long = 0L,
    val isFavorite: Boolean = false,
)

data class LauncherShortcutEntry(
    val id: String,
    val groupName: String,
    val name: String,
    val shortcut: ActivityShortcut,
    val pinyinFirst: String,
    val pinyinFull: String,
)

data class LauncherSystemShortcutGroup(
    val packageName: String,
    val appName: String,
    val appIcon: Drawable?,
    val shortcuts: List<LauncherSystemShortcutEntry>,
)

data class LauncherSystemShortcutEntry(
    val id: String,
    val packageName: String,
    val appName: String,
    val label: String,
    val menuItem: TaskSwitcherMenuItem,
    val pinyinFirst: String,
    val pinyinFull: String,
)

enum class CapsulePhase {
    PRIMARY_HOLD,
    MENU_SLIDE,
    CANCELLED,
}

data class QuickCapsuleMenuState(
    val app: LauncherAppEntry,
    val startPosInOverlay: Offset,
    val currentPosInOverlay: Offset,
    val phase: CapsulePhase = CapsulePhase.PRIMARY_HOLD,
    val hoveredIndex: Int = 0,
)

data class BottomDragMenuState(
    val app: LauncherAppEntry,
    val currentPosInOverlay: Offset,
    val hoveredIndex: Int? = null,
    val isStaticClickMode: Boolean = false,
)

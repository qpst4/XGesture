package com.slideindex.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.MotionEvent
import com.slideindex.app.data.AppInfo
import com.slideindex.app.launcher.QuickLauncherGridLogic.moveIndex
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.launcher.QuickLauncherPanel
import com.slideindex.app.launcher.mergeIntoFolder
import com.slideindex.app.settings.AppSettings

internal class QuickLauncherPanelController(
    private val host: Host
) {
    interface Host {
        val context: Context
        fun settings(): AppSettings
        fun activeQuickLauncherPanel(): QuickLauncherPanel
        fun side(): PanelSide
        fun apps(): List<AppInfo>
        fun isPanelReady(): Boolean
        fun isAddDialogShowing(): Boolean
        fun dp(value: Float): Float
        fun sp(value: Float): Float
        fun invalidate()
        fun postInvalidateOnAnimation() = invalidate()
        fun hapticTick()
        fun showAddDialog(
            configuredAppPackages: Set<String>,
            configuredShortcutKeys: Set<String>,
            configuredActionKeys: Set<String>,
            onAdd: (QuickLauncherItem) -> Unit,
            onRemove: (QuickLauncherItem) -> Unit
        )
        fun onPersist(items: List<QuickLauncherItem>)
        fun isQuickLauncherVisible(): Boolean
        fun quickLauncherPageSize(): Int
        fun onEditDragMove(touchX: Float, localY: Float, panelRect: RectF)
        fun onEditDragBegan()
        fun resolveEditDragTargetGlobal(touchX: Float, localY: Float, panelRect: RectF): Int
        fun editDragSlotMetrics(globalSlot: Int, panelRect: RectF): EditDragSlotMetrics?
        fun isInEditAutoPageZone(touchX: Float, panelRect: RectF): Boolean
        fun currentPageDragOffset(): Float
        fun currentPageIndex(): Int
        fun postDelayed(runnable: Runnable, delayMs: Long)
        fun removeCallbacks(runnable: Runnable)
        fun switchToNextPanel()
        fun switchToPanel(panelId: String)
        fun allPanels(): List<QuickLauncherPanel>
        fun hasMultiplePanels(): Boolean
        fun currentPanelName(): String
        fun movePanelAnchor(deltaX: Float, deltaY: Float)
        fun togglePinMode()
        fun isPinned(): Boolean
        fun onFolderOpen(globalIndex: Int)
        fun onFolderItemsUpdated(globalIndex: Int, newChildren: List<QuickLauncherItem>)
    }

    internal data class EditDragSlotMetrics(
        val iconCenterX: Float,
        val iconCenterY: Float,
        val iconSize: Float,
        val cellLeft: Float,
        val cellTop: Float,
        val cellWidth: Float,
        val cellHeight: Float
    )

    typealias ToolbarAction = QuickLauncherPanelToolbar.ToolbarAction
    typealias ToolbarLayoutMetrics = QuickLauncherPanelToolbar.ToolbarLayoutMetrics

    fun allPanels(): List<QuickLauncherPanel> = host.allPanels()
    fun switchToPanel(panelId: String) = host.switchToPanel(panelId)
    fun movePanelAnchor(deltaX: Float, deltaY: Float) = host.movePanelAnchor(deltaX, deltaY)
    fun togglePinMode() = host.togglePinMode()

    private val toolbar = QuickLauncherPanelToolbar(this, host)
    internal val dragAnimator = QuickLauncherDragAnimator()
    private val management = QuickLauncherPanelManagementHandler(this, host, toolbar)

    var editMode: Boolean = false
        private set

    /**
     * 当前面板是否处于「钉住」态（由 [QuickLauncherOverlayController.draw] 每帧同步）。
     *
     * 工具栏据此多画一个「×」：钉住态不再抢焦点，返回键收不到派发，必须有一个看得见的出口。
     */
    var pinned: Boolean = false

    /** 工具栏「×」的回调（由 [QuickLauncherOverlayController] 注入）。 */
    var onCloseRequested: (() -> Unit)? = null

    var itemPageOffset: Int = 0
        internal set

    /**
     * 编辑 / 拖拽期间的本地副本；`null` 表示"直接显示面板里保存的那份"。
     *
     * 用可空而不是空列表：用户把最后一项删掉时，本地副本就是空列表，必须照样算"有本地改动"
     * 并写回，否则会退回读设置里的旧列表，最后一项看起来又复活了。
     */
    private var localItems: List<QuickLauncherItem>? = null
    private var hasPendingPersist: Boolean = false

    fun reset() {
        if (hasPendingPersist) {
            persistLocalItems()
        }
        editMode = false
        toolbar.reset()
        management.reset()
        dragAnimator.reset()
        localItems = null
        hasPendingPersist = false
    }

    fun onActivePanelChanged() {
        if (hasPendingPersist) {
            persistLocalItems()
        }
        dragAnimator.reset()
        localItems = null
        hasPendingPersist = false
    }

    fun setEditMode(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        if (!enabled) {
            management.onEditModeDisabled()
            toolbar.onEditModeDisabled()
            dragAnimator.reset()
            persistLocalItems()
        }
        host.invalidate()
    }

    fun setItemPageOffset(offset: Int) {
        itemPageOffset = offset.coerceAtLeast(0)
    }

    fun syncSettings(@Suppress("UNUSED_PARAMETER") settings: AppSettings) {
        if (!host.isQuickLauncherVisible()) return
        if (editMode || management.isDragging()) return
        localItems = null
    }

    fun displayItems(panel: QuickLauncherPanel): List<QuickLauncherItem> =
        itemsForDisplay() ?: panel.items

    /** 编辑 / 拖拽期间用本地副本，其余时候面板内容就是设置里保存的那份（没有"空面板自动填充"）。 */
    private fun itemsForDisplay(): List<QuickLauncherItem>? =
        localItems?.takeIf { editMode || management.isDragging() }

    internal fun displayItems(): List<QuickLauncherItem> =
        displayItems(host.activeQuickLauncherPanel())

    fun shouldShowToolbar(settings: AppSettings): Boolean = toolbar.shouldShowToolbar()
    fun toolbarLayoutMetrics(): ToolbarLayoutMetrics = toolbar.toolbarLayoutMetrics()
    fun contentReserveWidth(settings: AppSettings): Float = toolbar.contentReserveWidth()
    fun toolbarBounds(): RectF = toolbar.toolbarBounds()
    fun toolbarContains(localX: Float, localY: Float): Boolean = toolbar.toolbarContains(localX, localY)
    fun combinedContentRect(panelRect: RectF): RectF = toolbar.combinedContentRect(panelRect)
    fun layoutToolbar(panelRect: RectF) = toolbar.layoutToolbar(panelRect)
    fun drawToolbar(canvas: Canvas, panelRect: RectF) = toolbar.drawToolbar(canvas, panelRect)
    fun layoutDeleteBadges(cells: List<RectF>) =
        toolbar.layoutDeleteBadges(cells, management.dragSourceIndex())
    fun drawDeleteBadges(canvas: Canvas) = toolbar.drawDeleteBadges(canvas)
    fun cancelPendingDrag() = management.cancelPendingDrag()

    fun resolveToolbarAction(localX: Float, localY: Float, panelRect: RectF): ToolbarAction? =
        toolbar.resolveToolbarAction(localX, localY, panelRect)

    fun commitToolbarAtRelease(
        localX: Float,
        localY: Float,
        panelRect: RectF,
        tapGesture: Boolean,
        toolbarCommitAllowed: Boolean,
        allowSlideRelease: Boolean = false
    ): Boolean {
        val handled = toolbar.commitToolbarAtRelease(
            localX = localX,
            localY = localY,
            panelRect = panelRect,
            tapGesture = tapGesture,
            toolbarCommitAllowed = toolbarCommitAllowed,
            allowSlideRelease = allowSlideRelease
        )
        if (handled) {
            management.reset()
            host.invalidate()
        }
        return handled
    }

    fun handleManagementTouch(
        event: MotionEvent,
        localX: Float,
        localY: Float,
        panelRect: RectF,
        cellBounds: List<Pair<Any, RectF>>,
        tapGesture: Boolean = false,
        toolbarCommitAllowed: Boolean = true
    ): Boolean = management.handleManagementTouch(
        event = event,
        localX = localX,
        localY = localY,
        panelRect = panelRect,
        cellBounds = cellBounds,
        tapGesture = tapGesture,
        toolbarCommitAllowed = toolbarCommitAllowed
    )

    fun isDragging(): Boolean = management.isDragging()
    fun dragSourceIndex(): Int = management.dragSourceIndex()
    fun dragDestinationIndex(): Int = management.dragDestinationIndex()
    fun dragSourceGlobal(): Int = management.dragSourceGlobal()
    fun dragDestinationGlobal(): Int = management.dragDestinationGlobal()
    fun dragMergeTargetGlobal(): Int = management.dragMergeTargetGlobal()
    fun dragMergeCandidateGlobal(): Int = management.dragMergeCandidateGlobal()
    fun dragMergeProgress(): Float = management.dragMergeProgress()
    fun dragSourceOnPage(pageStart: Int, pageSize: Int): Boolean =
        management.dragSourceOnPage(pageStart, pageSize)
    fun dragSourceOnCurrentPage(): Boolean = management.dragSourceOnCurrentPage()
    fun dragPointerX(): Float = management.dragPointerX()
    fun dragPointerY(): Float = management.dragPointerY()
    fun dragVisualOffsetForPage(pageStart: Int, pageSize: Int): Pair<Float, Float> =
        management.dragVisualOffsetForPage(pageStart, pageSize)
    fun dragVisualOffset(index: Int): Pair<Float, Float> = management.dragVisualOffset(index)
    fun syncPageLocalDragTarget() = management.syncPageLocalDragTarget()

    internal fun openAddDialog(folderGlobalIndex: Int = -1) {
        if (host.isAddDialogShowing()) return
        val isTargetingFolder = folderGlobalIndex >= 0
        val currentItems = workingItems()
        val targetFolder = if (isTargetingFolder && folderGlobalIndex in currentItems.indices) {
            currentItems[folderGlobalIndex]
        } else {
            null
        }
        val items = if (targetFolder != null && targetFolder.type == QuickLauncherItemType.FOLDER) {
            targetFolder.folderItems()
        } else {
            currentItems
        }
        val configuredAppPackages = items
            .filter { it.type == QuickLauncherItemType.APP }
            .map { it.payload }
            .toSet()
        val configuredShortcutKeys = items
            .filter { it.type == QuickLauncherItemType.SHORTCUT }
            .mapNotNull { item -> QuickLauncherItemCodec.shortcutItemKey(item) }
            .toSet()
        val configuredActionKeys = items
            .filter { it.type == QuickLauncherItemType.ACTION }
            .mapNotNull { QuickLauncherItemCodec.parseActionPayload(it.payload)?.let(QuickLauncherItemCodec::actionKey) }
            .toSet()
        host.showAddDialog(
            configuredAppPackages,
            configuredShortcutKeys,
            configuredActionKeys,
            onAdd = { added ->
                if (isTargetingFolder && folderGlobalIndex in workingItems().indices) {
                    val rootItems = workingItems().toMutableList()
                    val folder = rootItems[folderGlobalIndex]
                    if (folder.type == QuickLauncherItemType.FOLDER) {
                        val newChildren = folder.folderItems() + added
                        val updatedFolder = folder.withFolderItems(newChildren)
                        rootItems[folderGlobalIndex] = updatedFolder
                        localItems = rootItems
                        persistLocalItems()
                        host.onFolderItemsUpdated(folderGlobalIndex, newChildren)
                    }
                } else {
                    localItems = workingItems() + added
                    persistLocalItems()
                }
                host.invalidate()
            },
            onRemove = { removed ->
                if (isTargetingFolder && folderGlobalIndex in workingItems().indices) {
                    val rootItems = workingItems().toMutableList()
                    val folder = rootItems[folderGlobalIndex]
                    if (folder.type == QuickLauncherItemType.FOLDER) {
                        val folderChildren = folder.folderItems()
                        val removeIdx = folderChildren.indexOfFirst { it.type == removed.type && it.payload == removed.payload }
                        if (removeIdx >= 0) {
                            val newChildren = folderChildren.filterIndexed { i, _ -> i != removeIdx }
                            val updatedFolder = folder.withFolderItems(newChildren)
                            rootItems[folderGlobalIndex] = updatedFolder
                            localItems = rootItems
                            persistLocalItems()
                            host.onFolderItemsUpdated(folderGlobalIndex, newChildren)
                        }
                    }
                } else {
                    val current = workingItems()
                    val removeIndex = current.indexOfFirst { item ->
                        item.type == removed.type && item.payload == removed.payload
                    }
                    if (removeIndex >= 0) {
                        localItems = current.filterIndexed { index, _ -> index != removeIndex }
                        persistLocalItems()
                    }
                }
                host.invalidate()
            }
        )
    }

    fun switchToNextPanel() {
        host.switchToNextPanel()
    }

    internal fun updateFolderItems(folderGlobalIndex: Int, newChildren: List<QuickLauncherItem>) {
        val current = workingItems().toMutableList()
        val folder = current.getOrNull(folderGlobalIndex) ?: return
        if (folder.type != QuickLauncherItemType.FOLDER) return
        current[folderGlobalIndex] = folder.withFolderItems(newChildren)
        localItems = current
        persistLocalItems()
        host.invalidate()
    }

    internal fun removeFolderChildItem(folderGlobalIndex: Int, childIndex: Int) {
        val current = workingItems().toMutableList()
        val folder = current.getOrNull(folderGlobalIndex) ?: return
        if (folder.type != QuickLauncherItemType.FOLDER) return
        val children = folder.folderItems()
        if (childIndex !in children.indices) return
        val updatedChildren = children.filterIndexed { i, _ -> i != childIndex }
        current[folderGlobalIndex] = folder.withFolderItems(updatedChildren)
        localItems = current
        persistLocalItems()
        host.onFolderItemsUpdated(folderGlobalIndex, updatedChildren)
        host.hapticTick()
        host.invalidate()
    }

    internal fun moveFolderChildItem(folderGlobalIndex: Int, from: Int, to: Int) {
        val current = workingItems().toMutableList()
        val folder = current.getOrNull(folderGlobalIndex) ?: return
        if (folder.type != QuickLauncherItemType.FOLDER) return
        val children = folder.folderItems()
        if (from !in children.indices || to !in 0..children.size || from == to) return
        val updatedChildren = children.moveIndex(from, to)
        current[folderGlobalIndex] = folder.withFolderItems(updatedChildren)
        localItems = current
        persistLocalItems()
        host.onFolderItemsUpdated(folderGlobalIndex, updatedChildren)
    }

    internal fun workingItems(): List<QuickLauncherItem> =
        itemsForDisplay() ?: host.activeQuickLauncherPanel().items

    internal fun removeItemAt(pageLocalIndex: Int) {
        val index = itemPageOffset + pageLocalIndex
        val current = workingItems()
        if (index !in current.indices) return
        localItems = current.filterIndexed { i, _ -> i != index }
        host.hapticTick()
        persistLocalItems()
        host.invalidate()
    }

    internal fun moveItemGlobal(from: Int, to: Int) {
        val current = workingItems().toMutableList()
        if (from !in current.indices || to !in 0..current.size) return
        if (from == to) return
        val item = current.removeAt(from)
        current.add(to.coerceIn(0, current.size), item)
        localItems = current
        if (editMode) {
            hasPendingPersist = true
        } else {
            persistLocalItems()
        }
    }

    internal fun mergeItemsGlobal(from: Int, target: Int) {
        val current = workingItems()
        val next = current.mergeIntoFolder(from, target)
        if (next != current) {
            localItems = next
            persistLocalItems()
            host.hapticTick()
            host.invalidate()
        }
    }

    /**
     * 写回当前面板的条目。
     *
     * 空列表照样写：用户把最后一项删掉后，"面板是空的"必须落盘，否则下次打开会读回旧列表。
     */
    private fun persistLocalItems() {
        hasPendingPersist = false
        val items = localItems ?: return
        host.onPersist(items)
    }

    fun collectAccessibilityNodes(context: Context, panelRect: RectF): List<OverlayVirtualNode> =
        toolbar.collectAccessibilityNodes(context, panelRect)
}

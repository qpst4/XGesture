package com.slideindex.app.widget

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayPanelTheme
import kotlin.math.roundToInt

/**
 * 编辑态 / 调整布局态顶部独立胶囊（对齐一墨 `d71.h`）：
 * - 编辑态：`[调整布局] | ⚙ | [完成]`
 * - 调整布局态：`[重置] ([同步]) | ⚙ | [完成]`
 * - 点击「同步」时胶囊圆角收窄并在下方展开「同步到其他面板」多选区；
 * - 拖动/拉伸/捏合进行中 150ms 淡出，避免遮挡手势。
 */
class WidgetEditTopCapsuleView(context: Context) : LinearLayout(context) {

    data class SyncSelection(
        val targetPageIds: Set<Long>,
        val syncPositionAndSize: Boolean,
        val syncRowsAndColumns: Boolean,
    )

    var onEnterAdjustLayout: (() -> Unit)? = null
    var onResetLayout: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null
    var onApplySync: ((SyncSelection) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val isDark = OverlayPanelTheme.isDarkTheme(context)

    private val capsuleBg = GradientDrawable().apply {
        setColor(if (isDark) 0xFF222429.toInt() else 0xFFFFFFFF.toInt())
        setStroke((1f * density).roundToInt(), if (isDark) 0x33FFFFFF else 0x1F000000)
        cornerRadius = CAPSULE_RADIUS_NORMAL_DP * density
    }

    private val primaryLeftBtn: TextView
    private val syncToggleBtn: TextView
    private val dividerView: View
    private val settingsBtn: ImageView
    private val doneBtn: TextView

    private val syncPanelContainer: LinearLayout
    private val syncPagesList: LinearLayout
    private val syncPosSizeCheck: CheckBox
    private val syncRowsColsCheck: CheckBox
    private val syncSelectAllBtn: TextView
    private val syncConfirmBtn: TextView

    private var inAdjustMode = false
    private var syncExpanded = false
    private var otherPages: List<WidgetPanelPage> = emptyList()
    private val selectedTargetIds = LinkedHashSet<Long>()
    private val pageCheckBoxes = mutableListOf<Pair<Long, CheckBox>>()

    init {
        orientation = VERTICAL
        background = capsuleBg
        elevation = 8f * density
        val padH = (8f * density).roundToInt()
        val padV = (6f * density).roundToInt()
        setPadding(padH, padV, padH, padV)
        visibility = GONE

        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val secondaryBgColor = if (isDark) 0xFF32363F.toInt() else 0xFFF1F3F5.toInt()
        val primaryTextColor = if (isDark) 0xFFF3F4F6.toInt() else 0xFF1F2937.toInt()
        val secondaryTextColor = if (isDark) 0xFFD1D5DB.toInt() else 0xFF374151.toInt()

        primaryLeftBtn = createPillTextButton(
            text = context.getString(R.string.widget_capsule_adjust_layout),
            bgColor = secondaryBgColor,
            textColor = primaryTextColor,
            minWidthDp = 92f,
        ) {
            if (inAdjustMode) {
                collapseSyncPanel()
                onResetLayout?.invoke()
            } else {
                onEnterAdjustLayout?.invoke()
            }
        }
        topRow.addView(primaryLeftBtn)

        syncToggleBtn = createPillTextButton(
            text = context.getString(R.string.widget_capsule_sync),
            bgColor = secondaryBgColor,
            textColor = primaryTextColor,
            minWidthDp = 58f,
        ) {
            toggleSyncPanel()
        }.apply {
            visibility = GONE
        }
        topRow.addView(
            syncToggleBtn,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = (6f * density).roundToInt()
            },
        )

        dividerView = View(context).apply {
            setBackgroundColor(if (isDark) 0x33FFFFFF else 0x22000000)
        }
        topRow.addView(
            dividerView,
            LayoutParams((1f * density).roundToInt().coerceAtLeast(1), (18f * density).roundToInt()).apply {
                marginStart = (8f * density).roundToInt()
                marginEnd = (6f * density).roundToInt()
            },
        )

        settingsBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_widget_settings)
            setColorFilter(secondaryTextColor)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (7f * density).roundToInt()
            setPadding(pad, pad, pad, pad)
            contentDescription = context.getString(R.string.widget_capsule_panel_settings)
            setOnClickListener {
                collapseSyncPanel()
                onOpenSettings?.invoke()
            }
        }
        val iconSize = (36f * density).roundToInt()
        topRow.addView(settingsBtn, LayoutParams(iconSize, iconSize))

        doneBtn = createPillTextButton(
            text = context.getString(R.string.widget_capsule_done),
            bgColor = ACCENT_BLUE,
            textColor = Color.WHITE,
            minWidthDp = 64f,
            bold = true,
        ) {
            collapseSyncPanel()
            onDone?.invoke()
        }
        topRow.addView(
            doneBtn,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = (6f * density).roundToInt()
            },
        )

        addView(topRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        // 「同步到其他面板」折叠区
        syncPanelContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
            setPadding((6f * density).roundToInt(), (10f * density).roundToInt(), (6f * density).roundToInt(), (4f * density).roundToInt())
        }

        val syncHeaderRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val syncTitle = TextView(context).apply {
            text = context.getString(R.string.widget_capsule_sync_other_pages)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryTextColor)
        }
        syncHeaderRow.addView(syncTitle, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        syncSelectAllBtn = TextView(context).apply {
            text = context.getString(R.string.widget_capsule_select_all)
            textSize = 12f
            setTextColor(ACCENT_BLUE)
            val pad = (6f * density).roundToInt()
            setPadding(pad, pad / 2, pad, pad / 2)
            setOnClickListener { toggleSelectAllPages() }
        }
        syncHeaderRow.addView(syncSelectAllBtn)
        syncPanelContainer.addView(syncHeaderRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val pagesScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
        }
        syncPagesList = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        pagesScroll.addView(syncPagesList, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        syncPanelContainer.addView(
            pagesScroll,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4f * density).roundToInt()
            },
        )

        val optionsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        syncPosSizeCheck = CheckBox(context).apply {
            text = context.getString(R.string.widget_capsule_sync_position_size)
            textSize = 12f
            setTextColor(secondaryTextColor)
            isChecked = true
            setOnCheckedChangeListener { _, _ -> updateSyncConfirmState() }
        }
        syncRowsColsCheck = CheckBox(context).apply {
            text = context.getString(R.string.widget_capsule_sync_rows_columns)
            textSize = 12f
            setTextColor(secondaryTextColor)
            isChecked = true
            setOnCheckedChangeListener { _, _ -> updateSyncConfirmState() }
        }
        optionsRow.addView(syncPosSizeCheck)
        optionsRow.addView(
            syncRowsColsCheck,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = (10f * density).roundToInt()
            },
        )
        syncPanelContainer.addView(
            optionsRow,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6f * density).roundToInt()
            },
        )

        syncConfirmBtn = createPillTextButton(
            text = context.getString(R.string.widget_capsule_apply_sync),
            bgColor = ACCENT_BLUE,
            textColor = Color.WHITE,
            minWidthDp = 96f,
            bold = true,
        ) {
            if (canSubmitSync()) {
                val selection = SyncSelection(
                    targetPageIds = selectedTargetIds.toSet(),
                    syncPositionAndSize = syncPosSizeCheck.isChecked,
                    syncRowsAndColumns = syncRowsColsCheck.isChecked,
                )
                collapseSyncPanel()
                onApplySync?.invoke(selection)
            }
        }
        syncPanelContainer.addView(
            syncConfirmBtn,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8f * density).roundToInt()
            },
        )

        addView(syncPanelContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun createPillTextButton(
        text: String,
        bgColor: Int,
        textColor: Int,
        minWidthDp: Float,
        bold: Boolean = false,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        this.text = text
        textSize = 13f
        if (bold) setTypeface(null, Typeface.BOLD)
        setTextColor(textColor)
        gravity = Gravity.CENTER
        minWidth = (minWidthDp * density).roundToInt()
        val hPad = (14f * density).roundToInt()
        val vPad = (8f * density).roundToInt()
        setPadding(hPad, vPad, hPad, vPad)
        background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 18f * density
        }
        setOnClickListener { onClick() }
    }

    fun updateMode(
        editMode: Boolean,
        adjustMode: Boolean,
        allPages: List<WidgetPanelPage>,
        currentPageId: Long,
    ) {
        inAdjustMode = adjustMode
        if (!editMode && !adjustMode) {
            collapseSyncPanel()
            visibility = GONE
            return
        }
        visibility = VISIBLE
        primaryLeftBtn.text = context.getString(
            if (adjustMode) R.string.widget_capsule_reset else R.string.widget_capsule_adjust_layout,
        )

        otherPages = allPages.filter { it.id != currentPageId }
        val showSync = adjustMode && otherPages.isNotEmpty()
        syncToggleBtn.visibility = if (showSync) VISIBLE else GONE
        if (!showSync) {
            collapseSyncPanel()
        } else {
            rebuildSyncPageChoices()
        }
    }

    fun setGestureActive(active: Boolean) {
        if (visibility != VISIBLE) return
        if (active && syncExpanded) {
            collapseSyncPanel()
        }
        animate().cancel()
        animate()
            .alpha(if (active) 0f else 1f)
            .setDuration(150L)
            .start()
    }

    fun collapseSyncPanel() {
        if (!syncExpanded) return
        syncExpanded = false
        syncPanelContainer.visibility = GONE
        capsuleBg.cornerRadius = CAPSULE_RADIUS_NORMAL_DP * density
        invalidate()
    }

    private fun toggleSyncPanel() {
        if (otherPages.isEmpty()) return
        syncExpanded = !syncExpanded
        syncPanelContainer.visibility = if (syncExpanded) VISIBLE else GONE
        capsuleBg.cornerRadius = (if (syncExpanded) CAPSULE_RADIUS_EXPANDED_DP else CAPSULE_RADIUS_NORMAL_DP) * density
        if (syncExpanded) {
            rebuildSyncPageChoices()
        }
        invalidate()
    }

    private fun rebuildSyncPageChoices() {
        syncPagesList.removeAllViews()
        pageCheckBoxes.clear()
        selectedTargetIds.retainAll(otherPages.map { it.id }.toSet())
        val textColor = if (isDark) 0xFFE5E7EB.toInt() else 0xFF1F2937.toInt()

        otherPages.forEachIndexed { idx, page ->
            val label = page.name.ifBlank { context.getString(R.string.widget_capsule_page_name, idx + 1) }
            val cb = CheckBox(context).apply {
                text = label
                textSize = 13f
                setTextColor(textColor)
                isChecked = selectedTargetIds.contains(page.id)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedTargetIds.add(page.id) else selectedTargetIds.remove(page.id)
                    updateSyncConfirmState()
                }
            }
            pageCheckBoxes.add(page.id to cb)
            syncPagesList.addView(cb, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        updateSyncConfirmState()
    }

    private fun toggleSelectAllPages() {
        val allSelected = otherPages.isNotEmpty() && selectedTargetIds.size == otherPages.size
        if (allSelected) {
            selectedTargetIds.clear()
            pageCheckBoxes.forEach { it.second.isChecked = false }
        } else {
            selectedTargetIds.clear()
            otherPages.forEach { selectedTargetIds.add(it.id) }
            pageCheckBoxes.forEach { it.second.isChecked = true }
        }
        updateSyncConfirmState()
    }

    private fun canSubmitSync(): Boolean =
        selectedTargetIds.isNotEmpty() && (syncPosSizeCheck.isChecked || syncRowsColsCheck.isChecked)

    private fun updateSyncConfirmState() {
        val allSelected = otherPages.isNotEmpty() && selectedTargetIds.size == otherPages.size
        syncSelectAllBtn.text = context.getString(
            if (allSelected) R.string.widget_capsule_select_none else R.string.widget_capsule_select_all,
        )
        val enabled = canSubmitSync()
        syncConfirmBtn.isEnabled = enabled
        syncConfirmBtn.alpha = if (enabled) 1f else 0.45f
    }

    companion object {
        private const val ACCENT_BLUE = 0xFF3B82F6.toInt()
        private const val CAPSULE_RADIUS_NORMAL_DP = 21f
        private const val CAPSULE_RADIUS_EXPANDED_DP = 10f
    }
}

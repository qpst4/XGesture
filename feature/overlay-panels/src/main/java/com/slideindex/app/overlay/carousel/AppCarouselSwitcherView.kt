package com.slideindex.app.overlay.carousel

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.AppCarouselClosePlan
import com.slideindex.app.settings.AppCarouselListSource
import com.slideindex.app.settings.AppCarouselSwitcherSettings
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.TaskSwitcherCloseMode
import com.slideindex.app.util.CloneBadge
import com.slideindex.app.util.HapticHelper
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.RecentAppEntry
import com.slideindex.app.util.TaskSwitcherLockStore
import kotlin.math.abs
import kotlin.math.roundToInt

data class AppCarouselItem(
    val packageName: String,
    val label: String,
    val iconBitmap: Bitmap,
    val cardColors: AppCarouselCardColors,
    val isCloseAll: Boolean = false,
    /** 最近任务里的任务 id；0 = 只有 UsageStats / 已安装应用，没有任务。 */
    val taskId: Int = 0,
    val rawIdentifier: String = packageName,
    val topComponent: String = "",
    /** 分身/工作资料所在 user；0 = 主用户。 */
    val userId: Int = 0,
    val isClone: Boolean = false,
)

enum class CarouselVerticalAction {
    NONE,
    SPLIT_SCREEN,
    FLOATING,
    CLOSE_APP,
}

/**
 * 独立应用切换器视图（扩展支持分屏、小窗、关闭应用及全部关闭）：
 * 1. 最多显示 8 个最新使用过的 app，末尾固定为 ×（全部关闭）；
 * 2. 卡片行固定显示在屏幕纵向正中央；
 * 3. 手指在全屏任意位置左右滑动即可控制轮播，无需点在卡片上；
 * 4. 手指向上滑动依次激活：分屏（Split screen）、小窗（Floating）、关闭（Close app）；
 * 5. 向上越过关闭项或向下滑动均进入取消状态，松手关闭面板；
 * 6. 自适应 Palette 主色调 Squircle 卡片大图标 + 触感震动反馈。
 */
@SuppressLint("ViewConstructor")
class AppCarouselSwitcherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    /** 关闭动作的执行方（`:app` 注入）；为空时关闭不生效。 */
    private val closeHost: AppCarouselCloseHost? = null,
    /** 是否有特权权限：后台任务模式用来区分「没任务」和「没权限」。 */
    private val privilegedAccess: Boolean = true,
    private val onDismissRequest: () -> Unit,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val cardBaseWidth = 76f * density
    private val cardBaseHeight = 84f * density
    private val cardSpacing = 16f * density
    private val cornerRadius = 22f * density
    private var carouselSettings: AppCarouselSwitcherSettings = AppCarouselSwitcherSettings()
    private var appSettings: AppSettings? = null
    private var listSource: AppCarouselListSource = AppCarouselListSource.RECENT_APPS
    private var isLoading = false
    private var lockedPackages: Set<String> = emptySet()
    private val items = mutableListOf<AppCarouselItem>()
    private var selectedIndex = 0
    private var lastHapticIndex = 0
    private var loadGeneration = 0
    private var basePackages: List<String> = emptyList()
    private var recentTaskEntries: List<RecentAppEntry> = emptyList()

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var currentTouchX = 0f
    private var currentTouchY = 0f
    private var isCancelled = false
    private var isDownCancelled = false
    private var isUpOvershootCancelled = false
    private var selectedVerticalAction = CarouselVerticalAction.NONE
    /** 当前上滑距离（px），用于让上方三个操作按钮随手指上滑渐显。 */
    private var upDistForOptions = 0f
    private var scrollOffset = 0f
    private var targetScrollOffset = 0f
    private var scrollAnimator: ValueAnimator? = null

    private val bgDimPaint = Paint().apply { color = 0x88000000.toInt() }
    private val cardPlatePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * density
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f * density, 0f, 2f * density, 0x88000000.toInt())
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt()
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }
    /** 锁定任务卡片右上角的锁角标：底板 + 锁体 + 锁钩。 */
    private val lockPlatePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lockGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
    }
    private val lockStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }

    private val optionPlatePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val optionStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val optionTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        textAlign = Paint.Align.LEFT
    }
    private val optionIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val cardRect = RectF()
    private val iconRect = RectF()
    private val strokeRect = RectF()
    private val optionRect = RectF()
    private val lockBodyRect = RectF()
    private val lockShackleRect = RectF()
    private val clipPath = Path()

    init {
        isFocusable = true
        isClickable = true
        defaultFocusHighlightEnabled = false
        loadCandidateApps()
    }

    private var isRightTrigger = false

    fun configure(
        settings: AppSettings,
        anchorX: Float,
        anchorY: Float,
        panelSide: PanelSide? = null,
    ) {
        this.appSettings = settings
        this.carouselSettings = settings.appCarouselSwitcher
        this.listSource = carouselSettings.listSource
        this.lockedPackages = runCatching {
            TaskSwitcherLockStore.lockedPackages(context)
        }.getOrDefault(emptySet())
        this.isLoading = false
        this.initialTouchX = anchorX
        this.initialTouchY = anchorY
        this.currentTouchX = anchorX
        this.currentTouchY = anchorY
        this.isCancelled = false
        this.isDownCancelled = false
        this.isUpOvershootCancelled = false
        this.selectedVerticalAction = CarouselVerticalAction.NONE
        this.upDistForOptions = 0f
        val screenW = resources.displayMetrics.widthPixels.toFloat()
        this.isRightTrigger = when (panelSide) {
            PanelSide.LEFT -> false
            PanelSide.RIGHT -> true
            else -> anchorX > screenW / 2f
        }
        alpha = 1.0f
        loadCandidateApps()
        // 默认预选上一应用（index 1）或当前应用（index 0）
        selectedIndex = if (items.size > 2) 1 else 0
        lastHapticIndex = selectedIndex
        targetScrollOffset = computeScrollOffsetForIndex(selectedIndex)
        scrollOffset = targetScrollOffset
        invalidate()
    }

    private fun createCloseAllBitmap(sizePx: Int): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = sizePx * 0.12f
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val pad = sizePx * 0.28f
        canvas.drawLine(pad, pad, sizePx - pad, sizePx - pad, paint)
        canvas.drawLine(sizePx - pad, pad, pad, sizePx - pad, paint)
        return bitmap
    }

    private fun loadCandidateApps() {
        if (listSource == AppCarouselListSource.BACKGROUND_TASKS) {
            // 后台任务模式：只认真实任务，不拿 UsageStats / 已安装应用凑数。
            // 先铺一屏缓存，异步任务回来后再原地重建，避免首帧只有「全部关闭」。
            basePackages = emptyList()
            recentTaskEntries = cachedRecentTaskEntries()
            rebuildItems()
            refreshRecentTasksAsync()
            return
        }
        val pm = context.packageManager
        val recentPackages = LinkedHashSet<String>()

        // 1. 优先通过 UsageStatsManager 查询最近使用的应用（最多 8 个）
        if (PermissionHelper.hasUsageAccess(context)) {
            val usageStatsManager = context.getSystemService(UsageStatsManager::class.java)
            if (usageStatsManager != null) {
                val end = System.currentTimeMillis()
                val start = end - 1000L * 60 * 60 * 24 * 7
                val stats = runCatching {
                    usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end)
                }.getOrNull()
                if (!stats.isNullOrEmpty()) {
                    stats.asSequence()
                        .filter { it.lastTimeUsed > 0 }
                        .sortedByDescending { it.lastTimeUsed }
                        .map { it.packageName }
                        .distinct()
                        .filter { pm.getLaunchIntentForPackage(it) != null }
                        .take(MAX_ITEMS)
                        .forEach { recentPackages.add(it) }
                }
            }
        }

        // 2. 尝试从最近任务中补充（任务条目带 taskId/userId 的同步版本在回调里合并）
        if (recentPackages.size < MAX_ITEMS) {
            val taskRefs = com.slideindex.app.overlay.panels.PanelRuntimeHooks.recentTaskIdentifiers?.invoke().orEmpty()
            for (ref in taskRefs) {
                val pkg = ref.substringBefore('/').trim()
                if (pkg.isNotEmpty() && pm.getLaunchIntentForPackage(pkg) != null) {
                    recentPackages.add(pkg)
                    if (recentPackages.size >= MAX_ITEMS) break
                }
            }
        }

        // 3. 回退至常用/已安装可启动应用补充至 8 个
        if (recentPackages.size < MAX_ITEMS) {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
            for (info in resolveInfos) {
                val pkg = info.activityInfo.packageName
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    recentPackages.add(pkg)
                    if (recentPackages.size >= MAX_ITEMS) break
                }
            }
        }

        basePackages = recentPackages.take(MAX_ITEMS)
        recentTaskEntries = emptyList()
        rebuildItems()
        refreshRecentTasksAsync()
    }

    /** 已有缓存的任务条目：后台任务模式先同步铺一屏，避免首帧空白。 */
    private fun cachedRecentTaskEntries(): List<RecentAppEntry> =
        runCatching {
            com.slideindex.app.overlay.panels.PanelRuntimeHooks.cachedRecentTasks?.invoke()
        }.getOrNull().orEmpty()

    /**
     * 异步取任务级条目：任务条目带 taskId/userId，才能把「微信分身」和主微信分开。
     * UsageStats 只有包名，只适合做补充；任务回来之前先显示包名列表，回来后原地重建。
     */
    private fun refreshRecentTasksAsync() {
        val repo = com.slideindex.app.overlay.panels.PanelRuntimeHooks.appRepository?.invoke(context)
            ?: run {
                isLoading = false
                return
            }
        val refresh = com.slideindex.app.overlay.panels.PanelRuntimeHooks.refreshRecentTasks
            ?: run {
                isLoading = false
                return
            }
        val generation = ++loadGeneration
        isLoading = true
        invalidate()
        refresh(repo) { entries ->
            if (generation != loadGeneration) return@refresh
            recentTaskEntries = entries
            isLoading = false
            rebuildItems()
            invalidate()
        }
    }

    private fun rebuildItems() {
        val excluded = appSettings?.previousAppExcludedPackages.orEmpty()
        val loaded = mutableListOf<AppCarouselItem>()
        val seen = mutableSetOf<String>()

        // 任务条目优先：同一包的主实例与分身会以不同 taskId/userId 各占一张卡。
        for (entry in recentTaskEntries) {
            if (loaded.size >= MAX_ITEMS) break
            val pkg = entry.app.packageName
            if (pkg.isBlank() || pkg in excluded) continue
            val key = if (entry.taskId > 0) {
                "task:${entry.taskId}"
            } else {
                "pkg:$pkg:${entry.userId}"
            }
            if (!seen.add(key)) continue
            val item = buildCarouselItem(
                packageName = pkg,
                label = entry.app.label,
                isClone = entry.isClone,
                taskId = entry.taskId,
                rawIdentifier = entry.rawIdentifier,
                topComponent = entry.topComponent,
                userId = entry.userId,
            ) ?: continue
            loaded.add(item)
        }

        // UsageStats / 已安装应用补充主实例；已出现主实例的包不重复。
        for (pkg in basePackages) {
            if (loaded.size >= MAX_ITEMS) break
            if (pkg in excluded) continue
            if (loaded.any { it.packageName == pkg && !it.isClone }) continue
            val item = buildCarouselItem(packageName = pkg) ?: continue
            if (!seen.add("pkg:$pkg:0")) continue
            loaded.add(item)
        }

        // 末尾追加 ×（关闭所有应用）卡片。
        // 一张应用卡都没有时不加：否则空态会剩一张孤零零的「全部关闭」，看着像正常的列表。
        if (loaded.isNotEmpty()) {
            val closeAllIconSizePx = (48f * density).roundToInt().coerceAtLeast(32)
            val closeAllBitmap = createCloseAllBitmap(closeAllIconSizePx)
            val closeAllColors = AppCarouselCardColors(
                baseCardColor = 0x33E53935.toInt(),
                highlightCardColor = 0xDDE53935.toInt(),
                strokeColor = 0xFFFF5252.toInt(),
                titleTextColor = Color.WHITE,
            )
            loaded.add(
                AppCarouselItem(
                    packageName = "action.close_all",
                    label = context.getString(R.string.app_carousel_close_all),
                    iconBitmap = closeAllBitmap,
                    cardColors = closeAllColors,
                    isCloseAll = true,
                )
            )
        }

        items.clear()
        items.addAll(loaded)
        if (selectedIndex !in items.indices) {
            selectedIndex = if (items.size > 2) 1 else 0
            lastHapticIndex = selectedIndex
            targetScrollOffset = computeScrollOffsetForIndex(selectedIndex)
            scrollOffset = targetScrollOffset
        }
    }

    private fun buildCarouselItem(
        packageName: String,
        label: String = "",
        isClone: Boolean = false,
        taskId: Int = 0,
        rawIdentifier: String = packageName,
        topComponent: String = "",
        userId: Int = 0,
    ): AppCarouselItem? {
        if (packageName.isBlank()) return null
        val pm = context.packageManager
        val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull() ?: return null
        val resolvedLabel = label.ifBlank { pm.getApplicationLabel(appInfo).toString() }
        val iconDrawable: Drawable = try {
            pm.getApplicationIcon(appInfo)
        } catch (_: Exception) {
            pm.defaultActivityIcon
        }
        val iconSizePx = (48f * density).roundToInt().coerceAtLeast(32)
        val bitmap = com.slideindex.app.overlay.panels.PanelRuntimeHooks.iconOverrideBitmap?.invoke(context, packageName, iconSizePx)
            ?: try {
                iconDrawable.toBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
            } catch (_: Exception) {
                createBitmap(iconSizePx, iconSizePx).apply {
                    eraseColor(Color.GRAY)
                }
            }
        val colors = AppCarouselPaletteResolver.resolveCardColors(packageName, bitmap)
        return AppCarouselItem(
            packageName = packageName,
            label = resolvedLabel,
            iconBitmap = bitmap,
            cardColors = colors,
            isCloseAll = false,
            taskId = taskId,
            rawIdentifier = rawIdentifier,
            topComponent = topComponent,
            userId = userId.coerceAtLeast(0),
            isClone = isClone,
        )
    }

    private companion object {
        const val MAX_ITEMS = 8
    }

    fun onExternalMove(rawX: Float, rawY: Float) {
        currentTouchX = rawX
        currentTouchY = rawY

        // 原样式：上滑=操作菜单、下滑=取消。纵向卡片样式把这两个方向让给选卡，
        // 操作菜单改到左滑、取消改到右滑，避免与原“上滑分屏/小窗/关闭”抢方向。
        val verticalStyle = carouselSettings.verticalStyle
        val upDist = if (verticalStyle) initialTouchX - rawX else initialTouchY - rawY
        upDistForOptions = upDist.coerceAtLeast(0f)
        val downDist = if (verticalStyle) rawX - initialTouchX else rawY - initialTouchY

        val downThreshold = (carouselSettings.cancelDistanceDownPx(density) * 0.75f)
            .coerceIn(60f * density, 110f * density)

        // 1. 向下滑动取消判定
        val shouldDownCancel = downDist > downThreshold

        // 2. 向上各档位区间与超出取消判定
        // 基准距离用设置里的「上滑显示距离」，三档按钮按固定间距递推，
        // 之前这里写死 20dp，导致上滑一丢丢就弹菜单、而设置里的距离完全没生效。
        val selectedItem = items.getOrNull(selectedIndex)
        val d1 = carouselSettings.cancelDistanceUpPx(density)
        val d2 = d1 + 45f * density
        val d3 = d1 + 90f * density
        val dCancel = d1 + 145f * density

        val (newAction, shouldUpCancel) = if (!shouldDownCancel && selectedItem != null) {
            if (!selectedItem.isCloseAll) {
                when {
                    upDist >= dCancel -> CarouselVerticalAction.NONE to true
                    upDist >= d3 -> CarouselVerticalAction.CLOSE_APP to false
                    upDist >= d2 -> CarouselVerticalAction.FLOATING to false
                    upDist >= d1 -> CarouselVerticalAction.SPLIT_SCREEN to false
                    else -> CarouselVerticalAction.NONE to false
                }
            } else {
                // 针对 Close All 项，超出一定高度也允许向上甩出取消
                if (upDist >= 110f * density) {
                    CarouselVerticalAction.NONE to true
                } else {
                    CarouselVerticalAction.NONE to false
                }
            }
        } else {
            CarouselVerticalAction.NONE to false
        }

        val shouldCancel = shouldDownCancel || shouldUpCancel
        if (shouldCancel != isCancelled) {
            isCancelled = shouldCancel
            isDownCancelled = shouldDownCancel
            isUpOvershootCancelled = shouldUpCancel
            animate().alpha(if (isCancelled) 0.35f else 1.0f).setDuration(120L).start()
            if (isCancelled) {
                appSettings?.let { HapticHelper.appTick(this, it) }
            }
        } else {
            isDownCancelled = shouldDownCancel
            isUpOvershootCancelled = shouldUpCancel
        }

        if (newAction != selectedVerticalAction) {
            selectedVerticalAction = newAction
            appSettings?.let { HapticHelper.appTick(this, it) }
        }

        // 3. 主方向滑动切换应用（方向锁定）：
        // 上滑到「显示距离」的一半才锁横向，避免手指稍微一抬就滑不动。
        val verticalLockDistance = carouselSettings.cancelDistanceUpPx(density) * 0.5f
        val isVerticalGestureActive = upDist >= verticalLockDistance || isCancelled
        if (!isVerticalGestureActive && items.isNotEmpty()) {
            val selectionDelta = if (verticalStyle) rawY - initialTouchY else rawX - initialTouchX
            val baseIndex = if (items.size > 2) 1 else 0
            val maxSteps = items.lastIndex - baseIndex
            val deadZone = 0.05f

            // 手指朝"历史应用"方向滑 = forward；反方向滑 = 回退到当前应用
            // 「滑动方向反转」开关只翻转手指方向与进度的对应关系，不影响卡片排列方向。
            val rawForward = if (verticalStyle) {
                // 纵向：手指上滑=浏览更早的应用；slideReversed 同样只反转方向，不反转卡片排列。
                selectionDelta <= 0f
            } else {
                if (!isRightTrigger) selectionDelta <= 0f else selectionDelta >= 0f
            }
            val forward = rawForward != carouselSettings.slideReversed
            // 行程只由「滑动灵敏度」决定，与触发点离边缘多远无关
            // （之前用 initialTouchX - edgeMargin，边缘触发时会被夹到 60dp，灵敏度完全失效）。
            val availableTravel = carouselSettings.slideTravelPx(density)
            val progress = (abs(selectionDelta) / availableTravel).coerceIn(0f, 1f)
            val active = ((progress - deadZone) / (1f - deadZone)).coerceIn(0f, 1f)

            // 跟手：整排位置按手指进度线性插值，拖动期间不做动画，松手才吸附。
            scrollAnimator?.cancel()
            if (forward) {
                val endIndex = (baseIndex + maxSteps).coerceAtMost(items.lastIndex)
                val baseOffset = computeScrollOffsetForIndex(baseIndex)
                val endOffset = computeScrollOffsetForIndex(endIndex)
                scrollOffset = baseOffset + (endOffset - baseOffset) * active
                val newIndex = if (maxSteps <= 0) {
                    baseIndex
                } else {
                    (baseIndex + (active * maxSteps).roundToInt()).coerceIn(0, items.lastIndex)
                }
                if (newIndex != selectedIndex) {
                    selectedIndex = newIndex
                    if (selectedIndex != lastHapticIndex) {
                        lastHapticIndex = selectedIndex
                        appSettings?.let { HapticHelper.appTick(this, it) }
                    }
                }
            } else {
                val baseOffset = computeScrollOffsetForIndex(baseIndex)
                val firstOffset = computeScrollOffsetForIndex(0)
                scrollOffset = baseOffset + (firstOffset - baseOffset) * active
                val newIndex = if (progress > 0.08f) 0 else baseIndex
                if (newIndex != selectedIndex) {
                    selectedIndex = newIndex
                    if (selectedIndex != lastHapticIndex) {
                        lastHapticIndex = selectedIndex
                        appSettings?.let { HapticHelper.appTick(this, it) }
                    }
                }
            }
        }
        invalidate()
    }

    fun onExternalUp(rawX: Float, rawY: Float, cancelled: Boolean) {
        if (cancelled || isCancelled) {
            onDismissRequest()
            return
        }
        val target = items.getOrNull(selectedIndex)
        if (target == null) {
            onDismissRequest()
            return
        }

        // 1. 点击末尾 × 执行全部关闭
        if (target.isCloseAll) {
            appSettings?.let { HapticHelper.confirmLaunch(this, it) }
            executeCloseAll()
            onDismissRequest()
            return
        }

        // 2. 执行对应操作
        appSettings?.let { HapticHelper.confirmLaunch(this, it) }
        when (selectedVerticalAction) {
            CarouselVerticalAction.NONE -> {
                launchItem(target)
            }
            CarouselVerticalAction.SPLIT_SCREEN -> {
                executeSplitScreen(target)
            }
            CarouselVerticalAction.FLOATING -> {
                executeFloating(target.packageName)
            }
            CarouselVerticalAction.CLOSE_APP -> {
                executeCloseApp(target)
            }
        }
        onDismissRequest()
    }

    fun onExternalCancel() {
        onDismissRequest()
    }

    /**
     * 「关闭」胶囊实际生效的模式。
     *
     * 最近任务模式的卡片可能只是使用记录、没有真实任务，划掉无从谈起，因此固定为仅强停；
     * 三个选项只在后台任务模式暴露（设置页也按同一条件隐藏下拉）。
     */
    private fun effectiveCloseMode(): TaskSwitcherCloseMode =
        AppCarouselClosePlan.effectiveMode(listSource, carouselSettings.closeMode)

    private fun executeCloseAll() {
        val targets = items.asSequence()
            .filterNot { it.isCloseAll }
            .filterNot { it.packageName in lockedPackages }
            .map { AppCarouselCloseTarget(it.packageName, it.taskId) }
            .toList()
        if (targets.isEmpty()) return
        closeHost?.close(targets, effectiveCloseMode())
    }

    private fun executeCloseApp(item: AppCarouselItem) {
        // 锁定的任务和任务切换器一样不允许结束。
        if (item.packageName in lockedPackages) return
        closeHost?.close(
            listOf(AppCarouselCloseTarget(item.packageName, item.taskId)),
            effectiveCloseMode(),
        )
    }

    private fun executeFloating(packageName: String) {
        val effective = appSettings ?: AppSettings()
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.launchFreeWindow?.invoke(context, packageName, effective, onDismissRequest)
    }

    private fun executeSplitScreen(item: AppCarouselItem) {
        val service = com.slideindex.app.overlay.panels.PanelRuntimeHooks.accessibilityService?.invoke()
        if (service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val ok = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            if (ok) {
                postDelayed({
                    launchItem(item)
                }, 350L)
                return
            }
        }
        launchItem(item)
    }

    private fun smoothScrollToIndex(index: Int) {
        targetScrollOffset = computeScrollOffsetForIndex(index)
        scrollAnimator?.cancel()
        scrollAnimator = ValueAnimator.ofFloat(scrollOffset, targetScrollOffset).apply {
            duration = 160L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                scrollOffset = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun computeScrollOffsetForIndex(index: Int): Float {
        val itemStep = cardBaseHeight + cardSpacing
        if (carouselSettings.verticalStyle) {
            // 纵排：主坐标轴是 Y，让 index 的卡片中心落在屏幕中心。
            return height / 2f - index * itemStep - cardBaseHeight / 2f
        }
        val centerX = width / 2f
        val itemStepH = cardBaseWidth + cardSpacing
        return if (!isRightTrigger) {
            centerX + index * itemStepH - cardBaseWidth / 2f
        } else {
            centerX - index * itemStepH - cardBaseWidth / 2f
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        targetScrollOffset = computeScrollOffsetForIndex(selectedIndex)
        scrollOffset = targetScrollOffset
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgDimPaint)

        if (items.isEmpty()) {
            drawEmptyHint(canvas)
            return
        }

        val centerY = height / 2f
        val itemStep = cardBaseWidth + cardSpacing
        val itemStepVertical = cardBaseHeight + cardSpacing
        val verticalStyle = carouselSettings.verticalStyle

        var selectedCenterX = 0f
        var selectedCenterY = 0f
        var selectedLeftX = 0f
        var selectedRightX = 0f
        var selectedTopY = 0f
        var hasSelectedItem = false
        var selectedIsCloseAll = false

        for (i in items.indices) {
            val item = items[i]
            val itemCenterX: Float
            val itemCenterY: Float
            if (verticalStyle) {
                itemCenterX = width / 2f
                itemCenterY = scrollOffset + i * itemStepVertical + cardBaseHeight / 2f
                if (itemCenterY < -cardBaseHeight || itemCenterY > height + cardBaseHeight) continue
            } else {
                itemCenterX = if (!isRightTrigger) {
                    scrollOffset - i * itemStep + cardBaseWidth / 2f
                } else {
                    scrollOffset + i * itemStep + cardBaseWidth / 2f
                }
                itemCenterY = centerY
                if (itemCenterX < -cardBaseWidth || itemCenterX > width + cardBaseWidth) continue
            }

            val isSelected = i == selectedIndex && !isCancelled
            // 缩放按“距屏幕中心的距离”连续变化（0.62~1.0），对齐悬浮菜单的滑动切换观感：
            // 拖动时整排跟着手指走，靠近中心逐渐放大，而不是选中/未选中二值跳变。
            val distanceRatio = if (verticalStyle) {
                (1f - abs(centerY - itemCenterY) / height).coerceIn(0f, 1f)
            } else {
                (1f - abs(width / 2f - itemCenterX) / width).coerceIn(0f, 1f)
            }
            val distanceScale = 0.62f + 0.38f * distanceRatio
            val scale = if (isSelected) distanceScale * 1.22f else distanceScale
            val cardW = cardBaseWidth * scale
            val cardH = cardBaseHeight * scale
            val left = itemCenterX - cardW / 2f
            val top = itemCenterY - cardH / 2f
            val right = left + cardW
            val bottom = top + cardH

            if (isSelected) {
                selectedCenterX = itemCenterX
                selectedCenterY = itemCenterY
                selectedLeftX = left
                selectedRightX = right
                selectedTopY = top
                hasSelectedItem = true
                selectedIsCloseAll = item.isCloseAll
            }

            cardRect.set(left, top, right, bottom)
            val currentCorner = cornerRadius * scale

            // 卡片底色
            cardPlatePaint.color = if (isSelected) item.cardColors.highlightCardColor else item.cardColors.baseCardColor
            canvas.drawRoundRect(cardRect, currentCorner, currentCorner, cardPlatePaint)

            // 图标居中裁剪
            clipPath.reset()
            clipPath.addRoundRect(cardRect, currentCorner, currentCorner, Path.Direction.CW)
            val clipSaveCount = canvas.save()
            canvas.clipPath(clipPath)
            val iconPad = 13f * density * scale
            val iconSize = (minOf(cardW, cardH) - 2 * iconPad).coerceAtLeast(16f * density)
            val iconLeft = left + (cardW - iconSize) / 2f
            val iconTop = top + (cardH - iconSize) / 2f
            iconRect.set(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
            canvas.drawBitmap(item.iconBitmap, null, iconRect, iconPaint)
            canvas.restoreToCount(clipSaveCount)

            if (item.isClone) {
                CloneBadge.draw(
                    canvas,
                    iconRect.centerX(),
                    iconRect.centerY(),
                    iconSize,
                    circular = false,
                )
            }

            // 锁定的任务和任务切换器一致：右上角画锁，关闭时跳过。
            if (item.taskId > 0 && item.packageName in lockedPackages) {
                drawLockBadge(canvas, left, top, cardW, scale)
            }

            // 高亮外描边
            if (isSelected) {
                cardStrokePaint.color = item.cardColors.strokeColor
                cardStrokePaint.strokeWidth = 2.5f * density
                val strokePad = 1.5f * density
                strokeRect.set(left - strokePad, top - strokePad, right + strokePad, bottom + strokePad)
                canvas.drawRoundRect(strokeRect, currentCorner + strokePad, currentCorner + strokePad, cardStrokePaint)
            } else {
                cardStrokePaint.color = 0x22FFFFFF.toInt()
                cardStrokePaint.strokeWidth = 1f * density
                canvas.drawRoundRect(cardRect, currentCorner, currentCorner, cardStrokePaint)
            }

            // 绘制选中的应用名称
            if (isSelected) {
                val labelY = bottom + 26f * density
                canvas.drawText(item.label, itemCenterX, labelY, textPaint)
            }
        }

        // 绘制操作选项（Close, Floating, Split screen）
        // 横排：上方渐显并上浮；纵排：随左滑在选中卡片左侧渐显并向左展开，右侧显示取消提示。
        val optionsShowDistance = carouselSettings.cancelDistanceUpPx(density)
        val optionsAppear = (upDistForOptions / optionsShowDistance).coerceIn(0f, 1f)
        if (hasSelectedItem && !isDownCancelled && optionsAppear > 0.01f) {
            val layer = canvas.saveLayerAlpha(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                (optionsAppear * 255f).roundToInt(),
            )
            if (verticalStyle) {
                canvas.translate((1f - optionsAppear) * 16f * density, 0f)
                val pillHNormal = 32f * density
                val pillHSelected = 36f * density
                val spacingNext = 10f * density
                val sideMenuCenterX = (selectedLeftX - 78f * density).coerceAtLeast(64f * density)
                if (!selectedIsCloseAll) {
                    val hSplit = if (selectedVerticalAction == CarouselVerticalAction.SPLIT_SCREEN) pillHSelected else pillHNormal
                    val hFloat = if (selectedVerticalAction == CarouselVerticalAction.FLOATING) pillHSelected else pillHNormal
                    val hClose = if (selectedVerticalAction == CarouselVerticalAction.CLOSE_APP) pillHSelected else pillHNormal
                    val totalH = hSplit + spacingNext + hFloat + spacingNext + hClose
                    val firstBottom = selectedCenterY - totalH / 2f + hClose

                    drawOptionPill(
                        canvas = canvas,
                        centerX = sideMenuCenterX,
                        bottomY = firstBottom,
                        label = context.getString(R.string.app_carousel_action_close),
                        action = CarouselVerticalAction.CLOSE_APP,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.CLOSE_APP,
                        isDimmed = isUpOvershootCancelled,
                    )
                    val secondBottom = firstBottom + spacingNext + hFloat
                    drawOptionPill(
                        canvas = canvas,
                        centerX = sideMenuCenterX,
                        bottomY = secondBottom,
                        label = context.getString(R.string.app_carousel_action_floating),
                        action = CarouselVerticalAction.FLOATING,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.FLOATING,
                        isDimmed = isUpOvershootCancelled,
                    )
                    val thirdBottom = secondBottom + spacingNext + hSplit
                    drawOptionPill(
                        canvas = canvas,
                        centerX = sideMenuCenterX,
                        bottomY = thirdBottom,
                        label = context.getString(R.string.app_carousel_action_split_screen),
                        action = CarouselVerticalAction.SPLIT_SCREEN,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.SPLIT_SCREEN,
                        isDimmed = isUpOvershootCancelled,
                    )
                    if (isUpOvershootCancelled) {
                        val cancelX = (selectedRightX + 68f * density).coerceAtMost(width - 56f * density)
                        canvas.drawText(
                            context.getString(R.string.app_carousel_cancel_overshoot_hint),
                            cancelX,
                            selectedCenterY,
                            hintPaint,
                        )
                    }
                } else {
                    val hintText = if (isUpOvershootCancelled) {
                        context.getString(R.string.app_carousel_cancel_overshoot_hint)
                    } else {
                        context.getString(R.string.app_carousel_close_all_hint)
                    }
                    canvas.drawText(hintText, sideMenuCenterX, selectedCenterY, hintPaint)
                }
            } else {
                canvas.translate(0f, (1f - optionsAppear) * 12f * density)
                if (!selectedIsCloseAll) {
                    val spacing1 = 16f * density
                    val spacingNext = 8f * density
                    val pillHNormal = 32f * density
                    val pillHSelected = 36f * density

                    // 最下：Split screen
                    val bottom1 = selectedTopY - spacing1
                    drawOptionPill(
                        canvas = canvas,
                        centerX = selectedCenterX,
                        bottomY = bottom1,
                        label = context.getString(R.string.app_carousel_action_split_screen),
                        action = CarouselVerticalAction.SPLIT_SCREEN,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.SPLIT_SCREEN,
                        isDimmed = isUpOvershootCancelled,
                    )

                    // 中间：Floating
                    val h1 = if (selectedVerticalAction == CarouselVerticalAction.SPLIT_SCREEN) pillHSelected else pillHNormal
                    val bottom2 = bottom1 - h1 - spacingNext
                    drawOptionPill(
                        canvas = canvas,
                        centerX = selectedCenterX,
                        bottomY = bottom2,
                        label = context.getString(R.string.app_carousel_action_floating),
                        action = CarouselVerticalAction.FLOATING,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.FLOATING,
                        isDimmed = isUpOvershootCancelled,
                    )

                    // 最上：Close
                    val h2 = if (selectedVerticalAction == CarouselVerticalAction.FLOATING) pillHSelected else pillHNormal
                    val bottom3 = bottom2 - h2 - spacingNext
                    drawOptionPill(
                        canvas = canvas,
                        centerX = selectedCenterX,
                        bottomY = bottom3,
                        label = context.getString(R.string.app_carousel_action_close),
                        action = CarouselVerticalAction.CLOSE_APP,
                        isSelected = selectedVerticalAction == CarouselVerticalAction.CLOSE_APP,
                        isDimmed = isUpOvershootCancelled,
                    )

                    // 如果向上滑出超过 Close 项进入取消：在最上方显示“松手取消”
                    if (isUpOvershootCancelled) {
                        val cancelY = bottom3 - pillHNormal - 16f * density
                        canvas.drawText(context.getString(R.string.app_carousel_cancel_overshoot_hint), width / 2f, cancelY, hintPaint)
                    }
                } else {
                    // 选中 Close All 时的上方提示
                    val hintY = selectedTopY - 24f * density
                    val hintText = if (isUpOvershootCancelled) {
                        context.getString(R.string.app_carousel_cancel_overshoot_hint)
                    } else {
                        context.getString(R.string.app_carousel_close_all_hint)
                    }
                    canvas.drawText(hintText, width / 2f, hintY, hintPaint)
                }
            }
            canvas.restoreToCount(layer)
        }

        // 取消提示：纵排在右侧展开，横排在下方显示
        if (isDownCancelled) {
            if (verticalStyle) {
                val cancelX = if (hasSelectedItem) {
                    (selectedRightX + 68f * density).coerceAtMost(width - 56f * density)
                } else {
                    width * 0.78f
                }
                val cancelY = if (hasSelectedItem) selectedCenterY else centerY
                canvas.drawText(context.getString(R.string.app_carousel_cancel_down_hint), cancelX, cancelY, hintPaint)
            } else {
                val hintY = centerY + cardBaseHeight * 0.9f
                canvas.drawText(context.getString(R.string.app_carousel_cancel_down_hint), width / 2f, hintY, hintPaint)
            }
        }
    }

    /** 后台任务模式的空态：区分没权限、加载中、确实没任务。最近任务模式有回退来源，不会走到这。 */
    private fun drawEmptyHint(canvas: Canvas) {
        if (listSource != AppCarouselListSource.BACKGROUND_TASKS) return
        val text = when {
            !privilegedAccess -> context.getString(R.string.app_carousel_hint_no_privilege)
            isLoading -> context.getString(R.string.app_carousel_hint_loading)
            else -> context.getString(R.string.app_carousel_hint_empty_tasks)
        }
        val baseline = height / 2f - (hintPaint.descent() + hintPaint.ascent()) / 2f
        canvas.drawText(text, width / 2f, baseline, hintPaint)
    }

    /** 卡片右上角的锁角标（锁定任务）。 */
    private fun drawLockBadge(canvas: Canvas, cardLeft: Float, cardTop: Float, cardWidth: Float, scale: Float) {
        val badge = 20f * density * scale
        val cx = cardLeft + cardWidth - badge * 0.55f
        val cy = cardTop + badge * 0.55f
        lockPlatePaint.color = 0x99000000.toInt()
        canvas.drawCircle(cx, cy, badge * 0.5f, lockPlatePaint)

        val bodyW = badge * 0.34f
        val bodyH = badge * 0.26f
        val bodyTop = cy - bodyH * 0.05f
        lockBodyRect.set(cx - bodyW / 2f, bodyTop, cx + bodyW / 2f, bodyTop + bodyH)
        canvas.drawRoundRect(lockBodyRect, bodyH * 0.3f, bodyH * 0.3f, lockGlyphPaint)

        lockStrokePaint.strokeWidth = badge * 0.09f
        lockShackleRect.set(
            cx - bodyW * 0.42f,
            bodyTop - bodyH * 0.85f,
            cx + bodyW * 0.42f,
            bodyTop + bodyH * 0.15f,
        )
        canvas.drawArc(lockShackleRect, 180f, 180f, false, lockStrokePaint)
    }

    private fun drawOptionPill(
        canvas: Canvas,
        centerX: Float,
        bottomY: Float,
        label: String,
        action: CarouselVerticalAction,
        isSelected: Boolean,
        isDimmed: Boolean = false,
    ) {
        val pillW = (if (isSelected) 140f else 130f) * density
        val pillH = (if (isSelected) 36f else 32f) * density
        val pillCorner = pillH / 2f
        val halfW = pillW / 2f

        val left = (centerX - halfW).coerceIn(12f * density, width - 12f * density - pillW)
        val right = left + pillW
        val top = bottomY - pillH
        val bottom = bottomY
        optionRect.set(left, top, right, bottom)

        // 背景
        optionPlatePaint.color = if (isDimmed) {
            0x44212121.toInt()
        } else if (isSelected) {
            when (action) {
                CarouselVerticalAction.SPLIT_SCREEN -> 0xEE00897B.toInt()
                CarouselVerticalAction.FLOATING -> 0xEE3949AB.toInt()
                CarouselVerticalAction.CLOSE_APP -> 0xEEE53935.toInt()
                else -> 0xCC333333.toInt()
            }
        } else {
            0x99212121.toInt()
        }
        canvas.drawRoundRect(optionRect, pillCorner, pillCorner, optionPlatePaint)

        // 描边
        if (isDimmed) {
            optionStrokePaint.color = 0x18FFFFFF.toInt()
            optionStrokePaint.strokeWidth = 1f * density
        } else if (isSelected) {
            optionStrokePaint.color = Color.WHITE
            optionStrokePaint.strokeWidth = 2f * density
        } else {
            optionStrokePaint.color = 0x33FFFFFF.toInt()
            optionStrokePaint.strokeWidth = 1f * density
        }
        canvas.drawRoundRect(optionRect, pillCorner, pillCorner, optionStrokePaint)

        // 图标
        val iconSize = 14f * density
        val iconLeft = left + 14f * density
        val iconCenterY = (top + bottom) / 2f
        val iconTop = iconCenterY - iconSize / 2f
        val iconBottom = iconCenterY + iconSize / 2f
        val iconRight = iconLeft + iconSize

        optionIconPaint.color = when {
            isDimmed -> 0x55FFFFFF.toInt()
            isSelected -> Color.WHITE
            else -> 0xCCFFFFFF.toInt()
        }
        when (action) {
            CarouselVerticalAction.SPLIT_SCREEN -> {
                val gap = 2f * density
                val halfH = (iconSize - gap) / 2f
                canvas.drawRect(iconLeft, iconTop, iconRight, iconTop + halfH, optionIconPaint)
                canvas.drawRect(iconLeft, iconTop + halfH + gap, iconRight, iconBottom, optionIconPaint)
            }
            CarouselVerticalAction.FLOATING -> {
                canvas.drawRect(iconLeft, iconTop, iconRight - 3f * density, iconBottom - 3f * density, optionIconPaint)
                val subLeft = iconLeft + 4f * density
                val subTop = iconTop + 4f * density
                canvas.drawRect(subLeft, subTop, iconRight, iconBottom, optionIconPaint)
            }
            CarouselVerticalAction.CLOSE_APP -> {
                val pad = 1.5f * density
                canvas.drawLine(iconLeft + pad, iconTop + pad, iconRight - pad, iconBottom - pad, optionIconPaint)
                canvas.drawLine(iconRight - pad, iconTop + pad, iconLeft + pad, iconBottom - pad, optionIconPaint)
            }
            else -> Unit
        }

        // 文字
        optionTextPaint.color = when {
            isDimmed -> 0x55FFFFFF.toInt()
            isSelected -> Color.WHITE
            else -> 0xCCFFFFFF.toInt()
        }
        optionTextPaint.isFakeBoldText = isSelected && !isDimmed
        val textX = iconRight + 10f * density
        val textY = iconCenterY - (optionTextPaint.descent() + optionTextPaint.ascent()) / 2f
        canvas.drawText(label, textX, textY, optionTextPaint)
    }

    private fun launchItem(item: AppCarouselItem) {
        // 主实例与分身都走统一动作执行器：分身要带 cloneUserId；主实例全屏会由执行器接到
        // 与分身相同的启动链（shell / 前台跳板），避免浮层直接 startActivity 被系统弹确认。
        val runner = com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionRunner
        val settings = appSettings
        if (runner != null && settings != null) {
            runner.run(
                GestureAction.LaunchApp(item.packageName, cloneUserId = item.userId),
                settings,
                false,
                null,
                null,
                null,
            )
            return
        }
        launchPackage(item.packageName)
    }

    private fun launchPackage(packageName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        if (launchIntent != null) {
            runCatching { context.startActivity(launchIntent) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                onExternalMove(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                onExternalMove(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                onExternalUp(event.rawX, event.rawY, false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                onExternalCancel()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

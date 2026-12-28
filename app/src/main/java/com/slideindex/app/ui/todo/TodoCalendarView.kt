package com.slideindex.app.ui.todo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.nlf.calendar.Solar
import com.nlf.calendar.util.HolidayUtil
import com.slideindex.app.R
import com.slideindex.app.todo.TodoHolidayStore
import com.slideindex.app.todo.TodoItem
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.*
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun pageDate(anchor: LocalDate, offset: Long, weekly: Boolean, preferredDay: Int): LocalDate {
    if (weekly) return anchor.plusWeeks(offset)
    val target = YearMonth.from(anchor).plusMonths(offset)
    return target.atDay(preferredDay.coerceAtMost(target.lengthOfMonth()))
}

internal fun monthRows(date: LocalDate): Int =
    (date.withDayOfMonth(1).dayOfWeek.value - 1 + date.lengthOfMonth() + 6) / 7

private fun LocalDate.monday() = minusDays(dayOfWeek.value - 1L)

internal data class Almanac(val text: String, val festival: Boolean, val work: Boolean?)

internal fun almanac(date: LocalDate): Almanac {
    val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
    val lunar = solar.lunar
    val festival = lunar.festivals.firstOrNull() ?: solar.festivals.firstOrNull() ?: lunar.jieQi.takeIf { it.isNotBlank() }
    val work = if (TodoHolidayStore.isYearCovered(date.year)) {
        TodoHolidayStore.isWorkOverride(date)
    } else {
        HolidayUtil.getHoliday(date.year, date.monthValue, date.dayOfMonth)?.isWork
    }
    return Almanac(
        festival ?: if (lunar.day == 1) lunar.monthInChinese + "月" else lunar.dayInChinese, // i18n-ignore
        festival != null, work,
    )
}

private val weekdays = listOf(R.string.todo_weekday_mon, R.string.todo_weekday_tue, R.string.todo_weekday_wed,
    R.string.todo_weekday_thu, R.string.todo_weekday_fri, R.string.todo_weekday_sat, R.string.todo_weekday_sun)

// Keep the lunar/holiday labels for the process lifetime. Switching to list /
// timeline / quadrant or opening search removes the calendar subtree, and
// recreating a cold cache made the return paint numbers first and lunar text a
// few frames later (and made the first switch feel stalled).
private val sharedAlmanacCaches =
    java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ConcurrentHashMap<LocalDate, Almanac>>()

@Composable
internal fun TodoCalendarScaffold(
    calendar: Boolean,
    searching: Boolean,
    selectedDate: LocalDate,
    today: LocalDate,
    byDate: Map<LocalDate, List<TodoItem>>,
    showLunar: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    weekMode: Boolean = false,
    onWeekModeChange: (Boolean) -> Unit = {},
    sidebarMode: Boolean = false,
    sidebarBackgroundArgb: Int? = null,
    sidebarBlurActive: Boolean = false,
    listState: LazyListState,
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    floatingActionButton: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val sidebarContainerColor = if (sidebarMode) {
        val base = Color(sidebarBackgroundArgb ?: 0xFFFFFFFF.toInt())
        if (sidebarBlurActive) {
            base.copy(alpha = base.alpha.coerceAtMost(0.72f))
        } else {
            base
        }
    } else {
        null
    }
    if (!calendar) {
        // The transparent editor owns its IME. A second imePadding on the
        // underlying screen would expose the window background below the FAB.
        val ownsKeyboard = searching && LocalWindowInfo.current.isWindowFocused
        SettingsScreenScaffold(
            title = if (sidebarMode) "" else title,
            listState = listState,
            onBack = if (sidebarMode) null else onBack,
            actions = { if (!sidebarMode) actions() },
            modifier = if (ownsKeyboard || sidebarMode) {
                Modifier
            } else {
                Modifier.consumeWindowInsets(WindowInsets.ime)
            },
            floatingActionButton = floatingActionButton,
            bottomBar = bottomBar,
            containerColor = sidebarContainerColor,
            imePaddingEnabled = !sidebarMode,
            hideTopBar = sidebarMode,
            contentTopPadding = if (sidebarMode) 48.dp else 0.dp,
            content = content,
        )
        return
    }
    var yearView by rememberSaveable { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf(false) }
    var year by rememberSaveable { mutableIntStateOf(selectedDate.year) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(if (weekMode) 0 else 1) }
    val setCalendarMode: (Int) -> Unit = { next ->
        mode = next
        onWeekModeChange(next == 0)
    }
    var preferred by rememberSaveable { mutableIntStateOf(selectedDate.dayOfMonth) }
    // Tally-style shared-element time line: one spring progress drives the
    // calendar fade/scale, the detail sheet slide and the flying day number.
    val detailProgress = remember { Animatable(if (detail) 1f else 0f) }
    var detailTitleBounds by remember { mutableStateOf<Rect?>(null) }
    var dayNumberBounds by remember { mutableStateOf<Rect?>(null) }
    var detailOverlayOrigin by remember { mutableStateOf(Offset.Zero) }
    val detailP = detailProgress.value
    LaunchedEffect(detail) {
        // Let the entering/leaving detail tree (and its suffix anchor) be laid out
        // before the timeline starts, like Tally's withFrameNanos gate.
        withFrameNanos { }
        detailProgress.animateTo(
            targetValue = if (detail) 1f else 0f,
            animationSpec = spring(
                dampingRatio = if (detail) 0.90f else 0.92f,
                stiffness = if (detail) 340f else 330f,
            ),
        )
    }
    // The calendar view is re-keyed when switching between week/month. The lunar cache must
    // outlive that subtree so a fling never paints a label-less frame while recomputing.
    val context = LocalContext.current
    val holidayRevision by TodoHolidayStore.revision.collectAsState()
    LaunchedEffect(Unit) {
        TodoHolidayStore.loadIfNeeded(context)
        if (TodoHolidayStore.isStale(context)) {
            TodoHolidayStore.refresh(context, force = false)
        }
    }
    LaunchedEffect(holidayRevision) {
        sharedAlmanacCaches.values.forEach { it.clear() }
    }
    val almanacLanguage = LocalConfiguration.current.locales[0].language
    val almanacCache = remember(almanacLanguage) {
        sharedAlmanacCaches.getOrPut(almanacLanguage) { java.util.concurrent.ConcurrentHashMap() }
    }
    val select: (LocalDate) -> Unit = {
        listState.requestScrollToItem(0)
        onSelectDate(it)
    }
    val jump: (LocalDate) -> Unit = {
        yearView = false
        detail = false
        preferred = it.dayOfMonth
        generation++
        select(it)
    }
    val back: () -> Unit = {
        when {
            yearView -> yearView = false
            detail -> detail = false
            detailProgress.value > 0f -> Unit
            else -> onBack()
        }
    }
    BackHandler(yearView || detail || detailProgress.value > 0f, onBack = back)
    val backdrop = rememberMiuixBlurBackdrop()
    PublishPageBackdrop(backdrop)
    CompositionLocalProvider(
        LocalMiuixScreenBackdrop provides backdrop,
        LocalMiuixPageBackdrop provides (LocalMiuixPageBackdrop.current ?: backdrop),
    ) {
        Scaffold(
            contentWindowInsets = if (sidebarMode) WindowInsets(0, 0, 0, 0)
            else MiuixScaffoldContentWindowInsets,
            containerColor = sidebarContainerColor ?: MiuixTheme.colorScheme.surface,
            topBar = {
                if (!sidebarMode) AdaptiveTopAppBar(
                    title = "", expandable = false, backdrop = backdrop,
                    navigationIcon = { MiuixGlassBackNavigationIcon(back) },
                    actions = {
                        if (!yearView) {
                            // Calendar actions shrink/fade out, detail actions fade in;
                            // all on the same day-detail progress as the content.
                            val calendarAlpha = 1f - smoothstep(0f, 0.48f, detailP)
                            if (calendarAlpha > 0.01f) {
                                Row(
                                    modifier = Modifier.graphicsLayer {
                                        alpha = calendarAlpha
                                        val s = 0.72f + 0.28f * calendarAlpha
                                        scaleX = s
                                        scaleY = s
                                    },
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) { actions() }
                            }
                            val detailAlpha = smoothstep(0.30f, 0.82f, detailP)
                            if (detailAlpha > 0.01f) {
                                Row(Modifier.graphicsLayer {
                                    alpha = detailAlpha
                                    val s = 0.72f + 0.28f * detailAlpha
                                    scaleX = s
                                    scaleY = s
                                }) {
                                    GlassIconButton(onClick = { jump(today) }) {
                                        Text(
                                            stringResource(R.string.todo_picker_today),
                                            color = MiuixTheme.colorScheme.primary,
                                            style = MiuixTheme.textStyles.footnote2,
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            },
            bottomBar = bottomBar,
            floatingActionButton = { if (!yearView) floatingActionButton() },
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .padding(padding)
                .padding(top = if (sidebarMode) 48.dp else 0.dp)
                .clipToBounds()) {
                val yearProgress by animateFloatAsState(if (yearView) 1f else 0f, tween(320), label = "year")
                val origin = TransformOrigin(((selectedDate.monthValue - 1) % 3 + .5f) / 3,
                    ((selectedDate.monthValue - 1) / 3 + .5f) / 4)
                val height = maxHeight
                if (yearProgress < 1f) {
                    Box(Modifier.fillMaxSize()) {
                        if (detailP < 1f) {
                            Column(Modifier.fillMaxSize().graphicsLayer {
                                alpha = 1f - smoothstep(0.06f, 0.70f, detailP)
                            }) {
                                Column(Modifier.fillMaxSize().graphicsLayer {
                                    alpha = 1f - yearProgress
                                    scaleX = 1f - yearProgress * .68f
                                    scaleY = scaleX
                                    transformOrigin = origin
                                }) {
                                    key(mode == 0, generation) {
                                        TodoCalendarView(
                                            selectedDate, today, byDate, showLunar, preferred, mode, height, listState,
                                            cache = almanacCache,
                                            showAgenda = detailP == 0f,
                                            openYear = { year = it.year; yearView = true },
                                            setMode = { setCalendarMode(it) },
                                            select = select, jump = jump,
                                            onDate = { date, numberBounds ->
                                                if (date == selectedDate) {
                                                    dayNumberBounds = numberBounds
                                                    detail = true
                                                } else {
                                                    preferred = date.dayOfMonth
                                                    select(date)
                                                }
                                            },
                                            transitionActive = detail || detailP > 0f,
                                            content = content,
                                        )
                                    }
                                }
                            }
                        }
                        if (detail || detailP > 0f) {
                            Column(Modifier.fillMaxSize()) {
                                DetailDayHeading(
                                    date = selectedDate,
                                    today = today,
                                    detailProgress = detailP,
                                    onDayBounds = { detailTitleBounds = it },
                                    dayAlpha = if (dayNumberBounds == null || detail && detailP >= 1f) 1f else 0f,
                                    festival = if (showLunar) almanacCache[selectedDate]?.takeIf { it.festival }?.text else null,
                                )
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                                        alpha = smoothstep(0.22f, 0.85f, detailP)
                                        translationY = (1f - smoothstep(0f, 1f, detailP)) * 36.dp.toPx()
                                    },
                                    state = listState, content = content,
                                )
                            }
                        }
                        if ((detail || detailP > 0f) && (!detail || detailP < 1f)) {
                            FlyingDayNumber(
                                date = selectedDate,
                                today = today,
                                start = dayNumberBounds,
                                end = detailTitleBounds,
                                origin = detailOverlayOrigin,
                                progress = detailP,
                                onOrigin = { if (detailOverlayOrigin != it) detailOverlayOrigin = it },
                            )
                        }
                    }
                }
                if (yearView || yearProgress > 0f) {
                    Column(Modifier.fillMaxSize().graphicsLayer {
                        alpha = yearProgress
                        scaleX = 1f + (1f - yearProgress) * 1.8f
                        scaleY = scaleX
                        transformOrigin = origin
                    }) {
                        CalendarHeading(stringResource(R.string.todo_calendar_year, year), back) {
                            TodayButton { setCalendarMode(1); jump(today) }
                        }
                        YearGrid(year, today, selectedDate, byDate, { year = it }) {
                            setCalendarMode(1)
                            jump(it.atDay(preferred.coerceAtMost(it.lengthOfMonth())))
                        }
                    }
                }
            }
        }
    }
}

private fun smoothstep(start: Float, end: Float, value: Float): Float {
    if (end <= start) return if (value >= end) 1f else 0f
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
private fun DetailDayHeading(
    date: LocalDate,
    today: LocalDate,
    detailProgress: Float,
    onDayBounds: (Rect) -> Unit,
    dayAlpha: Float,
    festival: String?,
) {
    val colors = MiuixTheme.colorScheme
    val chinese = LocalConfiguration.current.locales[0].language == "zh"
    val crossYear = date.year != today.year
    val headingFontSize = if (crossYear) 24.sp else 30.sp
    val headingLineHeight = if (crossYear) 32.sp else 38.sp
    val title = if (!crossYear) {
        stringResource(R.string.todo_month_label, date.monthValue)
    } else {
        stringResource(R.string.todo_year_month_long, date.year, date.monthValue)
    }
    val reveal = smoothstep(0.45f, 1f, detailProgress)
    val titleAlpha = smoothstep(0.06f, 0.35f, detailProgress)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                fontSize = headingFontSize,
                lineHeight = headingLineHeight,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = titleAlpha },
            )
            if (!chinese) {
                Text(
                    "-",
                    fontSize = headingFontSize,
                    lineHeight = headingLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal
                        translationY = (1f - reveal) * 10.dp.toPx()
                    },
                )
            }
            Text(
                date.dayOfMonth.toString(),
                fontSize = headingFontSize,
                lineHeight = headingLineHeight,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .graphicsLayer { alpha = dayAlpha }
                    .onGloballyPositioned { onDayBounds(it.numberBounds()) },
            )
            if (chinese) {
                Text(
                    "日", // i18n-ignore
                    fontSize = headingFontSize,
                    lineHeight = headingLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal
                        translationY = (1f - reveal) * 10.dp.toPx()
                    },
                )
            }
            if (festival != null) Text(
                festival,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .graphicsLayer {
                        alpha = reveal
                        translationY = (1f - reveal) * 10.dp.toPx()
                    },
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The selected day number flies from its calendar cell into the detail heading.
 * Bounds are window coordinates so the overlay
 * can translate them into its own local coordinate space.
 */
@Composable
private fun FlyingDayNumber(
    date: LocalDate,
    today: LocalDate,
    start: Rect?,
    end: Rect?,
    origin: Offset,
    progress: Float,
    onOrigin: (Offset) -> Unit,
) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { onOrigin(it.positionInWindow()) }) {
        if (start == null || end == null || end.height <= 0f || origin == Offset.Zero) return@Box
        val colors = MiuixTheme.colorScheme
        val startColor = when {
            date == today -> colors.onPrimary
            date.dayOfWeek.value >= 6 -> colors.primary
            else -> colors.onSurface
        }
        val crossYear = date.year != today.year
        val targetFontSize = if (crossYear) 24.sp else 30.sp
        val targetLineHeight = if (crossYear) 32.sp else 38.sp
        val startScale = (start.height / end.height).coerceIn(0.3f, 1f)
        val scale = startScale + (1f - startScale) * progress
        val x = start.left + (end.left - start.left) * progress - origin.x
        val y = start.top + (end.top - start.top) * progress - origin.y
        Text(
            text = date.dayOfMonth.toString(),
            color = lerp(startColor, colors.onSurface, progress),
            fontSize = targetFontSize,
            lineHeight = targetLineHeight,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        )
    }
}

@Composable
private fun CalendarHeading(
    title: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            fontSize = if (compact) 24.sp else 30.sp,
            lineHeight = if (compact) 32.sp else 38.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 4.dp),
        )
        actions()
    }
}

@Composable
private fun TodayButton(onClick: () -> Unit) {
    Text(stringResource(R.string.todo_picker_today), color = MiuixTheme.colorScheme.primary,
        style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(12.dp))
}

@Composable
private fun YearGrid(
    initial: Int, today: LocalDate, selected: LocalDate, byDate: Map<LocalDate, List<TodoItem>>,
    onYear: (Int) -> Unit, onMonth: (YearMonth) -> Unit,
) {
    val first = remember { initial - 500 }
    val pager = rememberPagerState(initialPage = 500) { 1001 }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onYear(first + it) } }
    val colors = MiuixTheme.colorScheme
    HorizontalPager(pager, modifier = Modifier.fillMaxSize()) { page ->
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
            repeat(4) { row ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(3) { col ->
                        val month = YearMonth.of(first + page, row * 3 + col + 1)
                        val focus = month == YearMonth.from(selected)
                        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                            .background(if (focus) colors.primary.copy(alpha = .08f) else Color.Transparent)
                            .clickable { onMonth(month) }.padding(6.dp)) {
                            Text(stringResource(R.string.todo_month_label, month.monthValue),
                                style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.SemiBold,
                                color = if (focus) colors.primary else colors.onSurface)
                            val pen = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                textAlign = android.graphics.Paint.Align.CENTER
                            } }
                            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                                val w = size.width / 7
                                val h = size.height / 6
                                pen.textSize = minOf(w * .68f, h * .73f, 11.sp.toPx())
                                for (day in 1..month.lengthOfMonth()) {
                                    val date = month.atDay(day)
                                    val index = month.atDay(1).dayOfWeek.value - 2 + day
                                    val center = Offset(w * (index % 7 + .5f), h * (index / 7 + .5f))
                                    if (date == today) drawCircle(colors.primary, minOf(w, h) / 2, center)
                                    pen.color = when {
                                        date == today -> colors.onPrimary
                                        date.dayOfWeek.value >= 6 || byDate.containsKey(date) -> colors.primary
                                        else -> colors.onSurface
                                    }.toArgb()
                                    pen.isFakeBoldText = byDate.containsKey(date)
                                    drawContext.canvas.nativeCanvas.drawText(day.toString(), center.x,
                                        center.y - (pen.ascent() + pen.descent()) / 2, pen)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class CalendarMotion(initial: Int, private val distance: Float, private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(initial.toFloat())
    var job: Job? = null
    fun drag(px: Float) {
        job?.cancel()
        progress = (progress + px / distance).coerceIn(0f, 2f)
    }
    fun settle(target: Int, done: (Int) -> Unit) {
        job?.cancel()
        job = scope.launch {
            animate(
                progress,
                target.toFloat(),
                animationSpec = tween(280, easing = FastOutSlowInEasing),
            ) { value, _ -> progress = value }
            done(target)
        }
    }
}

@Composable
private fun ColumnScope.TodoCalendarView(
    selected: LocalDate, today: LocalDate, byDate: Map<LocalDate, List<TodoItem>>, lunar: Boolean,
    preferred: Int, mode: Int, height: Dp, listState: LazyListState, openYear: (LocalDate) -> Unit,
    cache: java.util.concurrent.ConcurrentHashMap<LocalDate, Almanac>,
    showAgenda: Boolean = true,
    setMode: (Int) -> Unit, select: (LocalDate) -> Unit, jump: (LocalDate) -> Unit, onDate: (LocalDate, Rect?) -> Unit,
    transitionActive: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val weekly = mode == 0
    val anchor = LocalDate.ofEpochDay(rememberSaveable { selected.toEpochDay() })
    val center = if (weekly) 26000 else 6000
    val pager = rememberPagerState(initialPage = center) { 2 * center + 1 }
    // Entering the calendar from another view used to compose the current
    // month AND both neighbours in the very first frame. Paint the visible
    // month first, then warm the neighbouring pages on the next frame.
    var warmNeighbors by remember(pager) { mutableStateOf(false) }
    val current by rememberUpdatedState(selected)
    val day by rememberUpdatedState(preferred)
    val onPage by rememberUpdatedState(select)
    fun dateAt(page: Int) = pageDate(anchor, (page - center).toLong(), weekly, day)
    LaunchedEffect(pager) {
        withFrameNanos { }
        warmNeighbors = true
        snapshotFlow { pager.settledPage }.collect { page ->
            val date = dateAt(page)
            if (date != current) onPage(date)
        }
    }
    val shown = dateAt(pager.currentPage)
    val scope = rememberCoroutineScope()
    val distance = with(LocalDensity.current) { 170.dp.toPx() }
    val motion = remember(distance) { CalendarMotion(mode, distance, scope) }
    val stop: (Float) -> Unit = { velocity ->
        // Tally settles from the actual drag position to the nearest anchor and
        // deliberately ignores fling velocity: a fast flick must never skip the
        // intermediate month state (week -> stretched or stretched -> week).
        motion.settle((motion.progress + .5f).toInt().coerceIn(0, 2), setMode)
    }
    val settle by rememberUpdatedState(stop)
    val connection = remember(motion, listState, transitionActive) {
        object : NestedScrollConnection {
            var folding: Boolean? = null
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (transitionActive) return Offset.Zero
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                if (folding == null) folding = !listState.canScrollBackward &&
                    (if (available.y > 0) motion.progress < 2f else motion.progress > 0f)
                if (folding != true) return Offset.Zero
                motion.drag(available.y)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (transitionActive) return Velocity.Zero
                val handled = folding == true
                folding = null
                if (!handled) return Velocity.Zero
                settle(available.y)
                return Velocity(0f, available.y)
            }
        }
    }
    val labels = listOf(R.string.todo_calendar_week, R.string.todo_calendar_month, R.string.todo_calendar_expand)
    val crossYear = shown.year != today.year
    val title = if (!crossYear) stringResource(R.string.todo_month_label, shown.monthValue)
        else stringResource(R.string.todo_year_month_long, shown.year, shown.monthValue)
    CalendarHeading(title, { openYear(shown) }, compact = crossYear) {
        TodayButton { jump(today) }
        MiuixGlassDropdownMenu(entry = DropdownEntry(items = labels.mapIndexed { index, id ->
            DropdownItem(text = stringResource(id), selected = mode == index, onClick = {
                listState.requestScrollToItem(0)
                motion.settle(index, setMode)
            })
        })) {
            Row(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(labels[mode]), color = MiuixTheme.colorScheme.onSurface, style = MiuixTheme.textStyles.body2)
                SymbolsIcon("ExpandMore", modifier = Modifier.size(16.dp))
            }
        }
    }
    val chinese = LocalConfiguration.current.locales[0].language == "zh"
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val names = androidx.compose.ui.res.stringArrayResource(R.array.todo_lunar_day_names)
    val months = androidx.compose.ui.res.stringArrayResource(R.array.todo_lunar_month_names)
    val month = YearMonth.from(shown)
    val holidayRevision by TodoHolidayStore.revision.collectAsState()
    // Start from the cache snapshot (not emptyMap) so a re-created subtree still has labels.
    val labelsByDate by produceState<Map<LocalDate, Almanac>>(cache.toMap(), month, lunar, cache, holidayRevision) {
        if (!lunar) return@produceState
        for (delta in listOf(0L, -1L, 1L)) {
            val first = month.plusMonths(delta).atDay(1).monday()
            withContext(Dispatchers.Default) {
                repeat(42) { index ->
                    ensureActive()
                    val date = first.plusDays(index.toLong())
                    if (!cache.containsKey(date) && date.year in 1500..2499) {
                        val info = if (chinese) almanac(date) else {
                            val l = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
                            Almanac(if (l.day == 1) months[kotlin.math.abs(l.month) - 1] else names[l.day - 1], false, null)
                        }
                        cache[date] = info
                    }
                }
            }
            value = cache.filterKeys { it >= month.atDay(1).minusDays(45) && it <= month.atEndOfMonth().plusDays(45) }
            if (cache.size > 480) cache.keys.retainAll(value.keys)
        }
    }
    val drag = rememberDraggableState { motion.drag(it) }
    Column(Modifier.fillMaxWidth().draggable(
        drag,
        Orientation.Vertical,
        enabled = !transitionActive,
        onDragStopped = { stop(it) },
    )) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            weekdays.forEach { id ->
                Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(id), fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                }
            }
        }
        val progress = motion.progress
        val fold = progress.coerceAtMost(1f)
        val stretch = (progress - 1f).coerceAtLeast(0f)
        val offset = pager.currentPageOffsetFraction
        val adjacent = dateAt(pager.currentPage + if (offset < 0f) -1 else 1)
        val rows = monthRows(shown) + (monthRows(adjacent) - monthRows(shown)) * kotlin.math.abs(offset)
        val normal = minOf(if (lunar) 59.dp else 52.dp, (height - 196.dp).coerceAtLeast(190.dp) / rows)
        val expanded = ((height - 126.dp) / rows).coerceAtLeast(normal)
        val cell = normal + (expanded - normal) * stretch
        val viewport = cell * (1f + (rows - 1f) * fold)
        CompositionLocalProvider(LocalAlmanac provides labelsByDate) {
        HorizontalPager(
            pager,
            beyondViewportPageCount = if (warmNeighbors) 1 else 0,
            userScrollEnabled = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(viewport).clipToBounds()) { page ->
            val date = dateAt(page)
            val single = weekly && progress == 0f
            val start = if (single) date.monday() else date.withDayOfMonth(1).monday()
            val rowCount = if (single) 1 else monthRows(date)
            val selectedRow = ((date.toEpochDay() - start.toEpochDay()) / 7).toInt()
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset(y = -cell * selectedRow * (1f - fold))) {
                    repeat(rowCount) { row ->
                        Row(Modifier.fillMaxWidth().height(cell)) {
                            repeat(7) { col ->
                                val value = start.plusDays(row * 7L + col)
                                val outside = !single && value.month != date.month
                                DayCell(value, value == today, selected == value, outside, lunar,
                                    byDate[value].orEmpty(), stretch, cell, Modifier.weight(1f),
                                    textMeasurer = textMeasurer,
                                    hideNumber = transitionActive && selected == value && !outside) { bounds ->
                                    when {
                                        outside -> jump(value)
                                        weekly && value != selected -> jump(value)
                                        else -> onDate(value, bounds)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(32.dp, 4.dp).background(MiuixTheme.colorScheme.onSurface.copy(alpha = .15f),
                RoundedCornerShape(3.dp)))
        }
    }
    if (showAgenda) {
        LazyColumn(modifier = Modifier.weight(1f).nestedScroll(connection), state = listState, content = content)
    }
}

// Use the tapped glyph's unclipped layout, even when the pager clips an edge row.
private fun LayoutCoordinates.numberBounds(): Rect =
    Rect(positionInWindow(), size.toSize())

@Composable
private fun DayCell(
    date: LocalDate, today: Boolean, selected: Boolean, outside: Boolean, lunar: Boolean,
    entries: List<TodoItem>, stretch: Float, height: Dp, modifier: Modifier,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    hideNumber: Boolean = false, onClick: (Rect?) -> Unit,
) {
    var numberCoordinates by remember(date) { mutableStateOf<LayoutCoordinates?>(null) }
    val colors = MiuixTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val accent = colors.primary
    val shape = RoundedCornerShape(11.dp)
    val locale = LocalConfiguration.current.locales[0]
    val showChinese = lunar && locale.language == "zh"
    val label = LocalAlmanac.current[date]
    val outline by animateFloatAsState(if (selected && !today) 1f else 0f, tween(160), label = "dayOutline")
    val contrast = if (today) colors.onPrimary else colors.onSurfaceSecondary
    val description = stringResource(R.string.todo_calendar_day_header, date.monthValue, date.dayOfMonth,
        stringResource(weekdays[date.dayOfWeek.value - 1]), entries.size) +
        if (label?.festival == true) " ${label.text}" else ""
    Box(modifier.fillMaxHeight().padding(3.dp).graphicsLayer { alpha = if (outside) .34f else 1f }
        .clip(shape).background(if (today) accent else Color.Transparent)
        .semantics { contentDescription = description }
        .selectable(selected = selected, onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick(numberCoordinates?.takeIf { it.isAttached }?.numberBounds())
        }), contentAlignment = Alignment.Center) {
        if (outline > 0f) Box(Modifier.matchParentSize().graphicsLayer {
            scaleX = .88f + .12f * outline
            scaleY = scaleX
            alpha = outline
        }.border(1.5.dp, accent, shape))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date.dayOfMonth.toString(), fontSize = 18.sp, lineHeight = 22.sp,
                fontWeight = if (today || selected) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier
                    .onGloballyPositioned { numberCoordinates = it }
                    .graphicsLayer { alpha = if (hideNumber) 0f else 1f },
                color = when {
                    today -> colors.onPrimary
                    !outside && date.dayOfWeek.value >= 6 -> accent
                    else -> colors.onSurface
                })
            if (lunar && height >= 46.dp) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val fullName = label?.text.orEmpty()
                    val style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp)
                    val displayName = if (label?.festival == true && fullName.length > 2 &&
                        textMeasurer.measure(fullName, style, maxLines = 1).size.width > constraints.maxWidth
                    ) fullName.take(2) else fullName
                    Text(
                        displayName,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = style,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (!today && label?.festival == true) accent else contrast,
                    )
                }
            }
            if (stretch > .5f && height >= 76.dp && entries.isNotEmpty()) {
                val count = if (height >= 96.dp) 2 else 1
                entries.take(count).forEach {
                    Text(it.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp,
                        lineHeight = 13.sp, color = if (today) contrast else priorityColor(it.priority))
                }
                if (entries.size > count) Text("+${entries.size - count}", fontSize = 9.sp, lineHeight = 10.sp, color = contrast)
            } else if (height >= 42.dp) {
                Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    entries.take(3).forEach {
                        val dot = if (today) contrast else priorityColor(it.priority)
                        Box(Modifier.size(4.dp).background(dot.copy(alpha = if (it.completed) .35f else 1f), shape))
                    }
                }
            }
        }
        if (showChinese && !outside && label?.work != null) {
            Text(stringResource(if (label.work) R.string.todo_calendar_work else R.string.todo_calendar_rest),
                fontSize = 8.sp, lineHeight = 10.sp, color = if (today) contrast else accent,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 3.dp))
        }
    }
}

private val LocalAlmanac = compositionLocalOf<Map<LocalDate, Almanac>> { emptyMap() }

@Composable
internal fun TodoDayHeader(selected: LocalDate, today: LocalDate, count: Int) {
    val relative = when (selected) {
        today -> stringResource(R.string.todo_picker_today)
        today.plusDays(1) -> stringResource(R.string.todo_picker_tomorrow)
        today.minusDays(1) -> stringResource(R.string.todo_calendar_yesterday_prefix)
        else -> selected.format(DateTimeFormatter.ofPattern("M/d"))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.todo_date_summary, relative, stringResource(weekdays[selected.dayOfWeek.value - 1])),
            style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (count > 0) Text(count.toString(), color = MiuixTheme.colorScheme.onSurfaceSecondary)
    }
}

package com.slideindex.app.screendraw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.slideindex.app.R
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal enum class ScreenDrawTool {
    PEN,
    ERASER,
    SHAPE,
    TEXT,
    MOSAIC,
    BACKGROUND,
    NUMBER,
    BOX_SELECT,
    LASER,
}

internal enum class ScreenDrawShape {
    RECTANGLE,
    OVAL,
    TRIANGLE,
    LINE,
    DASHED_LINE,
    ARROW,
}

internal enum class ScreenDrawNumberStyle {
    SOLID_CIRCLE,  // 样式 1：实心圆底白字
    HOLLOW_CIRCLE, // 样式 2：空心圆圈黑字
    PURE_NUMBER,   // 样式 3：纯数字
}

internal enum class ScreenDrawEraserMode {
    STROKE, // 整笔擦除
    PIXEL,  // 像素擦除
}

/**
 * 当前选中文字的样式快照。
 *
 * 属性面板要显示"这一条文字"的颜色/底色/字号，而不是全局的"下一段文字"默认值；
 * 画布在选中变化、以及面板改值时回调一份快照过来（null = 没有选中文字）。
 */
/**
 * 当前选中形状的样式快照（颜色 / 线宽）。
 *
 * 面板为「形状」工具本来就有颜色与线宽两行；选中一个已画好的形状后，这两行要改的是
 * **那一个形状**，而不是"下一笔的默认值"。
 */
internal data class SelectedShapeStyle(
    val color: Int,
    val widthPx: Float,
    val fillColor: Int = Color.TRANSPARENT,
    /** 选中形状的类型：面板的形状选择要高亮**它**，而不是"下一笔"的类型。 */
    val shape: ScreenDrawShape = ScreenDrawShape.RECTANGLE,
)

internal data class SelectedTextStyle(
    val color: Int,
    val backgroundColor: Int,
    val fontSizeSp: Float,
)

/**
 * 屏幕绘制画布：
 * - 自由画笔 (二次贝塞尔平滑)
 * - 形状 (矩形、椭圆、三角形、实线、虚线、箭头)
 * - 文字 (虚线边框、左上角删除叉号、右下角旋转与等比缩放手柄，双击重新调起输入法编辑)
 * - 马赛克 (基于底图或网格的像素化打码)
 * - 背景 (整屏毛玻璃模糊 / 纯色填充，永远画在所有笔迹与图元之下)
 * - 序号 (实心圆、空心圆、纯数字自增角标)
 * - 框选矩形 (区域聚焦高亮，支持拖拽移动、四个边/四个角拉伸调整大小，右下角叉号关闭)
 * - 橡皮擦 (整笔擦除与像素擦除)
 * - 激光笔
 * - 完整的撤销 (Undo) 与重做 (Redo)
 */
internal class ScreenDrawCanvasView(
    context: Context,
    private val onBack: () -> Unit,
) : View(context) {

    internal data class Point(val x: Float, val y: Float, val timeMs: Long = SystemClock.uptimeMillis())

    internal sealed class Element {
        abstract val id: Long
    }

    internal data class Freehand(
        override val id: Long = SystemClock.uptimeMillis(),
        val isMosaic: Boolean = false,
        val isEraser: Boolean = false,
        val color: Int = Color.RED,
        val widthPx: Float = 6f,
        val points: MutableList<Point> = mutableListOf(),
    ) : Element()

    internal data class ShapeItem(
        override val id: Long = SystemClock.uptimeMillis(),
        var shape: ScreenDrawShape,
        var color: Int,
        /** 填充色；默认透明（只描边）。 */
        var fillColor: Int = Color.TRANSPARENT,
        var widthPx: Float,
        var cx: Float,
        var cy: Float,
        var width: Float,
        var height: Float,
        var rotationDeg: Float = 0f,
        var isSelected: Boolean = false,
    ) : Element()

    internal data class TextItem(
        override val id: Long = SystemClock.uptimeMillis(),
        var text: String,
        var x: Float,
        var y: Float,
        var fontSizeSp: Float,
        var color: Int,
        /** 文字背景底色（ARGB）；0 = 透明（历史行为）。 */
        var backgroundColor: Int = Color.TRANSPARENT,
        var rotationDeg: Float = 0f,
        /** 右下角的**变形**缩放（横向 / 纵向各走各的）；右上角仍保持等比。 */
        var scaleX: Float = 1f,
        var scaleY: Float = 1f,
        var isSelected: Boolean = false,
    ) : Element()

    internal data class NumberItem(
        override val id: Long = SystemClock.uptimeMillis(),
        val number: Int,
        var x: Float,
        var y: Float,
        var style: ScreenDrawNumberStyle,
        var color: Int,
        var sizePx: Float,
        var rotationDeg: Float = 0f,
        var isSelected: Boolean = false,
    ) : Element()

    internal data class BoxSelectItem(
        override val id: Long = SystemClock.uptimeMillis(),
        var rect: RectF,
        val color: Int = 0xFFFF9500.toInt(),
    ) : Element()

    internal data class LaserStroke(
        val color: Int,
        val widthPx: Float,
        val points: MutableList<Point> = mutableListOf(),
        val createdAt: Long = SystemClock.uptimeMillis(),
    )

    private val density = resources.displayMetrics.density
    private val elements = mutableListOf<Element>()
    private val redoElements = mutableListOf<Element>()
    private val laserStrokes = mutableListOf<LaserStroke>()

    // 配置属性
    var tool: ScreenDrawTool = ScreenDrawTool.PEN
        set(value) {
            // 重复设置同一个工具（点工具入口只是为了打开设置小窗）不能把选中状态清掉；
            // 切到「形状 / 文字」时若当前选中的正好是同类图元，也保留选中，方便直接改样式。
            if (field == value) {
                invalidate()
                return
            }
            val keepSelection = when (value) {
                ScreenDrawTool.SHAPE -> selectedShape() != null
                ScreenDrawTool.TEXT -> selectedText() != null
                else -> false
            }
            field = value
            if (!keepSelection) deselectAll()
            invalidate()
        }

    /** 「下一笔形状」的填充色：默认透明。 */
    var shapeFillColor: Int = Color.TRANSPARENT

    /**
     * 「下一笔」的颜色。
     *
     * ⚠️ 只改默认值，**不碰当前选中图元**：点工具按钮也会写这个属性，
     * 如果这里顺带改选中项，就会出现"只是开关一下面板，选中图形被偷偷改色"。
     * 要改选中项请走 [applyStyleToSelection]。
     */
    var color: Int = DEFAULT_COLOR
        set(value) {
            field = value
            invalidate()
        }

    /** 「下一笔」的线宽，同样不碰选中项。 */
    var widthPx: Float = 3f * density
        set(value) {
            field = value
            invalidate()
        }

    /** 「下一笔」的形状类型；不碰选中项（点形状按钮只是选"下一笔画什么"）。 */
    var shape: ScreenDrawShape = ScreenDrawShape.RECTANGLE
        set(value) {
            field = value
            invalidate()
        }

    var eraserMode: ScreenDrawEraserMode = ScreenDrawEraserMode.STROKE
    var eraserRadiusPx: Float = 20f * density

    var textFontSizeSp: Float = 24f
        set(value) {
            field = value
            selectedText()?.let { it.fontSizeSp = value }
            notifySelectedTextChanged()
            invalidate()
        }

    /**
     * 文字背景底色（ARGB，0 = 透明）。
     *
     * 面板里改它时：有选中文字就只改那一条，没有就作为"下一段文字"的默认值。
     */
    var textBackgroundColor: Int = Color.TRANSPARENT
        set(value) {
            field = value
            selectedText()?.let { it.backgroundColor = value }
            notifySelectedTextChanged()
            invalidate()
        }

    var numberStyle: ScreenDrawNumberStyle = ScreenDrawNumberStyle.SOLID_CIRCLE
        set(value) {
            field = value
            selectedNumber()?.let { it.style = value }
            invalidate()
        }

    var numberSizePx: Float = 48f * density
        set(value) {
            field = value
            selectedNumber()?.let { it.sizePx = value }
            invalidate()
        }
    var nextNumberIndex: Int = 1

    var mosaicRadiusPx: Float = 28f * density

    /**
     * 「背景」工具的毛玻璃模糊强度 0..100（0 = 关闭）。
     *
     * 效果作用在整屏底图（[backgroundSnapshot]）上，画在所有图元之下，实时可见；
     * 导出走 [snapshotBitmap] 同一条路径，所见即所得。强度越大，模糊越小图化。
     */
    var backgroundBlurStrength: Int = 0
        set(value) {
            val next = value.coerceIn(0, 100)
            if (field == next) return
            field = next
            rebuildBackgroundBlur()
            invalidate()
        }

    /**
     * 「背景」工具的纯色填充（ARGB）；alpha = 0 表示不填充。不透明，会盖住毛玻璃。
     *
     * 名字不能叫 backgroundColor：View 自带 `setBackgroundColor(int)`，
     * 属性 setter 会撞成 JVM 签名相同的 accidental override（编译器直接报错）。
     */
    var backgroundFillColor: Int = Color.TRANSPARENT
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var backgroundSnapshot: Bitmap? = null
        set(value) {
            field = value
            updateMosaicShader()
            rebuildBackgroundBlur()
            invalidate()
        }

    private var mosaicShader: BitmapShader? = null

    /** 毛玻璃层：一张很小的位图，绘制时按画布尺寸放大（省内存，缩放交给 Skia 的双线性）。 */
    private var backgroundBlurBitmap: Bitmap? = null
    private val backgroundBlurPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val backgroundColorPaint = Paint()

    // 绘制过程临时图元
    private var currentFreehand: Freehand? = null
    private var currentShape: ShapeItem? = null
    private var currentBoxSelect: BoxSelectItem? = null
    private var currentLaser: LaserStroke? = null

    // 框选调整手势控制
    private enum class BoxHitMode {
        NONE,
        MOVE_BODY,
        EDGE_LEFT,
        EDGE_RIGHT,
        EDGE_TOP,
        EDGE_BOTTOM,
        CORNER_TL,
        CORNER_TR,
        CORNER_BL,
        CORNER_BR,
    }
    private var activeBoxMode = BoxHitMode.NONE
    private var activeBoxItem: BoxSelectItem? = null
    private var boxTouchDownX = 0f
    private var boxTouchDownY = 0f
    private var boxInitialRect = RectF()

    // 形状、文字、序号通用交互控制状态
    private enum class TransformTouchMode { NONE, MOVE, ROTATE_SCALE, RESIZE_CORNER }
    private var activeTransformMode = TransformTouchMode.NONE
    private var activeTransformElement: Element? = null
    private var transformElementWasSelected = false
    private var transformMovedBeyondSlop = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val copyHandleDrawable by lazy {
        ContextCompat.getDrawable(context, R.drawable.ic_screen_draw_handle_copy)?.mutate()
    }
    private var transformTouchDownX = 0f
    private var transformTouchDownY = 0f
    private var transformInitialX = 0f
    private var transformInitialY = 0f
    private var transformInitialDist = 1f
    private var transformInitialAngle = 0.0
    private var transformInitialRotation = 0f
    private var transformInitialSize1 = 0f
    private var transformInitialSize2 = 0f
    private var shapeTouchDownX = 0f
    private var shapeTouchDownY = 0f

    // 双击检测
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f

    // 回调通知
    var onTouchDown: (() -> Unit)? = null
    var onContentChanged: (() -> Unit)? = null
    /** 选中文字变化（含面板改了颜色/底色/字号、拖手柄缩放改了字号）时回调快照。 */
    var onSelectedTextChanged: ((SelectedTextStyle?) -> Unit)? = null

    /** 选中形状 / 取消选中 / 面板改值时回调。 */
    var onSelectedShapeChanged: ((SelectedShapeStyle?) -> Unit)? = null
    private var lastSelectedShapeStyle: SelectedShapeStyle? = null

    /** 上一次推给面板的快照，用来去重（见 [notifySelectedTextChanged]）。 */
    private var lastSelectedTextStyle: SelectedTextStyle? = null
    var onRequestTextInput: ((x: Float, y: Float, initial: String, onDone: (String) -> Unit) -> Unit)? = null
    var onRequestDragAndDrop: ((cropRect: RectF?) -> Boolean)? = null

    private val gestureDetector = android.view.GestureDetector(
        context,
        object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                val box = elements.filterIsInstance<BoxSelectItem>().lastOrNull()
                if (box != null && box.rect.contains(e.x, e.y)) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onRequestDragAndDrop?.invoke(RectF(box.rect))
                    return
                }
                // 空画布也要能拖：拖的是"底图 + 笔迹"合成的整屏图（ScreenDrawOverlay.startDragAndDropShare），
                // 没笔迹只是少一层笔迹，不该把长按入口关掉。以前 hasContent 把空白画布档在门外，
                // 表现为"必须先画一笔才能长按拖动"。
                if (activeTransformMode == TransformTouchMode.NONE && activeBoxMode == BoxHitMode.NONE) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    onRequestDragAndDrop?.invoke(null)
                }
            }
        }
    )

    val hasContent: Boolean
        get() = elements.isNotEmpty() || laserStrokes.isNotEmpty()

    val canUndo: Boolean get() = elements.isNotEmpty()
    val canRedo: Boolean get() = redoElements.isNotEmpty()

    init {
        setWillNotDraw(false)
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Color.TRANSPARENT)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun updateMosaicShader() {
        val src = backgroundSnapshot ?: return
        if (src.width <= 0 || src.height <= 0) return
        val scale = 0.05f
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(src, w, h, false)
        val pixelated = Bitmap.createScaledBitmap(small, src.width, src.height, false)
        small.recycle()
        mosaicShader = BitmapShader(pixelated, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    /**
     * 按当前强度重建毛玻璃层；强度为 0 或没有底图时直接清掉，避免白占一块内存。
     *
     * 只在强度/底图变化时重建（滑杆拖动会连续改值，逐帧重建大图必卡），
     * 绘制阶段只做一次放大 drawBitmap。
     */
    private fun rebuildBackgroundBlur() {
        backgroundBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
        backgroundBlurBitmap = null
        val strength = backgroundBlurStrength
        if (strength <= 0) return
        val src = backgroundSnapshot ?: return
        if (src.width <= 0 || src.height <= 0 || src.isRecycled) return
        backgroundBlurBitmap = buildFrostedBitmap(src, strength)
    }

    /**
     * 生成「毛玻璃」用的缩略底图。
     *
     * 直接一步缩到 1/20 再放大会出方块；这里反复折半（Skia 每次都是 2×2 平均）再缩到目标尺寸，
     * 放大回画布时就是平滑的雾面。返回的位图**比画布小**，由绘制阶段拉满。
     */
    private fun buildFrostedBitmap(src: Bitmap, strength: Int): Bitmap? = runCatching {
        val scale = 1f / (1f + strength * 0.35f)
        val targetW = (src.width * scale).toInt().coerceAtLeast(2)
        val targetH = (src.height * scale).toInt().coerceAtLeast(2)
        var current = src
        var ownedByUs = false
        while (current.width / 2 >= targetW && current.height / 2 >= targetH) {
            val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            if (ownedByUs) current.recycle()
            current = next
            ownedByUs = true
        }
        val small = if (current.width != targetW || current.height != targetH) {
            val scaled = Bitmap.createScaledBitmap(current, targetW, targetH, true)
            if (ownedByUs) current.recycle()
            scaled
        } else {
            current
        }
        // 强度很低时一张都没缩：复制一份，调用方（recycle）不应动到 backgroundSnapshot。
        if (small === src) Bitmap.createBitmap(src) else small
    }.getOrNull()

    /** 背景层：先毛玻璃、后纯色填充（不透明，会盖住模糊），永远在所有图元之下。 */
    private fun drawBackground(canvas: Canvas) {
        val blur = backgroundBlurBitmap
        if (backgroundBlurStrength > 0 && blur != null && !blur.isRecycled && width > 0 && height > 0) {
            canvas.drawBitmap(
                blur,
                null,
                Rect(0, 0, width, height),
                backgroundBlurPaint,
            )
        }
        if (Color.alpha(backgroundFillColor) != 0) {
            backgroundColorPaint.color = backgroundFillColor
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundColorPaint)
        }
    }

    /** 清空画布时把背景调整一起还原（背景属于"这一张画"，不该跟着快捷键留下来）。 */
    fun resetBackground() {
        backgroundBlurStrength = 0
        backgroundFillColor = Color.TRANSPARENT
    }

    fun selectedText(): TextItem? = elements.filterIsInstance<TextItem>().find { it.isSelected }

    /**
     * 把当前选中文字的样式推给属性面板。
     *
     * 只在值真的变了时才回调：拖动/缩放手势里 ACTION_MOVE 会频繁进来，
     * 同值回调会让 Compose 侧收到一堆无意义的状态写入。
     */
    private fun notifySelectedTextChanged() {
        val item = selectedText()
        val style = item?.let { SelectedTextStyle(it.color, it.backgroundColor, it.fontSizeSp) }
        if (style == lastSelectedTextStyle) return
        lastSelectedTextStyle = style
        onSelectedTextChanged?.invoke(style)
    }
    fun selectedShape(): ShapeItem? = elements.filterIsInstance<ShapeItem>().find { it.isSelected }

    /** 把选中形状的样式推给面板（同值不重复回调，避免拖动时刷状态）。 */
    private fun notifySelectedShapeChanged() {
        val item = selectedShape()
        val style = item?.let {
            SelectedShapeStyle(it.color, it.widthPx, it.fillColor, it.shape)
        }
        if (style == lastSelectedShapeStyle) return
        lastSelectedShapeStyle = style
        onSelectedShapeChanged?.invoke(style)
    }

    /**
     * 把样式写到**当前选中的图元**上（唯一写入路径）。
     *
     * 面板的颜色/线宽/填充三行都走这里：既改图元，也把最新快照推回面板，
     * 避免"值其实变了但面板还显示旧的"（`if (!changed) return` 把通知吞掉的老 bug）。
     */
    fun applyStyleToSelection(
        color: Int? = null,
        widthPx: Float? = null,
        fillColor: Int? = null,
        shape: ScreenDrawShape? = null,
    ) {
        var changed = false
        selectedText()?.let { if (color != null && it.color != color) { it.color = color; changed = true } }
        selectedNumber()?.let {
            if (color != null && it.color != color) { it.color = color; changed = true }
        }
        selectedShape()?.let { item ->
            if (color != null && item.color != color) { item.color = color; changed = true }
            if (widthPx != null && item.widthPx != widthPx) { item.widthPx = widthPx; changed = true }
            if (fillColor != null && item.fillColor != fillColor) {
                item.fillColor = fillColor
                changed = true
            }
            if (shape != null && item.shape != shape) {
                item.shape = shape
                changed = true
            }
        }
        if (changed) {
            invalidate()
            onContentChanged?.invoke()
        }
        // 无论 changed 与否都刷新面板：面板快照是本方法的唯一消费者，重复通知会被去重。
        notifySelectedShapeChanged()
        notifySelectedTextChanged()
    }

    fun selectedNumber(): NumberItem? = elements.filterIsInstance<NumberItem>().find { it.isSelected }

    fun currentBoxSelectRect(): RectF? {
        val box = elements.filterIsInstance<BoxSelectItem>().lastOrNull() ?: currentBoxSelect
        if (box != null && box.rect.width() > 10f && box.rect.height() > 10f) {
            return RectF(box.rect)
        }
        return null
    }

    fun deselectAll() {
        var changed = false
        elements.forEach { el ->
            when (el) {
                is TextItem -> if (el.isSelected) { el.isSelected = false; changed = true }
                is ShapeItem -> if (el.isSelected) { el.isSelected = false; changed = true }
                is NumberItem -> if (el.isSelected) { el.isSelected = false; changed = true }
                else -> Unit
            }
        }
        if (changed) {
            notifySelectedTextChanged()
            notifySelectedShapeChanged()
            invalidate()
        }
    }

    fun deselectAllText() = deselectAll()

    fun undo() {
        if (elements.isEmpty()) return
        val last = elements.removeAt(elements.lastIndex)
        redoElements.add(last)
        if (last is NumberItem && nextNumberIndex > 1) {
            nextNumberIndex--
        }
        invalidate()
        onContentChanged?.invoke()
        notifySelectedTextChanged()
        notifySelectedShapeChanged()
    }

    fun redo() {
        if (redoElements.isEmpty()) return
        val item = redoElements.removeAt(redoElements.lastIndex)
        elements.add(item)
        if (item is NumberItem) {
            nextNumberIndex = max(nextNumberIndex, item.number + 1)
        }
        invalidate()
        onContentChanged?.invoke()
        notifySelectedTextChanged()
        notifySelectedShapeChanged()
    }

    fun clear() {
        if (elements.isEmpty() && laserStrokes.isEmpty()) return
        redoElements.clear()
        elements.clear()
        laserStrokes.clear()
        nextNumberIndex = 1
        activeBoxMode = BoxHitMode.NONE
        activeBoxItem = null
        currentBoxSelect = null
        activeTransformMode = TransformTouchMode.NONE
        activeTransformElement = null
        transformElementWasSelected = false
        transformMovedBeyondSlop = false
        invalidate()
        onContentChanged?.invoke()
        notifySelectedTextChanged()
        notifySelectedShapeChanged()
    }

    fun addTextAt(x: Float, y: Float, text: String) {
        deselectAllText()
        val item = TextItem(
            text = text,
            x = x,
            y = y,
            fontSizeSp = textFontSizeSp,
            color = color,
            backgroundColor = textBackgroundColor,
            rotationDeg = 0f,
            isSelected = true,
        )
        elements.add(item)
        redoElements.clear()
        invalidate()
        onContentChanged?.invoke()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                onTouchDown?.invoke()
                if (handleActionDown(x, y)) return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (handleActionMove(x, y)) return true
            }
            MotionEvent.ACTION_UP -> {
                handleActionUp(x, y)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handleActionCancel()
                return true
            }
        }
        return true
    }

    fun selectedElement(): Element? = elements.find {
        (it as? TextItem)?.isSelected == true ||
        (it as? ShapeItem)?.isSelected == true ||
        (it as? NumberItem)?.isSelected == true
    }

    private fun handleActionDown(x: Float, y: Float): Boolean {
        // 1. 检查是否点击了框选矩形的关闭叉号按钮
        val box = elements.filterIsInstance<BoxSelectItem>().lastOrNull()
        if (box != null) {
            val closeBtn = getBoxSelectCloseButtonCenter(box.rect)
            if (hypot(x - closeBtn.x, y - closeBtn.y) <= 28f * density) {
                elements.remove(box)
                invalidate()
                onContentChanged?.invoke()
                return true
            }

            // 检查是否命中了已有框选的边、角或框体内部进行调整/移动
            val boxHit = hitTestBoxSelect(box, x, y)
            if (boxHit != BoxHitMode.NONE) {
                activeBoxMode = boxHit
                activeBoxItem = box
                boxTouchDownX = x
                boxTouchDownY = y
                boxInitialRect.set(box.rect)
                return true
            }
        }

        // 2. 检查当前已选中的图元（TextItem, ShapeItem, NumberItem）的手柄命中（关闭或旋转缩放）
        val curSelected = selectedElement()
        if (curSelected != null) {
            val dim = getElementDimensions(curSelected)
            if (dim != null) {
                // 文字 / 序号：与形状一致的四角分工（右上=旋转、左下=复制；左上删除、右下缩放在下面处理）。
                // ⚠️ 取**最近**的那个角：字号小时四个角的命中圈会重叠，
                // 按顺序匹配会让左上"删除"总把别的角吃掉（用户反馈"四角没变化"就是这个）。
                if (curSelected is TextItem || curSelected is NumberItem) {
                    val corners = elementCornerPoints(dim)
                    val nearest = corners.indices.minByOrNull { i ->
                        hypot(x - corners[i][0], y - corners[i][1])
                    }
                    val nearestDist = nearest?.let {
                        hypot(x - corners[it][0], y - corners[it][1])
                    } ?: Float.MAX_VALUE
                    if (nearest != null && nearestDist <= 22f * density) {
                        when (nearest) {
                            0 -> {
                                // 左上角=删除（统一走最近角判定，旧的前置删除已移除）。
                                elements.remove(curSelected)
                                if (curSelected is NumberItem && nextNumberIndex > 1) {
                                    nextNumberIndex--
                                }
                                invalidate()
                                onContentChanged?.invoke()
                                notifySelectedTextChanged()
                                notifySelectedShapeChanged()
                                return true
                            }
                            1 -> {
                                activeTransformMode = TransformTouchMode.ROTATE_SCALE
                                activeTransformElement = curSelected
                                transformTouchDownX = x
                                transformTouchDownY = y
                                transformInitialDist = hypot(x - dim.cx, y - dim.cy)
                                    .coerceAtLeast(10f)
                                transformInitialAngle = atan2(
                                    (y - dim.cy).toDouble(),
                                    (x - dim.cx).toDouble(),
                                )
                                transformInitialRotation = dim.rotationDeg
                                when (curSelected) {
                                    is TextItem -> transformInitialSize1 =
                                        curSelected.fontSizeSp
                                    is NumberItem -> transformInitialSize1 =
                                        curSelected.sizePx
                                    else -> Unit
                                }
                                // 右上角 = 旋转 + 等比缩放（与形状一致）。
                                return true
                            }
                            3 -> {
                                // 右下角：文字的**变形**缩放（宽高各自缩放，像形状的自由拉伸）。
                                activeTransformMode = TransformTouchMode.RESIZE_CORNER
                                activeTransformElement = curSelected
                                transformTouchDownX = x
                                transformTouchDownY = y
                                transformInitialSize1 = dim.w
                                transformInitialSize2 = dim.h
                                transformInitialDist = hypot(x - dim.cx, y - dim.cy)
                                    .coerceAtLeast(10f)
                                transformInitialRotation = dim.rotationDeg
                                transformInitialX = dim.cx
                                transformInitialY = dim.cy
                                return true
                            }
                            2 -> {
                                when (curSelected) {
                                    is TextItem -> elements.add(
                                        curSelected.copy(
                                            id = SystemClock.uptimeMillis(),
                                            x = curSelected.x + 24f * density,
                                            y = curSelected.y + 24f * density,
                                            isSelected = false,
                                        ),
                                    )
                                    is NumberItem -> elements.add(
                                        curSelected.copy(
                                            id = SystemClock.uptimeMillis(),
                                            x = curSelected.x + 24f * density,
                                            y = curSelected.y + 24f * density,
                                            isSelected = false,
                                        ),
                                    )
                                    else -> Unit
                                }
                                invalidate()
                                onContentChanged?.invoke()
                                return true
                            }
                            else -> Unit
                        }
                    }
                }

                // 形状专属：四角可自由拉伸（宽高独立）→ 长方形 / 任意长短轴椭圆 / 任意底高三角形。
                if (curSelected is ShapeItem) {
                    // 四角分工（图标在 drawShape 里画得很明确）：
                    //   0 左上 = 删除；1 右上 = 旋转；2 左下 = 复制；3 右下 = 自由拉伸（宽高独立）。
                    val shapeCorners = shapeCornerPoints(curSelected)
                    val nearestShape = shapeCorners.indices.minByOrNull { i ->
                        hypot(x - shapeCorners[i][0], y - shapeCorners[i][1])
                    }
                    val nearestShapeDist = nearestShape?.let {
                        hypot(x - shapeCorners[it][0], y - shapeCorners[it][1])
                    } ?: Float.MAX_VALUE
                    if (nearestShape != null && nearestShapeDist <= 24f * density) {
                        when (nearestShape) {
                            0 -> {
                                elements.remove(curSelected)
                                invalidate()
                                onContentChanged?.invoke()
                                notifySelectedShapeChanged()
                                notifySelectedTextChanged()
                                return true
                            }
                            1 -> {
                                activeTransformMode = TransformTouchMode.ROTATE_SCALE
                                activeTransformElement = curSelected
                                transformTouchDownX = x
                                transformTouchDownY = y
                                transformInitialDist = hypot(x - curSelected.cx, y - curSelected.cy)
                                    .coerceAtLeast(10f)
                                transformInitialAngle = atan2(
                                    (y - curSelected.cy).toDouble(),
                                    (x - curSelected.cx).toDouble(),
                                )
                                transformInitialRotation = curSelected.rotationDeg
                                transformInitialSize1 = curSelected.width
                                transformInitialSize2 = curSelected.height
                                return true
                            }
                            2 -> {
                                // 复制一份（偏移一点，避免完全重叠看不出效果）。
                                val copy = curSelected.copy(
                                    id = SystemClock.uptimeMillis(),
                                    cx = curSelected.cx + 24f * density,
                                    cy = curSelected.cy + 24f * density,
                                    isSelected = false,
                                )
                                elements.add(copy)
                                invalidate()
                                onContentChanged?.invoke()
                                return true
                            }
                            3 -> {
                                activeTransformMode = TransformTouchMode.RESIZE_CORNER
                                activeTransformElement = curSelected
                                transformTouchDownX = x
                                transformTouchDownY = y
                                transformInitialSize1 = curSelected.width
                                transformInitialSize2 = curSelected.height
                                transformInitialRotation = curSelected.rotationDeg
                                transformInitialX = curSelected.cx
                                transformInitialY = curSelected.cy
                                return true
                            }
                        }
                    }
                }

                val handleBtn = getRotateScaleHandleCenter(dim)
                if (hypot(x - handleBtn.x, y - handleBtn.y) <= 28f * density) {
                    activeTransformMode = TransformTouchMode.ROTATE_SCALE
                    activeTransformElement = curSelected
                    transformTouchDownX = x
                    transformTouchDownY = y
                    transformInitialDist = hypot(x - dim.cx, y - dim.cy).coerceAtLeast(10f)
                    transformInitialAngle = atan2((y - dim.cy).toDouble(), (x - dim.cx).toDouble())
                    transformInitialRotation = dim.rotationDeg
                    when (curSelected) {
                        is TextItem -> transformInitialSize1 = curSelected.fontSizeSp
                        is NumberItem -> transformInitialSize1 = curSelected.sizePx
                        is ShapeItem -> {
                            transformInitialSize1 = curSelected.width
                            transformInitialSize2 = curSelected.height
                        }
                        else -> Unit
                    }
                    return true
                }
            }
        }

        // 3. 检查是否命中画布上的已有图元（支持双击编辑文字、单击选中并直接平移）
        val hitElement = elements.reversed().firstOrNull { isPointInsideElement(it, x, y) }
        if (hitElement != null) {
            if (hitElement is TextItem) {
                val now = SystemClock.uptimeMillis()
                val isDoubleTap = (now - lastTapTime < 450L) && (hypot(x - lastTapX, y - lastTapY) < 40f * density)
                lastTapTime = now
                lastTapX = x
                lastTapY = y
                if (isDoubleTap) {
                    onRequestTextInput?.invoke(hitElement.x, hitElement.y, hitElement.text) { newText ->
                        if (newText.isNotBlank()) {
                            hitElement.text = newText
                            invalidate()
                            onContentChanged?.invoke()
                        }
                    }
                    return true
                }
            }

            // 选中该图元并立即进入平移拖拽模式（若本来已选中且本次未拖动，抬手时取消选中）
            val wasAlreadySelected = when (hitElement) {
                is TextItem -> hitElement.isSelected
                is ShapeItem -> hitElement.isSelected
                is NumberItem -> hitElement.isSelected
                else -> false
            }
            deselectAll()
            when (hitElement) {
                is TextItem -> hitElement.isSelected = true
                is ShapeItem -> hitElement.isSelected = true
                is NumberItem -> hitElement.isSelected = true
                else -> Unit
            }
            val dim = getElementDimensions(hitElement)
            if (dim != null) {
                activeTransformMode = TransformTouchMode.MOVE
                activeTransformElement = hitElement
                transformElementWasSelected = wasAlreadySelected
                transformMovedBeyondSlop = false
                transformTouchDownX = x
                transformTouchDownY = y
                transformInitialX = dim.cx
                transformInitialY = dim.cy
            }
            invalidate()
            return true
        } else {
            // 点击空白处，取消所有选中
            deselectAll()
        }

        // 4. 根据当前工具分发绘制行为
        when (tool) {
            ScreenDrawTool.TEXT -> {
                onRequestTextInput?.invoke(x, y, "") { newText ->
                    if (newText.isNotBlank()) {
                        addTextAt(x, y, newText)
                    }
                }
                return true
            }
            ScreenDrawTool.NUMBER -> {
                deselectAll()
                val num = NumberItem(
                    number = nextNumberIndex++,
                    x = x,
                    y = y,
                    style = numberStyle,
                    color = color,
                    sizePx = numberSizePx,
                    isSelected = true,
                )
                elements.add(num)
                redoElements.clear()
                invalidate()
                onContentChanged?.invoke()
                return true
            }
            ScreenDrawTool.PEN -> {
                val stroke = Freehand(
                    isMosaic = false,
                    isEraser = false,
                    color = color,
                    widthPx = widthPx,
                    points = mutableListOf(Point(x, y)),
                )
                currentFreehand = stroke
                invalidate()
                return true
            }
            ScreenDrawTool.MOSAIC -> {
                val stroke = Freehand(
                    isMosaic = true,
                    isEraser = false,
                    color = Color.TRANSPARENT,
                    widthPx = mosaicRadiusPx * 2f,
                    points = mutableListOf(Point(x, y)),
                )
                currentFreehand = stroke
                invalidate()
                return true
            }
            ScreenDrawTool.BACKGROUND -> {
                // 整屏效果，不靠点按生成图元；参数全在浮窗里调（点空白已取消选中）。
                return true
            }
            ScreenDrawTool.ERASER -> {
                if (eraserMode == ScreenDrawEraserMode.STROKE) {
                    eraseStrokeAt(x, y)
                } else {
                    val stroke = Freehand(
                        isMosaic = false,
                        isEraser = true,
                        color = Color.BLACK,
                        widthPx = eraserRadiusPx * 2f,
                        points = mutableListOf(Point(x, y)),
                    )
                    currentFreehand = stroke
                    invalidate()
                }
                return true
            }
            ScreenDrawTool.SHAPE -> {
                shapeTouchDownX = x
                shapeTouchDownY = y
                currentShape = ShapeItem(
                    shape = shape,
                    color = color,
                    fillColor = shapeFillColor,
                    widthPx = widthPx,
                    cx = x,
                    cy = y,
                    width = 0f,
                    height = 0f,
                    rotationDeg = 0f,
                    isSelected = false,
                )
                invalidate()
                return true
            }
            ScreenDrawTool.BOX_SELECT -> {
                elements.removeAll { it is BoxSelectItem }
                currentBoxSelect = BoxSelectItem(
                    rect = RectF(x, y, x, y),
                    color = 0xFFFF9500.toInt(),
                )
                invalidate()
                return true
            }
            ScreenDrawTool.LASER -> {
                val stroke = LaserStroke(
                    color = color,
                    widthPx = widthPx * 1.5f,
                    points = mutableListOf(Point(x, y)),
                )
                currentLaser = stroke
                laserStrokes.add(stroke)
                invalidate()
                return true
            }
        }
    }

    private fun handleActionMove(x: Float, y: Float): Boolean {
        // 1. 处理框选矩形的拖动移动与边/角缩放拉伸
        val box = activeBoxItem
        if (box != null && activeBoxMode != BoxHitMode.NONE) {
            val dx = x - boxTouchDownX
            val dy = y - boxTouchDownY
            val minSize = 30f * density
            when (activeBoxMode) {
                BoxHitMode.MOVE_BODY -> {
                    val w = boxInitialRect.width()
                    val h = boxInitialRect.height()
                    val newL = (boxInitialRect.left + dx).coerceIn(0f, (width - w).coerceAtLeast(0f))
                    val newT = (boxInitialRect.top + dy).coerceIn(0f, (height - h).coerceAtLeast(0f))
                    box.rect.set(newL, newT, newL + w, newT + h)
                }
                BoxHitMode.EDGE_LEFT -> {
                    box.rect.left = (boxInitialRect.left + dx).coerceIn(0f, box.rect.right - minSize)
                }
                BoxHitMode.EDGE_RIGHT -> {
                    box.rect.right = (boxInitialRect.right + dx).coerceIn(box.rect.left + minSize, width.toFloat())
                }
                BoxHitMode.EDGE_TOP -> {
                    box.rect.top = (boxInitialRect.top + dy).coerceIn(0f, box.rect.bottom - minSize)
                }
                BoxHitMode.EDGE_BOTTOM -> {
                    box.rect.bottom = (boxInitialRect.bottom + dy).coerceIn(box.rect.top + minSize, height.toFloat())
                }
                BoxHitMode.CORNER_TL -> {
                    box.rect.left = (boxInitialRect.left + dx).coerceIn(0f, box.rect.right - minSize)
                    box.rect.top = (boxInitialRect.top + dy).coerceIn(0f, box.rect.bottom - minSize)
                }
                BoxHitMode.CORNER_TR -> {
                    box.rect.right = (boxInitialRect.right + dx).coerceIn(box.rect.left + minSize, width.toFloat())
                    box.rect.top = (boxInitialRect.top + dy).coerceIn(0f, box.rect.bottom - minSize)
                }
                BoxHitMode.CORNER_BL -> {
                    box.rect.left = (boxInitialRect.left + dx).coerceIn(0f, box.rect.right - minSize)
                    box.rect.bottom = (boxInitialRect.bottom + dy).coerceIn(box.rect.top + minSize, height.toFloat())
                }
                BoxHitMode.CORNER_BR -> {
                    box.rect.right = (boxInitialRect.right + dx).coerceIn(box.rect.left + minSize, width.toFloat())
                    box.rect.bottom = (boxInitialRect.bottom + dy).coerceIn(box.rect.top + minSize, height.toFloat())
                }
                BoxHitMode.NONE -> Unit
            }
            invalidate()
            return true
        }

        // 2. 通用图元变换处理（TextItem, ShapeItem, NumberItem 的移动与旋转/缩放）
        val transformElement = activeTransformElement
        if (transformElement != null) {
            when (activeTransformMode) {
                TransformTouchMode.MOVE -> {
                    val dx = x - transformTouchDownX
                    val dy = y - transformTouchDownY
                    if (!transformMovedBeyondSlop && hypot(dx, dy) > touchSlop) {
                        transformMovedBeyondSlop = true
                    }
                    if (!transformMovedBeyondSlop) {
                        return true
                    }
                    when (transformElement) {
                        is TextItem -> {
                            transformElement.x = transformInitialX + dx
                            transformElement.y = transformInitialY + dy
                        }
                        is ShapeItem -> {
                            transformElement.cx = transformInitialX + dx
                            transformElement.cy = transformInitialY + dy
                        }
                        is NumberItem -> {
                            transformElement.x = transformInitialX + dx
                            transformElement.y = transformInitialY + dy
                        }
                        else -> Unit
                    }
                    invalidate()
                    return true
                }
                TransformTouchMode.ROTATE_SCALE -> {
                    val (cx, cy) = when (transformElement) {
                        is TextItem -> transformElement.x to transformElement.y
                        is ShapeItem -> transformElement.cx to transformElement.cy
                        is NumberItem -> transformElement.x to transformElement.y
                        else -> 0f to 0f
                    }
                    val currentDist = hypot(x - cx, y - cy)
                    val scaleFactor = currentDist / transformInitialDist
                    val currentAngle = atan2((y - cy).toDouble(), (x - cx).toDouble())
                    val deltaAngleDeg = Math.toDegrees(currentAngle - transformInitialAngle).toFloat()
                    val newRotation = (transformInitialRotation + deltaAngleDeg) % 360f

                    when (transformElement) {
                        is TextItem -> {
                            // 只保留下限：拖手柄放大没有上限（用户要求解除 120sp 封顶），
                            // 缩到看不见就没法再抓回来，所以下限仍然守着。
                            // 右上角=旋转 + 等比缩放（右下角另外负责"变形"缩放）。
                            transformElement.fontSizeSp =
                                (transformInitialSize1 * scaleFactor).coerceAtLeast(12f)
                            transformElement.rotationDeg = newRotation
                            // 拖手柄缩放改了字号：面板上的数值要跟着走，否则用户看到的是旧值。
                            notifySelectedTextChanged()
                        }
                        is NumberItem -> {
                            transformElement.sizePx =
                                (transformInitialSize1 * scaleFactor)
                                    .coerceIn(24f * density, 180f * density)
                            transformElement.rotationDeg = newRotation
                        }
                        is ShapeItem -> {
                            // 右上角 = 旋转 + **等比例**缩放（宽高同乘，不变形）；
                            // 想要改宽高比请用四角中的"右下"自由拉伸。
                            if (transformElement.shape == ScreenDrawShape.LINE ||
                                transformElement.shape == ScreenDrawShape.DASHED_LINE ||
                                transformElement.shape == ScreenDrawShape.ARROW
                            ) {
                                transformElement.width = (transformInitialSize1 * scaleFactor)
                                    .coerceAtLeast(16f * density)
                            } else {
                                transformElement.width = (transformInitialSize1 * scaleFactor)
                                    .coerceAtLeast(16f * density)
                                transformElement.height = (transformInitialSize2 * scaleFactor)
                                    .coerceAtLeast(16f * density)
                            }
                            transformElement.rotationDeg = newRotation
                        }
                        else -> Unit
                    }
                    invalidate()
                    return true
                }
                TransformTouchMode.RESIZE_CORNER -> {
                    val number = transformElement as? NumberItem
                    if (number != null) {
                        // 序号没有宽高比概念：按「当前角到中心的距离 / 按下时的距离」等比缩放。
                        // 选中框是 sizePx + 16dp 的方形，手柄在角上而不是半径端点上，不能直接
                        // 用 dist * 2（那样 48dp 的序号一碰手柄就会跳到约 90dp）。
                        val scaleFactor = hypot(x - transformInitialX, y - transformInitialY) /
                            transformInitialDist.coerceAtLeast(1f)
                        number.sizePx = ((transformInitialSize1 - 16f * density) * scaleFactor)
                            .coerceIn(24f * density, 180f * density)
                        invalidate()
                        return true
                    }
                    val text = transformElement as? TextItem
                    if (text != null) {
                        val rad = Math.toRadians(-transformInitialRotation.toDouble())
                        val dxp = x - transformInitialX
                        val dyp = y - transformInitialY
                        val localX = (dxp * cos(rad) - dyp * sin(rad)).toFloat()
                        val localY = (dxp * sin(rad) + dyp * cos(rad)).toFloat()
                        val (baseW, baseH) = getTextDimensions(text)
                        text.scaleX = (abs(localX) * 2f / baseW).coerceIn(0.3f, 6f)
                        text.scaleY = (abs(localY) * 2f / baseH).coerceIn(0.3f, 6f)
                        invalidate()
                        return true
                    }
                    val shape = transformElement as? ShapeItem
                    if (shape != null) {
                        val rad = Math.toRadians(-transformInitialRotation.toDouble())
                        val dxp = x - transformInitialX
                        val dyp = y - transformInitialY
                        val localX = (dxp * cos(rad) - dyp * sin(rad)).toFloat()
                        val localY = (dxp * sin(rad) + dyp * cos(rad)).toFloat()
                        val minSide = 16f * density
                        shape.width = (abs(localX) * 2f).coerceAtLeast(minSide)
                        shape.height = (abs(localY) * 2f).coerceAtLeast(minSide)
                        invalidate()
                        return true
                    }
                }
                TransformTouchMode.NONE -> Unit
            }
        }

        // 3. 处理正在绘制的新形状
        val shp = currentShape
        if (shp != null) {
            val dx = x - shapeTouchDownX
            val dy = y - shapeTouchDownY
            if (shp.shape == ScreenDrawShape.LINE || shp.shape == ScreenDrawShape.DASHED_LINE || shp.shape == ScreenDrawShape.ARROW) {
                shp.cx = (shapeTouchDownX + x) / 2f
                shp.cy = (shapeTouchDownY + y) / 2f
                shp.width = hypot(dx, dy)
                shp.height = maxOf(shp.widthPx * 2f, 20f * density)
                shp.rotationDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            } else {
                shp.cx = (shapeTouchDownX + x) / 2f
                shp.cy = (shapeTouchDownY + y) / 2f
                shp.width = abs(dx)
                shp.height = abs(dy)
                shp.rotationDeg = 0f
            }
            invalidate()
            return true
        }

        // 4. 处理自由画笔与马赛克
        val freehand = currentFreehand
        if (freehand != null) {
            val last = freehand.points.lastOrNull()
            if (last == null || hypot(x - last.x, y - last.y) >= 1.5f) {
                freehand.points.add(Point(x, y))
            }
            invalidate()
            return true
        }

        if (tool == ScreenDrawTool.ERASER && eraserMode == ScreenDrawEraserMode.STROKE) {
            eraseStrokeAt(x, y)
            return true
        }

        val drawingBox = currentBoxSelect
        if (drawingBox != null) {
            drawingBox.rect.set(
                min(drawingBox.rect.left, x),
                min(drawingBox.rect.top, y),
                max(drawingBox.rect.left, x),
                max(drawingBox.rect.top, y),
            )
            invalidate()
            return true
        }

        val laser = currentLaser
        if (laser != null) {
            laser.points.add(Point(x, y))
            invalidate()
            return true
        }
        return false
    }

    private fun handleActionUp(x: Float, y: Float) {
        try {
            handleActionUpInternal(x, y)
        } finally {
            // 选中/取消选中都发生在 DOWN 里；到 UP 再通知，避免面板"先被点掉又立刻点开"地闪一下。
            notifySelectedTextChanged()
            notifySelectedShapeChanged()
        }
    }

    private fun handleActionUpInternal(x: Float, y: Float) {
        if (activeBoxMode != BoxHitMode.NONE) {
            activeBoxMode = BoxHitMode.NONE
            activeBoxItem = null
            onContentChanged?.invoke()
            return
        }

        if (activeTransformMode != TransformTouchMode.NONE) {
            val shouldDeselectOnTap = activeTransformMode == TransformTouchMode.MOVE &&
                transformElementWasSelected &&
                !transformMovedBeyondSlop
            activeTransformMode = TransformTouchMode.NONE
            activeTransformElement = null
            transformElementWasSelected = false
            transformMovedBeyondSlop = false
            if (shouldDeselectOnTap) {
                deselectAll()
                invalidate()
            } else {
                onContentChanged?.invoke()
            }
            return
        }

        currentFreehand?.let { stroke ->
            if (stroke.points.isNotEmpty()) {
                elements.add(stroke)
                redoElements.clear()
                onContentChanged?.invoke()
            }
            currentFreehand = null
            invalidate()
        }

        currentShape?.let { shp ->
            if (shp.width > 6f * density || shp.height > 6f * density) {
                deselectAll()
                shp.isSelected = true
                elements.add(shp)
                redoElements.clear()
                onContentChanged?.invoke()
                notifySelectedShapeChanged()
                notifySelectedTextChanged()
            }
            currentShape = null
            invalidate()
        }

        currentBoxSelect?.let { box ->
            val l = min(box.rect.left, x)
            val r = max(box.rect.left, x)
            val t = min(box.rect.top, y)
            val b = max(box.rect.top, y)
            if (r - l > 10f * density && b - t > 10f * density) {
                box.rect.set(l, t, r, b)
                elements.add(box)
                redoElements.clear()
                onContentChanged?.invoke()
            }
            currentBoxSelect = null
            invalidate()
        }

        currentLaser = null
    }

    private fun handleActionCancel() {
        activeBoxMode = BoxHitMode.NONE
        activeBoxItem = null
        activeTransformMode = TransformTouchMode.NONE
        activeTransformElement = null
        transformElementWasSelected = false
        transformMovedBeyondSlop = false
        currentFreehand = null
        currentShape = null
        currentBoxSelect = null
        currentLaser = null
        invalidate()
    }

    /** 框选矩形命中测试（四个角、四个边、框体内部） */
    private fun hitTestBoxSelect(box: BoxSelectItem, x: Float, y: Float): BoxHitMode {
        val r = box.rect
        val cornerSlop = 28f * density
        val edgeSlop = 20f * density

        // 四个角优先判定
        if (hypot(x - r.left, y - r.top) <= cornerSlop) return BoxHitMode.CORNER_TL
        if (hypot(x - r.right, y - r.top) <= cornerSlop) return BoxHitMode.CORNER_TR
        if (hypot(x - r.left, y - r.bottom) <= cornerSlop) return BoxHitMode.CORNER_BL
        if (hypot(x - r.right, y - r.bottom) <= cornerSlop) return BoxHitMode.CORNER_BR

        // 四个边缘判定
        if (Math.abs(x - r.left) <= edgeSlop && y in (r.top - edgeSlop)..(r.bottom + edgeSlop)) return BoxHitMode.EDGE_LEFT
        if (Math.abs(x - r.right) <= edgeSlop && y in (r.top - edgeSlop)..(r.bottom + edgeSlop)) return BoxHitMode.EDGE_RIGHT
        if (Math.abs(y - r.top) <= edgeSlop && x in (r.left - edgeSlop)..(r.right + edgeSlop)) return BoxHitMode.EDGE_TOP
        if (Math.abs(y - r.bottom) <= edgeSlop && x in (r.left - edgeSlop)..(r.right + edgeSlop)) return BoxHitMode.EDGE_BOTTOM

        // 框内平移
        if (r.contains(x, y)) return BoxHitMode.MOVE_BODY

        return BoxHitMode.NONE
    }

    /** 整笔擦除逻辑 */
    private fun eraseStrokeAt(x: Float, y: Float) {
        val threshold = (eraserRadiusPx + 10f * density)
        val iterator = elements.listIterator(elements.size)
        while (iterator.hasPrevious()) {
            val element = iterator.previous()
            val hit = when (element) {
                is Freehand -> element.points.any { hypot(it.x - x, it.y - y) <= threshold }
                is ShapeItem, is TextItem, is NumberItem -> isPointInsideElement(element, x, y)
                is BoxSelectItem -> false
            }
            if (hit) {
                iterator.remove()
                redoElements.add(element)
                invalidate()
                onContentChanged?.invoke()
                break
            }
        }
    }

    // ================= 绘制流程 =================

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawBackground(canvas)
        drawElements(canvas, elements)

        // 正在绘制的临时图元
        currentFreehand?.let { drawFreehand(canvas, it) }
        currentShape?.let { drawShape(canvas, it) }
        currentBoxSelect?.let { drawBoxSelect(canvas, it) }

        // 激光笔绘制
        val now = SystemClock.uptimeMillis()
        laserStrokes.removeAll { now - it.createdAt >= LASER_LIFETIME_MS }
        laserStrokes.forEach { drawLaser(canvas, it, now) }
        if (laserStrokes.isNotEmpty()) {
            postInvalidateOnAnimation()
        }
    }

    fun snapshotBitmap(): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        // 背景调整（毛玻璃 / 纯色填充）与屏幕上的预览完全同一条路径，导出即所见。
        drawBackground(canvas)
        // 导出时不绘制选中的虚线边框与手柄，也不绘制框选辅助矩形
        val savedSelected = elements.map { el ->
            when (el) {
                is TextItem -> el to el.isSelected
                is ShapeItem -> el to el.isSelected
                is NumberItem -> el to el.isSelected
                else -> el to false
            }
        }
        savedSelected.forEach { (el, _) ->
            when (el) {
                is TextItem -> el.isSelected = false
                is ShapeItem -> el.isSelected = false
                is NumberItem -> el.isSelected = false
                else -> Unit
            }
        }
        val exportList = elements.filter { it !is BoxSelectItem }
        drawElements(canvas, exportList)
        savedSelected.forEach { (el, sel) ->
            when (el) {
                is TextItem -> el.isSelected = sel
                is ShapeItem -> el.isSelected = sel
                is NumberItem -> el.isSelected = sel
                else -> Unit
            }
        }
        return out
    }

    private fun drawElements(canvas: Canvas, list: List<Element>) {
        list.forEach { el ->
            when (el) {
                is Freehand -> drawFreehand(canvas, el)
                is ShapeItem -> drawShape(canvas, el)
                is TextItem -> drawTextItem(canvas, el)
                is NumberItem -> drawNumberItem(canvas, el)
                is BoxSelectItem -> drawBoxSelect(canvas, el)
            }
        }
    }

    private fun drawFreehand(canvas: Canvas, stroke: Freehand) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke.widthPx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (stroke.isEraser) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else if (stroke.isMosaic) {
                val shader = mosaicShader
                if (shader != null) {
                    this.shader = shader
                } else {
                    color = 0xAA888888.toInt()
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
            } else {
                color = stroke.color
            }
        }
        val path = buildSmoothedPath(stroke.points)
        canvas.drawPath(path, paint)
    }

    private fun buildSmoothedPath(points: List<Point>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val first = points.first()
        path.moveTo(first.x, first.y)
        if (points.size == 1) {
            path.lineTo(first.x + 0.1f, first.y + 0.1f)
            return path
        }
        var prev = first
        for (i in 1 until points.size) {
            val p = points[i]
            val mx = (prev.x + p.x) / 2f
            val my = (prev.y + p.y) / 2f
            if (i == 1) {
                path.lineTo(mx, my)
            } else {
                path.quadTo(prev.x, prev.y, mx, my)
            }
            prev = p
        }
        path.lineTo(points.last().x, points.last().y)
        return path
    }

    /** 任意图元的四角**屏幕坐标**（0=左上 1=右上 2=左下 3=右下）。 */
    private fun elementCornerPoints(dim: ElementDimensions): List<FloatArray> {
        val hw = dim.w / 2f
        val hh = dim.h / 2f
        val rad = Math.toRadians(dim.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        return listOf(-hw to -hh, hw to -hh, -hw to hh, hw to hh).map { (lx, ly) ->
            floatArrayOf(
                dim.cx + lx * cosR - ly * sinR,
                dim.cy + lx * sinR + ly * cosR,
            )
        }
    }

    /**
     * 形状四角的**屏幕坐标**（0=左上 1=右上 2=左下 3=右下）。
     *
     * 直接复用 [getElementDimensions] 的盒子尺寸——它与 `drawShape` 画选中框用的是同一份
     * `maxOf(width, 24dp) + 24dp`，所以极小形状时图标与命中区不会错位。
     */
    private fun shapeCornerPoints(item: ShapeItem): List<FloatArray> {
        val dim = getElementDimensions(item) ?: return emptyList()
        return elementCornerPoints(dim)
    }

    private fun drawShape(canvas: Canvas, item: ShapeItem) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color
            strokeWidth = item.widthPx
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        // 填充：默认透明（alpha=0 直接跳过），只在矩形/椭圆/三角形上生效。
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.fillColor
            style = Paint.Style.FILL
        }
        val hasFill = (item.fillColor ushr 24) != 0 &&
            (item.shape == ScreenDrawShape.RECTANGLE ||
                item.shape == ScreenDrawShape.OVAL ||
                item.shape == ScreenDrawShape.TRIANGLE)
        val w = item.width
        val h = item.height
        val pad = 12f * density
        val boxW = maxOf(w, 24f * density) + pad * 2f
        val boxH = maxOf(h, 24f * density) + pad * 2f

        canvas.save()
        canvas.translate(item.cx, item.cy)
        canvas.rotate(item.rotationDeg)

        when (item.shape) {
            ScreenDrawShape.RECTANGLE -> {
                if (hasFill) canvas.drawRect(-w / 2f, -h / 2f, w / 2f, h / 2f, fillPaint)
                canvas.drawRect(-w / 2f, -h / 2f, w / 2f, h / 2f, paint)
            }
            ScreenDrawShape.OVAL -> {
                val ovalRect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                if (hasFill) canvas.drawOval(ovalRect, fillPaint)
                canvas.drawOval(ovalRect, paint)
            }
            ScreenDrawShape.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(0f, -h / 2f)
                    lineTo(-w / 2f, h / 2f)
                    lineTo(w / 2f, h / 2f)
                    close()
                }
                if (hasFill) canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, paint)
            }
            ScreenDrawShape.LINE -> {
                canvas.drawLine(-w / 2f, 0f, w / 2f, 0f, paint)
            }
            ScreenDrawShape.DASHED_LINE -> {
                paint.pathEffect = DashPathEffect(floatArrayOf(14f * density / 2f, 10f * density / 2f), 0f)
                canvas.drawLine(-w / 2f, 0f, w / 2f, 0f, paint)
            }
            ScreenDrawShape.ARROW -> {
                canvas.drawLine(-w / 2f, 0f, w / 2f, 0f, paint)
                val head = 20f * density + item.widthPx
                val wing = 2.670353755551324
                val x1 = (w / 2f + cos(wing) * head).toFloat()
                val y1 = (sin(wing) * head).toFloat()
                val x2 = (w / 2f + cos(-wing) * head).toFloat()
                val y2 = (sin(-wing) * head).toFloat()
                val path = Path().apply {
                    moveTo(w / 2f, 0f)
                    lineTo(x1, y1)
                    moveTo(w / 2f, 0f)
                    lineTo(x2, y2)
                }
                canvas.drawPath(path, paint)
            }
        }

        if (item.isSelected) {
            drawSelectionBoxAndHandles(canvas, boxW, boxH)
        }
        canvas.restore()
    }

    /** 绘制文字图元（含选中状态虚线框、左上删除、右下缩放旋转手柄） */
    private fun drawTextItem(canvas: Canvas, item: TextItem) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color
            textSize = item.fontSizeSp * density
            textAlign = Paint.Align.CENTER
        }
        val (baseW, baseH) = getTextDimensions(item)
        val w = baseW
        val h = baseH

        canvas.save()
        canvas.translate(item.x, item.y)
        canvas.rotate(item.rotationDeg)
        // 变形缩放只作用在内容上；外框/手柄稍后按缩放后的尺寸单独画，避免图标被压扁。
        canvas.scale(item.scaleX, item.scaleY)

        // 背景底色：页面级「文字背景色」。透明时不画，保持历史观感。
        if (Color.alpha(item.backgroundColor) != 0) {
            val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.backgroundColor
            }
            val radius = 6f * density
            canvas.drawRoundRect(
                -w / 2f,
                -h / 2f,
                w / 2f,
                h / 2f,
                radius,
                radius,
                backgroundPaint,
            )
        }

        // 绘制文字
        val fontMetrics = textPaint.fontMetrics
        val textY = -(fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(item.text, 0f, textY, textPaint)

        canvas.restore()

        if (item.isSelected) {
            canvas.save()
            canvas.translate(item.x, item.y)
            canvas.rotate(item.rotationDeg)
            drawSelectionBoxAndHandles(canvas, w * item.scaleX, h * item.scaleY)
            canvas.restore()
        }
    }

    /** 绘制序号角标 */
    private fun drawNumberItem(canvas: Canvas, item: NumberItem) {
        val r = item.sizePx / 2f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = item.sizePx * 0.58f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val text = item.number.toString()
        val fm = textPaint.fontMetrics
        val ty = -(fm.ascent + fm.descent) / 2f

        canvas.save()
        canvas.translate(item.x, item.y)
        canvas.rotate(item.rotationDeg)

        when (item.style) {
            ScreenDrawNumberStyle.SOLID_CIRCLE -> {
                val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.color
                    style = Paint.Style.FILL
                    setShadowLayer(4f * density, 0f, 2f * density, 0x44000000)
                }
                canvas.drawCircle(0f, 0f, r, circlePaint)
                textPaint.color = Color.WHITE
                canvas.drawText(text, 0f, ty, textPaint)
            }
            ScreenDrawNumberStyle.HOLLOW_CIRCLE -> {
                val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.color
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f * density
                }
                canvas.drawCircle(0f, 0f, r, circlePaint)
                textPaint.color = item.color
                canvas.drawText(text, 0f, ty, textPaint)
            }
            ScreenDrawNumberStyle.PURE_NUMBER -> {
                textPaint.color = item.color
                canvas.drawText(text, 0f, ty, textPaint)
            }
        }

        if (item.isSelected) {
            val boxSize = item.sizePx + 16f * density
            drawSelectionBoxAndHandles(canvas, boxSize, boxSize)
        }
        canvas.restore()
    }

    /**
     * 图元（文字 / 序号）选中态：虚线外框 + 与形状**完全一致**的四角手柄。
     * 左上=删除、右上=旋转(含等比缩放)、左下=复制、右下=缩放。
     */
    private fun drawSelectionBoxAndHandles(canvas: Canvas, w: Float, h: Float) {
        val dashLen = 5f * density
        val boxRect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
        val darkDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1A1A1A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            pathEffect = DashPathEffect(floatArrayOf(dashLen, dashLen), 0f)
        }
        val whiteDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            pathEffect = DashPathEffect(floatArrayOf(dashLen, dashLen), dashLen)
        }
        canvas.drawRect(boxRect, darkDashPaint)
        canvas.drawRect(boxRect, whiteDashPaint)
        drawCornerHandles(canvas, w / 2f, h / 2f, 9f * density)
    }

    /** 四角手柄图标（形状/文字/序号共用，避免两份画法不一致）。 */
    private fun drawCornerHandles(canvas: Canvas, hw: Float, hh: Float, r: Float) {
        val handleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            setShadowLayer(2.5f * density, 0f, 1f * density, 0x33000000)
        }
        val handleBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x22000000
            style = Paint.Style.STROKE
            strokeWidth = 0.8f * density
        }
        val iconTint = 0xFF333333.toInt()
        val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconTint
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconTint
            style = Paint.Style.FILL
        }

        fun drawWhiteCircle(cx: Float, cy: Float) {
            canvas.drawCircle(cx, cy, r, handleBg)
            canvas.drawCircle(cx, cy, r, handleBorder)
        }

        // 左上：删除（白底 + 深灰 ×）
        drawWhiteCircle(-hw, -hh)
        val crossHalf = r * 0.36f
        canvas.drawLine(-hw - crossHalf, -hh - crossHalf, -hw + crossHalf, -hh + crossHalf, iconStroke)
        canvas.drawLine(-hw + crossHalf, -hh - crossHalf, -hw - crossHalf, -hh + crossHalf, iconStroke)

        // 右上：旋转（白底 + 深灰顺时针圆弧箭头）
        drawWhiteCircle(hw, -hh)
        val arcR = r * 0.44f
        canvas.drawArc(
            RectF(hw - arcR, -hh - arcR, hw + arcR, -hh + arcR),
            -25f,
            295f,
            false,
            iconStroke,
        )
        // 顺时针末端（12 点钟方向）朝右的实心小三角箭头
        val arrowTipX = hw + arcR * 0.42f
        val arrowMidY = -hh - arcR
        val arrowHalfH = r * 0.22f
        canvas.drawPath(
            Path().apply {
                moveTo(hw - r * 0.04f, arrowMidY - arrowHalfH)
                lineTo(hw - r * 0.04f, arrowMidY + arrowHalfH)
                lineTo(arrowTipX, arrowMidY)
                close()
            },
            iconFill,
        )

        // 左下：复制（白底 + 深灰圆角双卡片）
        drawWhiteCircle(-hw, hh)
        copyHandleDrawable?.let { drawable ->
            val halfIcon = (r * 0.68f).toInt().coerceAtLeast(1)
            val cx = (-hw).toInt()
            val cy = hh.toInt()
            drawable.setBounds(cx - halfIcon, cy - halfIcon, cx + halfIcon, cy + halfIcon)
            drawable.draw(canvas)
        }

        // 右下：缩放（白底 + 深灰斜向双箭头）
        drawWhiteCircle(hw, hh)
        val d = r * 0.38f
        val arm = r * 0.28f
        canvas.drawLine(hw - d, hh - d, hw + d, hh + d, iconStroke)
        canvas.drawLine(hw - d, hh - d + arm, hw - d, hh - d, iconStroke)
        canvas.drawLine(hw - d, hh - d, hw - d + arm, hh - d, iconStroke)
        canvas.drawLine(hw + d - arm, hh + d, hw + d, hh + d, iconStroke)
        canvas.drawLine(hw + d, hh + d, hw + d, hh + d - arm, iconStroke)
    }

    private data class ElementDimensions(
        val cx: Float,
        val cy: Float,
        val w: Float,
        val h: Float,
        val rotationDeg: Float,
    )

    private fun getElementDimensions(element: Element): ElementDimensions? {
        return when (element) {
            is TextItem -> {
                val (w, h) = getTextDimensions(element)
                ElementDimensions(
                    element.x,
                    element.y,
                    w * element.scaleX,
                    h * element.scaleY,
                    element.rotationDeg,
                )
            }
            is ShapeItem -> {
                val pad = 12f * density
                val w = maxOf(element.width, 24f * density) + pad * 2f
                val h = maxOf(element.height, 24f * density) + pad * 2f
                ElementDimensions(element.cx, element.cy, w, h, element.rotationDeg)
            }
            is NumberItem -> {
                val size = element.sizePx + 16f * density
                ElementDimensions(element.x, element.y, size, size, element.rotationDeg)
            }
            else -> null
        }
    }

    private fun getRotateScaleHandleCenter(dim: ElementDimensions): Point {
        val rad = Math.toRadians(dim.rotationDeg.toDouble())
        val lx = dim.w / 2f
        val ly = dim.h / 2f
        val gx = dim.cx + (lx * cos(rad) - ly * sin(rad)).toFloat()
        val gy = dim.cy + (lx * sin(rad) + ly * cos(rad)).toFloat()
        return Point(gx, gy)
    }

    private fun isPointInsideElement(element: Element, px: Float, py: Float): Boolean {
        val dim = getElementDimensions(element) ?: return false
        val rad = -Math.toRadians(dim.rotationDeg.toDouble())
        val dx = px - dim.cx
        val dy = py - dim.cy
        val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
        val hitPad = 14f * density
        val halfW = dim.w / 2f + hitPad
        val halfH = dim.h / 2f + hitPad
        return lx in -halfW..halfW && ly in -halfH..halfH
    }

    private fun getTextBounds(item: TextItem, textPaint: Paint): Rect {
        val bounds = Rect()
        textPaint.getTextBounds(item.text, 0, item.text.length, bounds)
        return bounds
    }

    private fun getTextDimensions(item: TextItem): Pair<Float, Float> {
        val p = Paint().apply { textSize = item.fontSizeSp * density }
        val bounds = Rect()
        p.getTextBounds(item.text, 0, item.text.length, bounds)
        val pad = 12f * density
        return (bounds.width() + pad * 2f) to (bounds.height() + pad * 2f)
    }

    /** 绘制框选聚焦矩形、暗化遮罩与边缘/边角拖动手柄 */
    private fun drawBoxSelect(canvas: Canvas, item: BoxSelectItem) {
        val rect = item.rect
        if (rect.width() <= 0 || rect.height() <= 0) return

        // 外部黑色半透明遮罩
        canvas.save()
        canvas.clipOutRect(rect)
        canvas.drawColor(0x99000000.toInt())
        canvas.restore()

        // 矩形高亮边框
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
        }
        canvas.drawRoundRect(rect, 4f * density, 4f * density, strokePaint)

        // 绘制四个角和四个边中点的控制手柄指示
        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(3f * density, 0f, 1f * density, 0x66000000)
        }
        val handleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        val dotR = 5f * density
        val corners = listOf(
            Point(rect.left, rect.top),
            Point(rect.right, rect.top),
            Point(rect.left, rect.bottom),
            Point(rect.right, rect.bottom),
        )
        corners.forEach { c ->
            canvas.drawCircle(c.x, c.y, dotR, handlePaint)
            canvas.drawCircle(c.x, c.y, dotR, handleBorderPaint)
        }

        // 边框中点手柄小药丸
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(2f * density, 0f, 1f * density, 0x55000000)
        }
        val midX = (rect.left + rect.right) / 2f
        val midY = (rect.top + rect.bottom) / 2f
        val pillLen = 14f * density
        val pillThick = 3f * density
        // 上下边中点
        canvas.drawRoundRect(RectF(midX - pillLen / 2, rect.top - pillThick / 2, midX + pillLen / 2, rect.top + pillThick / 2), 2f * density, 2f * density, pillPaint)
        canvas.drawRoundRect(RectF(midX - pillLen / 2, rect.bottom - pillThick / 2, midX + pillLen / 2, rect.bottom + pillThick / 2), 2f * density, 2f * density, pillPaint)
        // 左右边中点
        canvas.drawRoundRect(RectF(rect.left - pillThick / 2, midY - pillLen / 2, rect.left + pillThick / 2, midY + pillLen / 2), 2f * density, 2f * density, pillPaint)
        canvas.drawRoundRect(RectF(rect.right - pillThick / 2, midY - pillLen / 2, rect.right + pillThick / 2, midY + pillLen / 2), 2f * density, 2f * density, pillPaint)

        // 右下角关闭按钮 (✕)
        val btnCenter = getBoxSelectCloseButtonCenter(rect)
        val btnR = 14f * density
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(4f * density, 0f, 2f * density, 0x55000000)
        }
        canvas.drawCircle(btnCenter.x, btnCenter.y, btnR, bgPaint)
        val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF222222.toInt()
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        val cr = 5f * density
        canvas.drawLine(btnCenter.x - cr, btnCenter.y - cr, btnCenter.x + cr, btnCenter.y + cr, crossPaint)
        canvas.drawLine(btnCenter.x + cr, btnCenter.y - cr, btnCenter.x - cr, btnCenter.y + cr, crossPaint)
    }

    private fun getBoxSelectCloseButtonCenter(rect: RectF): Point {
        val offset = 22f * density
        val x = (rect.right + offset).coerceAtMost(width - 20f * density)
        val y = (rect.bottom + offset).coerceAtMost(height - 20f * density)
        return Point(x, y)
    }

    /** 激光笔光晕层绘制 */
    private fun drawLaser(canvas: Canvas, stroke: LaserStroke, now: Long) {
        if (stroke.points.isEmpty()) return
        val age = now - stroke.createdAt
        if (age >= LASER_LIFETIME_MS) return
        val fade = (1f - age / LASER_LIFETIME_MS.toFloat()).coerceIn(0f, 1f)
        val points = stroke.points
        if (points.size == 1) {
            val p = points[0]
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color
                alpha = (fade * 255).toInt()
            }
            canvas.drawCircle(p.x, p.y, stroke.widthPx, paint)
            return
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = buildSmoothedPath(points)

        paint.color = stroke.color
        paint.strokeWidth = stroke.widthPx * 2.8f
        paint.alpha = (0.22f * fade * 255).toInt()
        canvas.drawPath(path, paint)

        paint.strokeWidth = stroke.widthPx * 1.4f
        paint.alpha = (0.75f * fade * 255).toInt()
        canvas.drawPath(path, paint)

        paint.color = Color.WHITE
        paint.strokeWidth = stroke.widthPx * 0.5f
        paint.alpha = (0.95f * fade * 255).toInt()
        canvas.drawPath(path, paint)
    }

    /** 离开窗口时把这层模糊位图还掉：它跟着绘制会话走，没必要等 GC 才释放一屏大小的 native 内存。 */
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        backgroundBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
        backgroundBlurBitmap = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val DEFAULT_COLOR = 0xFFFF3B30.toInt()
        private const val LASER_LIFETIME_MS = 1200L
    }
}

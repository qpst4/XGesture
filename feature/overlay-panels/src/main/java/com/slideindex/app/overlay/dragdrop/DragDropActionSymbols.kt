package com.slideindex.app.overlay.dragdrop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 流转栏「内置操作」的图标集。
 *
 * 全部是**手绘的等粗描边图标**（1.8 单位、圆头圆角），24 视口：
 * - 与旧版混用的 `Icons.Outlined.*` 明显不同：笔画更粗、端点更圆、几何简化；
 * - 同一套笔画宽度 → 一排看过去不再"有的细有的糊"。
 *
 * 只用几何图元（直线 / 圆 / 圆角矩形），不依赖字形表，`get()` 永远拿得到。
 */
internal object DragDropActionSymbols {

    private const val SW = 1.8f

    private fun build(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = "Action$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = SW,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    /** 分词：两段文字 + 中间一条分割线。 */
    private val segment = build("Segment") {
        moveTo(3.5f, 7f); lineTo(13f, 7f)
        moveTo(3.5f, 12f); lineTo(10f, 12f)
        moveTo(3.5f, 17f); lineTo(11.5f, 17f)
        moveTo(16f, 5.5f); lineTo(16f, 18.5f)
        moveTo(19f, 5.5f); lineTo(19f, 18.5f)
    }

    /** 钉住：图钉（圆头 + 针脚）。 */
    private val pin = build("Pin") {
        moveTo(12f, 3.5f)
        lineTo(12f, 14.5f)
        moveTo(7.5f, 8f); lineTo(16.5f, 8f)
        moveTo(9.5f, 8f); lineTo(9.5f, 13.5f)
        moveTo(14.5f, 8f); lineTo(14.5f, 13.5f)
        moveTo(6.5f, 13.5f); lineTo(17.5f, 13.5f)
        moveTo(12f, 14.5f); lineTo(12f, 20.5f)
    }

    /** 搜索：圆 + 斜柄。 */
    private val search = build("Search") {
        moveTo(10.5f, 4f)
        arcTo(6.5f, 6.5f, 0f, true, true, 10.5f, 17f)
        arcTo(6.5f, 6.5f, 0f, true, true, 10.5f, 4f)
        moveTo(15.4f, 15.4f); lineTo(20.5f, 20.5f)
    }

    /** 复制：两个圆角方框。 */
    private val copy = build("Copy") {
        moveTo(8.5f, 8.5f)
        lineTo(19f, 8.5f)
        lineTo(19f, 19f)
        lineTo(8.5f, 19f)
        close()
        moveTo(15.5f, 8.5f); lineTo(15.5f, 5f); lineTo(5f, 5f); lineTo(5f, 15.5f); lineTo(8.5f, 15.5f)
    }

    /** 翻译：文 + A + 双向箭头。 */
    private val translate = build("Translate") {
        moveTo(4f, 6.5f); lineTo(12f, 6.5f)
        moveTo(8f, 4.5f); lineTo(8f, 6.5f)
        moveTo(10.5f, 6.5f); lineTo(6.5f, 14f)
        moveTo(5.5f, 11f); lineTo(9.5f, 14f)
        moveTo(13f, 13f); lineTo(16.5f, 20f)
        moveTo(20f, 13f); lineTo(16.5f, 20f)
        moveTo(14.2f, 17.6f); lineTo(18.8f, 17.6f)
    }

    /** 分享：三点 + 连线。 */
    private val share = build("Share") {
        moveTo(17.5f, 5.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 10.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 5.5f)
        moveTo(6.5f, 9.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 6.5f, 14.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 6.5f, 9.5f)
        moveTo(17.5f, 13.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 18.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 13.5f)
        moveTo(8.8f, 11f); lineTo(15.3f, 8f)
        moveTo(8.8f, 13f); lineTo(15.3f, 16f)
    }

    /** 保存：托盘 + 下箭头。 */
    private val save = build("Save") {
        moveTo(4.5f, 15.5f); lineTo(4.5f, 19f); lineTo(19.5f, 19f); lineTo(19.5f, 15.5f)
        moveTo(12f, 4f); lineTo(12f, 13.5f)
        moveTo(8f, 9.8f); lineTo(12f, 13.8f); lineTo(16f, 9.8f)
    }

    /** 以图搜图：相框 + 放大镜。 */
    private val imageSearch = build("ImageSearch") {
        moveTo(4f, 5.5f); lineTo(15f, 5.5f); lineTo(15f, 12f)
        moveTo(4f, 5.5f); lineTo(4f, 18f); lineTo(13.5f, 18f)
        moveTo(5.5f, 15.5f); lineTo(9f, 11.5f); lineTo(12f, 14.5f)
        moveTo(14.2f, 13.2f)
        arcTo(3.3f, 3.3f, 0f, true, true, 14.2f, 19.8f)
        arcTo(3.3f, 3.3f, 0f, true, true, 14.2f, 13.2f)
        moveTo(17.1f, 18.4f); lineTo(20.5f, 21.5f)
    }

    /** 图片编辑：相框（左上两边 + 内景）+ 斜放的铅笔。 */
    private val edit = build("Edit") {
        moveTo(3.6f, 5.2f); lineTo(14.6f, 5.2f)
        moveTo(3.6f, 5.2f); lineTo(3.6f, 17.4f); lineTo(10.2f, 17.4f)
        moveTo(5.6f, 15.2f); lineTo(8.6f, 11.4f); lineTo(11.2f, 14.2f)
        moveTo(12.3f, 19.9f); lineTo(13.0f, 16.3f); lineTo(18.8f, 10.5f)
        lineTo(20.5f, 12.2f); lineTo(14.7f, 18.0f); lineTo(12.3f, 19.9f)
    }

    private val icons: Map<String, ImageVector> = mapOf(
        "TextFields" to segment,
        "PushPin" to pin,
        "Search" to search,
        "ContentCopy" to copy,
        "Translate" to translate,
        "Share" to share,
        "Save" to save,
        "ImageSearch" to imageSearch,
        "Image" to imageSearch,
        "ContentPaste" to copy,
        "Edit" to edit,
        "EditImage" to edit,
    )

    fun get(name: String): ImageVector? = icons[name]
}

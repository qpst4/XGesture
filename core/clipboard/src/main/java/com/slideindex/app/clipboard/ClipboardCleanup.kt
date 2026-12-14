package com.slideindex.app.clipboard

/**
 * 清理面板的**类型**维度。
 *
 * 刻意只覆盖上游既有、且 SQL 侧可精确判定的四类（与 `ClipboardHistoryFilter` 的语义一致）：
 * - [IMAGE]：`has_image = 1`；
 * - [FILE]：无图且 `entry_type = 'URI'`；
 * - [LINK]：无图、`TEXT` / `HTML` 且**整条内容就是一条链接**；
 * - [TEXT]：以上都不是（纯文本、验证码、富文本 HTML、`intent://` 等）。
 *
 * 四类**互斥且穷尽**：任意一条记录落在且只落在一类里，四类之和 = 全部条目。
 * 这样面板上的条数就是真实条数，不会出现「显示 12 条、实际删 30 条」。
 *
 * 刻意**不做**的：单列「验证码」。它的判定是纯数字正则（只在内存里跑），
 * SQL 无法精确表达；清理面板最怕计数失真，所以并入 [TEXT]。
 */
enum class ClipboardCleanupType {
    IMAGE,
    FILE,
    LINK,
    TEXT,
}

/**
 * 清理的**范围**维度（与类型正交）。
 *
 * 收藏的判定只看 DB 的 `starred` 列（当前版本收藏已经落库，是唯一真相）。
 */
enum class ClipboardCleanupScope {
    /** 未收藏。 */
    UNSTARRED,

    /** 已收藏。 */
    STARRED,

    /** 全部。 */
    ALL,
}

/**
 * 清理预览：命中条数与占用的**正文/元数据字节**。
 *
 * 字节只统计 `entry_json`（不含图片文件）：图片文件要额外查文件名再 `File.length()`，
 * 慢且容易与实际删除量对不上，面板文案里会写明「不含图片」。
 */
data class ClipboardCleanupPreview(
    val count: Int,
    val jsonBytes: Long,
)

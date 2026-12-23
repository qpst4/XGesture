package com.slideindex.app.settings

/**
 * 应用内可选主题种子色（ARGB）。
 *
 * 19 个旧 Material Design 调色板的 500 号色（官方值），外加 Box 的 Rose。
 * M3 会以它们为种子重新生成整套配色。
 */
object ThemeSeedColors {
    data class Entry(
        val argb: Int,
        val labelResName: String,
    )

    val presets: List<Int> = listOf(
        0xFFF44336.toInt(), // Red 500
        0xFFE91E63.toInt(), // Pink 500
        0xFF9C27B0.toInt(), // Purple 500
        0xFF673AB7.toInt(), // Deep Purple 500
        0xFF3F51B5.toInt(), // Indigo 500
        0xFF2196F3.toInt(), // Blue 500
        0xFF03A9F4.toInt(), // Light Blue 500
        0xFF00BCD4.toInt(), // Cyan 500
        0xFF009688.toInt(), // Teal 500
        0xFF4CAF50.toInt(), // Green 500
        0xFF8BC34A.toInt(), // Light Green 500
        0xFFCDDC39.toInt(), // Lime 500
        0xFFFFEB3B.toInt(), // Yellow 500
        0xFFFFC107.toInt(), // Amber 500
        0xFFFF9800.toInt(), // Orange 500
        0xFFFF5722.toInt(), // Deep Orange 500
        0xFF795548.toInt(), // Brown 500
        0xFF9E9E9E.toInt(), // Grey 500
        0xFF607D8B.toInt(), // Blue Grey 500
        0xFFFF9CA8.toInt(), // Rose（Box 自定义色）
    )

    fun normalize(argb: Int): Int =
        presets.firstOrNull { it == argb } ?: presets.first()
}

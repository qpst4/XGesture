package com.slideindex.app.textediting

import android.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Cut
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Redo
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

/** Miuix 符号是 Compose 的填充型 VariableSymbol，转成原生 Canvas 能直接画的路径。 */
internal data class NativeVectorIcon(
    val path: Path,
    val viewportWidth: Float,
    val viewportHeight: Float,
)

internal object MiuixIconPaths {
    val paste: NativeVectorIcon by lazy {
        native(MiuixIcons.Symbol.Paste.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp))
    }
    val copy: NativeVectorIcon by lazy {
        native(MiuixIcons.Symbol.Copy.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp))
    }
    val cut: NativeVectorIcon by lazy {
        native(MiuixIcons.Symbol.Cut.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp))
    }
    val undo: NativeVectorIcon by lazy {
        native(MiuixIcons.Symbol.Undo.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp))
    }
    val redo: NativeVectorIcon by lazy {
        native(MiuixIcons.Symbol.Redo.toImageVector(weight = SymbolWeights.Normal, defaultSize = 24.dp))
    }

    private fun native(vector: ImageVector): NativeVectorIcon {
        val composePath = ComposePath().apply {
            fillType = PathFillType.NonZero
            vector.root.forEach { node ->
                if (node is VectorPath) addPath(node.pathData.toPath())
            }
        }
        return NativeVectorIcon(
            path = composePath.asAndroidPath(),
            viewportWidth = vector.viewportWidth,
            viewportHeight = vector.viewportHeight,
        )
    }
}

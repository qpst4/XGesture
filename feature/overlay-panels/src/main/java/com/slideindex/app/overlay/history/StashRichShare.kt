package com.slideindex.app.overlay.history

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.slideindex.app.overlay.share.ShareSheetLauncher
import com.slideindex.app.overlay.share.ShareSheetPayload
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 闪念富笔记（图文/语音）的整条分享。
 *
 * 旧链路按“单张截图”或“纯文本”发送，图片一多就只剩当前/第一张（issue #132）。
 * 这里把全部图片写进现有 FileProvider 白名单目录，再和整条导出文本一起交给内置分享面板。
 * 个别目标不接收图文混排时会忽略 EXTRA_TEXT，这是系统分享协议的限制；但至少不会再丢附件。
 */
internal object StashRichShare {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SHARE_CACHE_DIR = "float_ball_share"

    fun shareAsync(
        context: Context,
        text: String,
        imageFileNames: List<String>,
        loadBitmap: (String) -> Bitmap?,
        dismissSource: (() -> Unit)?,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val images = imageFileNames.mapNotNull { name ->
                runCatching { loadBitmap(name) }.getOrNull()
            }
            val uris = images.mapIndexedNotNull { index, bitmap ->
                runCatching {
                    createShareUri(appContext, bitmap, index)
                }.getOrNull()
            }
            images.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
            withContext(Dispatchers.Main.immediate) {
                when {
                    uris.isNotEmpty() -> ShareSheetLauncher.share(
                        context = appContext,
                        payload = ShareSheetPayload.Rich(text = text, uris = uris),
                        dismissSource = dismissSource,
                    )
                    text.isNotBlank() -> ShareSheetLauncher.share(
                        context = appContext,
                        payload = ShareSheetPayload.Text(text),
                        dismissSource = dismissSource,
                    )
                }
            }
        }
    }

    private fun createShareUri(context: Context, bitmap: Bitmap, index: Int): Uri {
        val dir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "rich_share_${System.currentTimeMillis()}_$index.png")
        FileOutputStream(file).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "png compress failed" }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}

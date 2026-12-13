package com.slideindex.app.clipboardoverlay

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.TextUtils
import com.slideindex.app.R
import com.slideindex.app.imageeditor.ImageEditorLaunchCache
import com.slideindex.app.imageeditor.SlideIndexImageEditorActivity
import com.slideindex.app.overlay.share.ShareSheetPayload
import com.slideindex.app.util.resolveActivityCompat

internal object ClipboardOverlayIntents {
    private const val GMS_PACKAGE = "com.google.android.gms"
    private const val EXTRA_EDIT_SOURCE = "edit_source"
    private const val EDIT_SOURCE_CLIPBOARD = "clipboard"

    fun getTextEditorIntent(context: Context, text: CharSequence?): Intent {
        return Intent(context, ClipboardOverlayEditTextActivity::class.java).apply {
            putExtra(ClipboardOverlayEditTextActivity.EXTRA_TEXT, text?.toString().orEmpty())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
    }

    /**
     * 把剪贴板条目转成内置分享面板的载荷；条目为空/空白时返回 null（调用方据此直接收起浮窗）。
     *
     * 以前这里直接返回一条 `createChooser` Intent，从剪贴板浮窗发起分享时会被自家浮层盖住。
     */
    fun sharePayload(context: Context, clipData: ClipData): ShareSheetPayload? {
        val item = if (clipData.itemCount > 0) clipData.getItemAt(0) else return null
        val uri = item.uri
        if (uri != null) {
            val mime = clipData.description.getMimeType(0) ?: "image/*"
            return ShareSheetPayload.Image(uri = uri, mimeType = mime)
        }
        val text = item.coerceToText(context)?.toString().orEmpty()
        if (text.isBlank()) return null
        return ShareSheetPayload.Text(text)
    }

    /**
     * 「发送到附近设备」：用 `ACTION_SEND` 直接指向 GMS 的快速分享，发送页会带着内容打开。
     *
     * 之前用的是 `android.intent.action.REMOTE_COPY`，那个入口现在只把用户丢到「快速分享」
     * 主界面（“选择要分享的文件/未选择”），点了等于没反应；`ACTION_SEND` + `setPackage`
     * 才是“预选快速分享”的可用路径（真机验证过文本/图片都能带过去）。
     *
     * 解析不到（GMS 未装/被禁）时返回 null，由调用方隐藏按钮。
     */
    fun resolveNearbyShareIntent(context: Context, clipData: ClipData): Intent? {
        val item = if (clipData.itemCount > 0) clipData.getItemAt(0) else return null
        val uri = item.uri
        val send = if (uri != null) {
            val mime = clipData.description.getMimeType(0) ?: "image/*"
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val text = item.coerceToText(context)?.toString().orEmpty()
            if (text.isBlank()) return null
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
        }
        send.setPackage(GMS_PACKAGE)
        send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return send.takeIf { context.packageManager.resolveActivityCompat(it) != null }
    }

    fun getImageEditIntent(uri: Uri, context: Context): Intent {
        val editorPackage = context.getString(R.string.clipboard_overlay_screenshot_editor)
        val editIntent = Intent(Intent.ACTION_EDIT)
        if (!TextUtils.isEmpty(editorPackage)) {
            editIntent.component = ComponentName.unflattenFromString(editorPackage)
        }
        editIntent.setDataAndType(uri, "image/*")
        editIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        editIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        editIntent.putExtra(EXTRA_EDIT_SOURCE, EDIT_SOURCE_CLIPBOARD)
        return editIntent
    }

    fun launchBuiltinImageEditor(context: Context, bitmap: android.graphics.Bitmap) {
        val editorPath = ImageEditorLaunchCache.put(context, bitmap)
        SlideIndexImageEditorActivity.launch(context, editorPath)
    }
}

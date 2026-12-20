package com.slideindex.app.widget.component

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

private const val TAG = "HotNewsOpen"

/**
 * 按「单击动作」设置打开一条热点资讯：内置详情页或系统浏览器。
 *
 * 返回 true 仅表示 startActivity 调用成功；宿主据此决定是否收起自己，失败时保持原样。
 * 收起宿主是调用方的职责：悬浮窗与面板拆解 ComposeView 的时机各不相同。
 */
internal fun openHotNewsItem(context: Context, item: HotItem): Boolean {
    val intent = if (HotNewsPrefs.openInApp(context)) {
        HotNewsDetailActivity.intent(context, item)
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(intent) }
        .onFailure {
            Log.w(TAG, "startActivity failed: action=${intent.action} component=${intent.component}", it)
        }
        .isSuccess
}

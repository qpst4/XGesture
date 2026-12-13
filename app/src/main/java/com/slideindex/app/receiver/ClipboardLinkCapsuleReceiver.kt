package com.slideindex.app.receiver

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardAccess
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardEntryType
import com.slideindex.app.clipboardoverlay.ClipboardLinkPickerOverlay
import com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkActivityNotification
import com.slideindex.app.util.AppProcess

/**
 * 剪贴板链接「实时活动」通知上的两个按钮：
 * - [ACTION_SHOW_PICKER]：多链接时点开 / 点「进入选择」→ 弹项目里既有的链接选择面板；
 * - [ACTION_COPY]：把链接（或全部链接）写回剪贴板。
 *
 * 为什么用广播而不是 Activity：通知的内容点击在 Android 12+ 不允许 trampoline（先起广播/服务
 * 再拉起 Activity），但「只弹一个悬浮窗」不是启动 Activity，所以多链接选择可以直接从广播里弹。
 * 单链接跳转仍然交给 [com.slideindex.app.link.LinkDispatcherActivity]（真正的 Activity）。
 *
 * 复制走 [ClipboardAccess.repository.noteOutgoingWrite] 登记，否则监听会把这次写入又当成一次
 * 用户复制，多出一条历史（与 [com.slideindex.app.clipboard.ClipboardWriter] 同一套约定）。
 */
class ClipboardLinkCapsuleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SHOW_PICKER -> {
                val urls = intent.getStringArrayListExtra(EXTRA_URLS).orEmpty()
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .distinct()
                ClipboardLinkActivityNotification.dismiss(context)
                if (urls.isNotEmpty()) {
                    ClipboardLinkPickerOverlay.show(context, urls)
                }
            }

            ACTION_COPY -> {
                val text = intent.getStringExtra(EXTRA_TEXT)
                if (text.isNullOrBlank()) return
                copyToClipboard(context, text)
                ClipboardLinkActivityNotification.dismiss(context)
            }
        }
    }

    private fun copyToClipboard(context: Context, text: String) {
        // 只有主进程有剪贴板宿主；旁支进程收到这条广播时不要写（会拿不到正确的剪贴板服务）。
        if (!AppProcess.isMain) return
        val entry = ClipboardEntry(
            id = "capsule-copy-${System.currentTimeMillis()}",
            type = ClipboardEntryType.TEXT,
            text = text,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        // 先登记 outgoing write，再写剪贴板：顺序反了监听可能抢在登记前收到事件。
        runCatching { ClipboardAccess.repository?.noteOutgoingWrite(entry) }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val copied = runCatching {
            clipboard?.setPrimaryClip(ClipData.newPlainText("link", text))
            clipboard != null
        }.getOrDefault(false)
        if (copied) {
            Toast.makeText(context, R.string.clipboard_link_capsule_copied, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_SHOW_PICKER = "com.slideindex.app.action.CLIPBOARD_LINK_SHOW_PICKER"
        const val ACTION_COPY = "com.slideindex.app.action.CLIPBOARD_LINK_COPY"
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_TEXT = "text"

        fun showPickerIntent(context: Context, urls: List<String>): Intent =
            Intent(context, ClipboardLinkCapsuleReceiver::class.java).apply {
                action = ACTION_SHOW_PICKER
                putStringArrayListExtra(EXTRA_URLS, ArrayList(urls))
            }

        fun copyIntent(context: Context, text: String): Intent =
            Intent(context, ClipboardLinkCapsuleReceiver::class.java).apply {
                action = ACTION_COPY
                putExtra(EXTRA_TEXT, text)
            }
    }
}

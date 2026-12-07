package com.slideindex.app.service

import android.content.Context
import android.content.Intent
import com.slideindex.app.overlay.PanelSide

/**
 * Opens the quick-launcher add picker in a transparent [Activity] so the Miuix page
 * (settings-style scaffold, list scrolling) uses the normal window touch pipeline.
 *
 * The Activity hosts the **same** pages as the settings entry
 * (`QuickLauncherAddFlowScreen` + `ExtensionSettingsViewModel`); this trampoline only
 * tracks the "add flow active" lifecycle so the overlay panel can hide/resume.
 */
object QuickLauncherAddTrampoline {
    /**
     * 本次添加流程的令牌；0 = 没有在途流程。
     *
     * 用令牌而不是单个布尔：添加页可能是**在后台存活的旧实例**（用户按 Home 离开时 Activity
     * 只 stop 不 destroy），用户再点「＋」会起新的一轮；旧实例之后被销毁时不能把新一轮的回调
     * 清掉（旧实现只有一个 `active`，旧实例的 `onDestroy` 会把新一轮的状态一起覆盖）。
     */
    @Volatile
    private var activeToken: Long = 0L

    /**
     * 当前这次流程的添加页是否**真的在前台**（`onResume` ~ `onPause`）。
     *
     * 浮层侧只该按这个判"添加页挡在前面"：[activeToken] 在用户按 Home 之后还会一直挂着，
     * 拿它当判据会让快速启动器面板"没有顶栏、返回键无效、+ 点不动"（真机复现路径：
     * 面板里点「＋」→ 添加页 → Home → 再划出面板）。
     */
    @Volatile
    private var addPageInFront = false

    private var nextToken: Long = 0L
    private var onPrepare: (() -> Unit)? = null
    private var onDismiss: (() -> Unit)? = null

    /** 是否有在途流程（**不代表**添加页在前台，见 [isAddPageInFront]）。 */
    fun isActive(): Boolean = activeToken != 0L

    /** 添加页是否真的挡在前面。浮层的顶栏 / 返回键 / 焦点都只认这个。 */
    fun isAddPageInFront(): Boolean = activeToken != 0L && addPageInFront

    /**
     * 打开透明 Activity 的添加入口。
     *
     * @return true = Activity 已在途；false = 启动失败（OEM 后台启动限制等），
     *   调用方应回退到浮层 sheet。失败时也会走一次 [onDismiss]，让面板恢复。
     */
    fun launch(
        context: Context,
        panelId: String,
        panelSide: PanelSide,
        onPrepare: () -> Unit,
        onDismiss: () -> Unit,
    ): Boolean {
        cancelPending()
        val token = synchronized(this) { ++nextToken }
        activeToken = token
        this.onPrepare = onPrepare
        this.onDismiss = onDismiss
        onPrepare()
        return runCatching {
            context.startActivity(
                QuickLauncherAddTrampolineActivity.createIntent(
                    context = context,
                    panelId = panelId,
                    panelSide = panelSide,
                    flowToken = token,
                )
            )
        }.fold(
            onSuccess = { true },
            onFailure = {
                deliverDismiss(token)
                false
            },
        )
    }

    /** 添加页自己的生命周期上报：只有当前这一轮才作数。 */
    fun onAddPageResumed(flowToken: Long) {
        if (flowToken != 0L && flowToken == activeToken) addPageInFront = true
    }

    fun onAddPagePaused(flowToken: Long) {
        if (flowToken != 0L && flowToken == activeToken) addPageInFront = false
    }

    /**
     * 结束**指定的那一轮**流程。
     *
     * 令牌不匹配（旧实例迟到的 onDestroy）直接忽略，不能把新一轮的回调一起清掉。
     */
    internal fun deliverDismiss(flowToken: Long) {
        if (flowToken == 0L || flowToken != activeToken) return
        activeToken = 0L
        addPageInFront = false
        val dismiss = onDismiss
        clearCallbacks()
        dismiss?.invoke()
    }

    fun cancelPending() {
        activeToken = 0L
        addPageInFront = false
        clearCallbacks()
    }

    private fun clearCallbacks() {
        onPrepare = null
        onDismiss = null
    }
}

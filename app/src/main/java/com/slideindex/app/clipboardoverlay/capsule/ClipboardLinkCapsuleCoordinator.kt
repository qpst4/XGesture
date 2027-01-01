package com.slideindex.app.clipboardoverlay.capsule

import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardPayload
import com.slideindex.app.clipboard.ClipboardEntryType
import com.slideindex.app.clipboardoverlay.ClipboardLinkPickerOverlay
import com.slideindex.app.link.BrowserSelectorActivity
import com.slideindex.app.link.LinkDispatchResult
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkDispatcher
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.link.LinkRuleClipboardContent
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.link.RuleClipboardEchoGuard
import com.slideindex.app.overlay.pickresult.PickResultUrl
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ClipboardLinkCapsuleLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 剪贴板链接悬浮胶囊的编排层（对应 LinkGo-X `ClipboardHandler` 里 `process` / `show*UrlCapsule` 那段）。
 *
 * 链路：剪贴板入库 → 提取 URL → 本地快预测目标应用 → 弹胶囊 + 实时活动通知 → 后台深度解析短链 →
 * 原地刷新胶囊与通知 → 点击直达 / 下滑小窗 / 汇总进链接选择。
 *
 * 与「已复制」预览浮窗**互不取代**：两条反馈各由自己的开关控制，同一次复制可以同时出现。
 */
internal object ClipboardLinkCapsuleCoordinator {

    private const val TAG = "ClipboardLinkCapsule"

    /** 同一段文本的重复回调去重窗口：剪贴板多通道（Shizuku / LSPosed / 无障碍）会重复回调。 */
    private const val DEDUP_WINDOW_MS = 2_500L

    /** 深解析超时：短链服务不响应时不能让胶囊一直转圈。 */
    private const val DEEP_RESOLVE_TIMEOUT_MS = 4_000L

    /** 新旧路径各自独立的请求序号与去重状态。 */
    private val modeState = ClipboardLinkCapsuleModeState()
    private val echoGuard = RuleClipboardEchoGuard()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * 一次剪贴板入库后的链接反馈入口。
     *
     * [settings] 必须是调用方当场读到的快照（0ms 同步读，链路里不要再回读 DataStore）。
     */
    fun onClipboardCaptured(
        context: Context,
        payload: ClipboardPayload,
        settings: AppSettings,
    ) {
        if (!settings.clipboardLinkCapsuleEnabled) return
        val text = payload.text.trim()
        if (text.isEmpty()) return
        if (echoGuard.shouldSuppress(text)) return
        val releasePickMode = settings.releasePickPathEnabled()
        if (!acceptText(text, releasePickMode)) return
        val request = nextRequestSerial(releasePickMode)
        val appContext = context.applicationContext
        scope.launch {
            showForText(
                appContext,
                text,
                settings,
                allowTextRules = payload.type == ClipboardEntryType.TEXT,
                sourcePackage = payload.sourcePackage.orEmpty(),
                request = request,
                releasePickMode = releasePickMode,
            )
        }
    }

    /**
     * 「长按文本触发」入口：与剪贴板共用同一套规则匹配/胶囊，但来源不同，
     * 点击规则胶囊时按规则本身的配置执行（写剪贴板不区分触发来源）。
     */
    fun onLongPressText(
        context: Context,
        text: String,
        sourcePackage: String?,
        settings: AppSettings,
    ) {
        if (!settings.clipboardLinkCapsuleEnabled) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (!acceptText(trimmed, releasePickMode = false)) return
        val request = nextRequestSerial(releasePickMode = false)
        val appContext = context.applicationContext
        scope.launch {
            showForText(
                appContext,
                trimmed,
                settings,
                allowTextRules = true,
                sourcePackage = sourcePackage.orEmpty(),
                request = request,
            )
        }
    }

    /**
     * 「长按文本触发」并返回本次是否弹出了胶囊（需在主线程调用）。
     *
     * 供全局长按「松手取词」做优先级判定：命中链接/文本规则就弹胶囊并返回 true，
     * 调用方据此不再弹取词面板；未命中返回 false，由调用方继续走取词。
     */
    suspend fun tryLongPressCapsule(
        context: Context,
        text: String,
        sourcePackage: String?,
        settings: AppSettings,
    ): Boolean {
        if (!settings.clipboardLinkCapsuleEnabled) return false
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        // 长按只由全局长按单通道触发，不做去重拒绝（同一链接连续长按应次次弹胶囊）；
        // 仍记下文本，避免随后同文本的剪贴板回调再弹一遍。
        recordHandledText(trimmed, releasePickMode = true)
        val request = nextRequestSerial(releasePickMode = true)
        return showForText(
            context.applicationContext,
            trimmed,
            settings,
            allowTextRules = true,
            sourcePackage = sourcePackage.orEmpty(),
            request = request,
            releasePickMode = true,
        )
    }

    private fun AppSettings.releasePickPathEnabled(): Boolean =
        dragDropFlowEnabled &&
            dragDropFlowGlobalPressEnabled &&
            dragDropFlowGlobalPressReleasePick

    private fun nextRequestSerial(releasePickMode: Boolean): Long =
        modeState.nextRequest(releasePickMode)

    private fun acceptText(text: String, releasePickMode: Boolean): Boolean {
        return modeState.acceptText(
            textHash = text.hashCode(),
            nowMs = SystemClock.elapsedRealtime(),
            releasePickMode = releasePickMode,
            dedupWindowMs = DEDUP_WINDOW_MS,
        )
    }

    private fun recordHandledText(text: String, releasePickMode: Boolean) {
        modeState.recordHandledText(
            textHash = text.hashCode(),
            nowMs = SystemClock.elapsedRealtime(),
            releasePickMode = releasePickMode,
        )
    }

    private fun isCurrent(request: Long, releasePickMode: Boolean): Boolean =
        modeState.isCurrent(request, releasePickMode)

    /**
     * 匹配并弹出胶囊；返回值表示是否真的弹出了胶囊。
     *
     * [releasePickMode] 只在全局长按「松手取词」启用时传入：此时通知、短链深解析等后续工作
     * 要异步执行，好让调用方立刻拿到「是否弹出胶囊」做取词取舍；默认 false 时保持旧入口的
     * 同步时序不变。
     */
    private suspend fun showForText(
        appContext: Context,
        text: String,
        settings: AppSettings,
        allowTextRules: Boolean,
        sourcePackage: String,
        request: Long,
        releasePickMode: Boolean = false,
    ): Boolean {
        val urls = withContext(Dispatchers.Default) {
            runCatching { PickResultUrl.extractOpenableUrls(text) }.getOrDefault(emptyList())
        }.map(String::trim).filter(String::isNotEmpty).distinct()
        if (urls.isNotEmpty()) {
            Log.i(TAG, "[URL-EXTRACTED] count=${urls.size} first=${urls.first().take(64)}")
        }

        val manualLabel = appContext.getString(R.string.clipboard_link_capsule_manual)
        val summaryLabel = appContext.getString(R.string.clipboard_link_capsule_summary)
        val targets = withContext(Dispatchers.IO) {
            urls.map { url ->
                runCatching {
                    // 一条链接可能命中多条规则：命中几条就返回几个目标，全部弹成独立胶囊。
                    ClipboardLinkCapsuleTargets.predictAll(
                        appContext,
                        url,
                        text,
                        sourcePackage = sourcePackage,
                    )
                }.getOrDefault(emptyList())
            }
        }
        val textRuleTargets: List<CapsuleTarget> = if (allowTextRules) {
            withContext(Dispatchers.IO) {
                runCatching {
                    ClipboardLinkCapsuleTargets.predictTextRules(appContext, text, urls)
                }.getOrDefault(emptyList())
            }
        } else {
            emptyList()
        }
        if (!isCurrent(request, releasePickMode)) return false
        val plan = ClipboardLinkCapsulePlanner.plan(
            urls = urls,
            maxItems = ClipboardLinkCapsuleLimits.coerceMaxItems(settings.clipboardLinkCapsuleMaxItems),
            targets = targets,
            manualLabel = manualLabel,
            summaryLabel = summaryLabel,
            textRuleTargets = textRuleTargets,
            sourceText = text,
        )
        if (plan.isEmpty) return false

        val autoDismissMs = ClipboardLinkCapsuleLimits.coerceAutoDismissSeconds(
            settings.clipboardLinkCapsuleAutoDismissSeconds,
        ) * 1_000L

        // 单链接 + 单胶囊会做后台深解析：先让图标位转起来，解析完成/超时后由 updateChip 清掉。
        // 一条链接命中多条规则时图标是**同步算好的**（predictAll），不该转圈——否则每个
        // 胶囊都转，而 updateChip 只清 0 号，其余会一直转到自动收起。
        val showsPrimaryUrlChip = plan.chips.firstOrNull()?.kind != CapsuleChipKind.SUMMARY
        val resolvingPlan = if (
            plan.urls.size == 1 && plan.chips.size == 1 && showsPrimaryUrlChip
        ) {
            plan.copy(chips = plan.chips.map { it.copy(resolving = true) })
        } else {
            plan
        }
        val capsuleShown = ClipboardLinkCapsuleOverlay.show(
            context = appContext,
            plan = resolvingPlan,
            settings = settings,
        ) { chip, reverse ->
            handleChipAction(
                appContext,
                chip,
                plan,
                text,
                reverse,
                sourcePackage,
            )
        }

        if (releasePickMode) {
            // 通知、短链深解析与胶囊刷新放到独立协程：先返回「是否弹出胶囊」，调用方好立刻做取舍。
            scope.launch {
                afterShow(
                    appContext = appContext,
                    text = text,
                    settings = settings,
                    plan = plan,
                    capsuleShown = capsuleShown,
                    showsPrimaryUrlChip = showsPrimaryUrlChip,
                    targets = targets,
                    textRuleTargets = textRuleTargets,
                    sourcePackage = sourcePackage,
                    request = request,
                    autoDismissMs = autoDismissMs,
                    manualLabel = manualLabel,
                    summaryLabel = summaryLabel,
                    releasePickMode = releasePickMode,
                )
            }
        } else {
            // 旧入口保持原有顺序：同一协程里先完成通知/深解析，再结束本次调用。
            afterShow(
                appContext = appContext,
                text = text,
                settings = settings,
                plan = plan,
                capsuleShown = capsuleShown,
                showsPrimaryUrlChip = showsPrimaryUrlChip,
                targets = targets,
                textRuleTargets = textRuleTargets,
                sourcePackage = sourcePackage,
                request = request,
                autoDismissMs = autoDismissMs,
                manualLabel = manualLabel,
                summaryLabel = summaryLabel,
                releasePickMode = releasePickMode,
            )
        }
        return capsuleShown
    }

    /** 胶囊弹出后的后续工作：通知、短链深解析与原地刷新。 */
    private suspend fun afterShow(
        appContext: Context,
        text: String,
        settings: AppSettings,
        plan: CapsulePlan,
        capsuleShown: Boolean,
        showsPrimaryUrlChip: Boolean,
        targets: List<List<CapsuleTarget>>,
        textRuleTargets: List<CapsuleTarget>,
        sourcePackage: String,
        request: Long,
        autoDismissMs: Long,
        manualLabel: String,
        summaryLabel: String,
        releasePickMode: Boolean,
    ) {
        if (settings.clipboardLinkCapsuleNotifyEnabled) {
            if (plan.urls.size == 1) {
                val chip = plan.chips.first()
                ClipboardLinkActivityNotification.showSingle(
                    context = appContext,
                    label = chip.label.takeIf { chip.kind == CapsuleChipKind.APP },
                    url = plan.urls.first(),
                    iconBitmap = chip.icon?.toNotificationBitmap(),
                    autoDismissMs = autoDismissMs,
                )
            } else if (plan.urls.isNotEmpty()) {
                ClipboardLinkActivityNotification.showMulti(
                    context = appContext,
                    urls = plan.urls,
                    iconBitmap = null,
                    autoDismissMs = autoDismissMs,
                )
            } else if (plan.chips.isNotEmpty()) {
                ClipboardLinkActivityNotification.showTextRules(
                    context = appContext,
                    labels = plan.chips.map { it.label },
                    preview = text,
                    autoDismissMs = autoDismissMs,
                )
            }
        }

        // 单链接：后台深度解析短链，命中目标变了就原地刷新（胶囊宽度动画 + 通知内容一起换）。
        // 多规则（一条链接命中多条）时不刷新：那些胶囊各自锁定一条规则，换掉第 0 个会串味。
        val singleTarget = targets.firstOrNull()?.takeIf { it.size == 1 }?.single()
        // 单链接：后台解析短链，解析出真实地址后用真实地址重新枚举**全部**规则。
        // 首帧只用原始地址匹配（不拖慢弹出）；解析后胶囊变多了才整份替换。
        var replanned = false
        if (plan.urls.size == 1 && capsuleShown) {
            val url = plan.urls.first()
            val resolvedTargets = runCatching {
                ClipboardLinkCapsuleTargets.predictResolvedAll(appContext, url)
            }.getOrNull()
            if (!isCurrent(request, releasePickMode)) return
            if (!resolvedTargets.isNullOrEmpty()) {
                val newPlan = ClipboardLinkCapsulePlanner.plan(
                    urls = listOf(url),
                    maxItems = ClipboardLinkCapsuleLimits.coerceMaxItems(
                        settings.clipboardLinkCapsuleMaxItems,
                    ),
                    targets = listOf(resolvedTargets),
                    manualLabel = manualLabel,
                    summaryLabel = summaryLabel,
                    textRuleTargets = textRuleTargets,
                    sourceText = text,
                )
                if (!isCurrent(request, releasePickMode)) return
                if (newPlan.chips.size > plan.chips.size) {
                    ClipboardLinkCapsuleOverlay.updatePlan(newPlan)
                    replanned = true
                }
            }
        }
        if (!isCurrent(request, releasePickMode)) return
        if (!replanned && plan.urls.size == 1 && capsuleShown && singleTarget != null && showsPrimaryUrlChip) {
            val url = plan.urls.first()
            val fast = singleTarget
            val deep = withTimeoutOrNull(DEEP_RESOLVE_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        ClipboardLinkCapsuleTargets.predict(
                            appContext,
                            url,
                            text,
                            deep = true,
                            sourcePackage = sourcePackage,
                        )
                    }.getOrNull()
                }
            }
            if (!isCurrent(request, releasePickMode)) return
            val changed = deep != null && (fast == null || deep.label != fast.label || deep.kind != fast.kind)
            if (deep == null) {
                Log.i(TAG, "[CAPSULE-DEEP-TIMEOUT] 保留快预测结果")
            } else if (changed) {
                Log.i(TAG, "[CAPSULE-DEEP-REFRESH] ${fast?.label} -> ${deep.label}")
            }
            // 未命中任何分发规则、且用户选了「收起」：直接撤掉胶囊和通知，不再显示手动选择。
            // 例外：这次真的做了短链解析（deep 为 null 说明走了网络解析、只是超时/失败）——
            // 短链即使最后没命中规则也保留胶囊，收起只针对普通链接。
            val resolvedRoute = deep?.route ?: fast?.route
            val resolvedShortLink = deep == null || deep.resolvedShortLink
            if (textRuleTargets.isEmpty() && settings.clipboardLinkCapsuleHideWhenUnmatched &&
                resolvedRoute !is LinkDispatchResult.Routed
            ) {
                if (resolvedShortLink) {
                    Log.i(TAG, "[CAPSULE-KEEP-SHORT-LINK] 短链解析过，未命中也不收")
                } else {
                    Log.i(TAG, "[CAPSULE-HIDE-UNMATCHED] route=$resolvedRoute")
                    if (!isCurrent(request, releasePickMode)) return
                    ClipboardLinkActivityNotification.dismiss(appContext)
                    ClipboardLinkCapsuleOverlay.dismiss()
                    return
                }
            }
            // 无论有没有变化都 update 一次：把图标位的 spinner 换回图标/结果。
            if (!isCurrent(request, releasePickMode)) return
            ClipboardLinkCapsuleOverlay.updateChip(
                index = 0,
                target = deep ?: fast ?: CapsuleTarget(null, CapsuleChipKind.MANUAL),
            )
            if (changed && deep != null && settings.clipboardLinkCapsuleNotifyEnabled) {
                ClipboardLinkActivityNotification.showSingle(
                    context = appContext,
                    label = deep.label.takeIf { deep.kind == CapsuleChipKind.APP },
                    url = url,
                    iconBitmap = deep.icon?.toNotificationBitmap(),
                    autoDismissMs = autoDismissMs,
                )
            }
        } else if (capsuleShown) {
            // 没有后台深解析的路径（多链接 / 多规则 / 纯文本）：图标一开始就是算好的，
            // 保险起见把任何残留 spinner 收掉，别让它转到自动收起。
            ClipboardLinkCapsuleOverlay.clearResolving()
        }
    }

    private fun handleChipAction(
        context: Context,
        chip: CapsuleChip,
        plan: CapsulePlan,
        sourceText: String,
        reverse: Boolean,
        sourcePackage: String,
    ) {
        ClipboardLinkActivityNotification.dismiss(context)
        if (chip.kind == CapsuleChipKind.SUMMARY) {
            val candidates = plan.candidates
            // 纯普通链接（未命中规则）的「更多」保留原来的多选/批量打开面板。
            val plainLinkList = plan.urls.isNotEmpty() && candidates.all {
                it.kind == CapsuleChipKind.MANUAL && it.ruleId == null && it.route == null
            }
            if (plainLinkList) {
                ClipboardLinkPickerOverlay.show(context, plan.urls)
            } else if (candidates.isNotEmpty()) {
                ClipboardLinkPickerOverlay.showCandidates(context, candidates) { selected ->
                    handleChipAction(
                        context = context,
                        chip = selected,
                        plan = plan,
                        sourceText = sourceText,
                        reverse = false,
                        sourcePackage = sourcePackage,
                    )
                }
            } else {
                ClipboardLinkPickerOverlay.show(context, plan.urls)
            }
            return
        }
        val url = chip.url ?: chip.dispatchUrl ?: return
        // 「手动选择」不重新路由：规则命中但目标应用不可用时也会落到 MANUAL，再路由只会
        // 再次命中同一条规则。直接弹应用选择器，由它按所选应用打开。
        if (chip.kind == CapsuleChipKind.MANUAL && chip.ruleId == null && !reverse) {
            openManualSelector(context, url)
            return
        }
        scope.launch {
            runCatching {
                // 下滑 = 「反转」打开：本项目里对应小窗模式（LinkGo-X 的 reverse 语义）。
                val windowMode = if (reverse) false else null
                // 规则胶囊：只按这条规则路由并执行，不再从全量规则里挑第一条。
                // 短链解析过时用解析后的真实地址，否则原始短链根本命中不了这条规则。
                val ruleId = chip.ruleId
                if (ruleId != null) {
                    val rule = LinkRuleRepository.loadRules(context).firstOrNull { it.id == ruleId }
                    if (rule == null) {
                        Log.w(TAG, "rule gone: $ruleId")
                        return@runCatching
                    }
                    val routeUrl = chip.dispatchUrl ?: url
                    val trace = LinkDispatcher.routeCandidateWithTrace(
                        context = context,
                        rawUrl = routeUrl,
                        candidateRule = rule,
                        sourcePackage = sourcePackage,
                        sourceText = sourceText,
                    )
                    if (rule.writeClipboardOnLongPress) {
                        writeClipboardForRule(context, rule, routeUrl)
                    }
                    LinkLauncher.openRouted(
                        context = context,
                        rawUrl = routeUrl,
                        result = trace.finalResult,
                        steps = trace.steps,
                        forceWindowMode = windowMode,
                    )
                    return@runCatching
                }
                val pinned = chip.route
                if (pinned != null && !chip.resolving) {
                    // 所见即所得：直接用弹窗时算好的结果，不再重新路由。
                    val finalRule = (pinned as? LinkDispatchResult.Routed)?.rule
                    if (finalRule?.writeClipboardOnLongPress == true) {
                        writeClipboardForRule(context, finalRule, url)
                    }
                    LinkLauncher.openRouted(
                        context = context,
                        rawUrl = url,
                        result = pinned,
                        forceWindowMode = windowMode,
                    )
                } else {
                    // 还在解析（或没有结果）：现算一次，避免锁住首帧快预测。
                    val trace = LinkDispatcher.routeWithTrace(
                        context = context,
                        rawUrl = url,
                        sourcePackage = sourcePackage,
                        sourceText = sourceText,
                    )
                    val finalRule = (trace.finalResult as? LinkDispatchResult.Routed)?.rule
                    if (finalRule?.writeClipboardOnLongPress == true) {
                        writeClipboardForRule(context, finalRule, url)
                    }
                    LinkLauncher.openRouted(
                        context = context,
                        rawUrl = url,
                        result = trace.finalResult,
                        steps = trace.steps,
                        forceWindowMode = windowMode,
                    )
                }
            }.onFailure { Log.w(TAG, "dispatch failed: ${url.take(64)}", it) }
        }
    }

    /**
     * 点击规则胶囊、且规则开启「写剪贴板」时，先按模板展开并真正写入系统剪贴板。
     *
     * 必须在调用 LinkLauncher 之前写；展开用命中的候选文本，不用 Shell 命令或展开后的命令。
     */
    private fun writeClipboardForRule(context: Context, rule: LinkDispatchRule, matchedText: String) {
        val content = LinkRuleClipboardContent.expand(rule, matchedText)
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        echoGuard.markWritten(content)
        runCatching {
            manager.setPrimaryClip(ClipData.newPlainText("rule_text", content))
        }.onFailure {
            echoGuard.clear()
            Log.w(TAG, "write clipboard failed", it)
        }
    }

    /**
     * 「手动选择」的点击出口：立刻拉起应用选择器。
     *
     * 不能先做路由/读取设置再 startActivity——胶囊退场动画结束后窗口就不在了，
     * 后台启动 Activity 会被系统静默拦截，表现为点了没反应。
     */
    private fun openManualSelector(context: Context, url: String) {
        val intent = Intent(context, BrowserSelectorActivity::class.java).apply {
            putExtra(BrowserSelectorActivity.EXTRA_URL, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w(TAG, "open manual selector failed: ${url.take(64)}", it) }
    }

    /** 通知的大图标要 android.graphics.Bitmap；胶囊里存的是 Compose 的 ImageBitmap。 */
    private fun ImageBitmap.toNotificationBitmap(): Bitmap? =
        runCatching { asAndroidBitmap() }.getOrNull()

    /** 设置页关掉开关时立刻收掉当前胶囊与通知（不清历史，也不影响预览浮窗）。 */
    fun dismissAll(context: Context) {
        modeState.invalidateAll()
        ClipboardLinkCapsuleOverlay.dismiss()
        ClipboardLinkActivityNotification.dismiss(context)
    }
}

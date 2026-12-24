package com.slideindex.app.link

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.pickresult.PickResultUrl
import com.slideindex.app.search.NonExportedActivityLauncher
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SettingsFlowHolder
import com.slideindex.app.settings.resolvedFreeWindowMode
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.shell.ShellCommandResultDelivery
import com.slideindex.app.shell.ShellResultDisplay
import com.slideindex.app.util.FreeWindowLauncher
import com.slideindex.app.util.PackageActivityResolver
import com.slideindex.app.util.ShellCommandRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 链接启动与小窗拉起调度器。
 */
object LinkLauncher {

    private const val DEFAULT_PREHEAT_DELAY_MS = 300L

    suspend fun openFromText(
        context: Context,
        text: String,
        sourcePackage: String = "",
        bypassRules: Boolean = false
    ): Boolean {
        val raw = LinkExtractor.extractWithStoredPatterns(context, text)
        if (raw.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.link_dispatch_no_url_found, Toast.LENGTH_SHORT).show()
                Unit
            }
            return false
        }
        if (bypassRules) {
            return launch(context, raw, "", false)
        }
        return openUrl(context, raw, sourcePackage, sourceText = text)
    }

    suspend fun openUrl(
        context: Context,
        rawUrl: String,
        sourcePackage: String = "",
        sourceText: String? = null,
        bypassRules: Boolean = false,
        /**
         * 覆盖「是否全屏打开」：null = 跟随规则设置；false = 小窗。
         *
         * 供「剪贴板链接胶囊下滑」这类显式手势使用（LinkGo-X 里那一下叫 reverse，
         * 本项目对应的能力是小窗模式）。
         */
        forceWindowMode: Boolean? = null,
    ): Boolean {
        if (bypassRules) {
            return launch(context, rawUrl, "", false, forceWindowMode = forceWindowMode)
        }
        val trace = LinkDispatcher.routeWithTrace(context, rawUrl, sourcePackage, sourceText)
        return openRouted(context, rawUrl, trace.finalResult, trace.steps, forceWindowMode)
    }

    /**
     * 执行一次已经算好的分发结果。
     *
     * [steps] 是这次路由的完整链路，写进跳转记录后详情页才能看出「跑了几跳、每跳是谁」。
     * [forceWindowMode] 见 [openUrl]。
     */
    internal suspend fun openRouted(
        context: Context,
        rawUrl: String,
        result: LinkDispatchResult,
        steps: List<LinkRouteStep> = emptyList(),
        forceWindowMode: Boolean? = null,
    ): Boolean {
        if (result is LinkDispatchResult.Routed) {
            return openRoutedRule(context, rawUrl, result, steps, forceWindowMode)
        }

        val dispatched = when (result) {
            is LinkDispatchResult.Exempted ->
                launch(context, result.url, "", false, forceWindowMode = forceWindowMode)
            is LinkDispatchResult.SystemDefault ->
                launch(context, result.url, "", false, forceWindowMode = forceWindowMode)
            LinkDispatchResult.NoRule ->
                launch(context, rawUrl, "", false, forceWindowMode = forceWindowMode)
            LinkDispatchResult.Failed -> {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, R.string.link_dispatch_no_app, Toast.LENGTH_SHORT).show()
                    Unit
                }
                false
            }
        }

        if (dispatched) {
            recordRuleHit(context, result)
            runCatching {
                when (result) {
                    is LinkDispatchResult.Exempted -> LinkDispatchHistoryRepository.record(
                        context = context,
                        rawUrl = rawUrl,
                        finalUrl = result.url,
                        matchedRuleName = context.getString(R.string.link_launcher_exempt_domain),
                        isSuccess = true,
                    )
                    else -> LinkDispatchHistoryRepository.record(
                        context = context,
                        rawUrl = rawUrl,
                        finalUrl = (result as? LinkDispatchResult.SystemDefault)?.url ?: rawUrl,
                        matchedRuleName = null,
                        isSuccess = true,
                        steps = steps,
                    )
                }
            }
        }
        return dispatched
    }

    private suspend fun openRoutedRule(
        context: Context,
        rawUrl: String,
        result: LinkDispatchResult.Routed,
        steps: List<LinkRouteStep> = emptyList(),
        forceWindowMode: Boolean? = null,
    ): Boolean {
        val rule = result.rule.migrateLegacyShell()
        val needsShell = rule.action == LinkRuleAction.RUN_SHELL
        val needsOpen = rule.action != LinkRuleAction.RUN_SHELL
        if (needsShell) restoreFrozenTargetIfNeeded(context, rule.targetPackage)

        var opened = false
        if (needsOpen) {
            opened = launch(
                context = context,
                url = result.url,
                targetPackage = rule.targetPackage,
                excludeFromRecents = rule.excludeFromRecents,
                component = rule.component,
                forceWindowMode = forceWindowMode,
                preheatEnabled = rule.isPreheatEnabled,
                preheatDelayMs = rule.preheatDelayMillis,
            )
        }

        var shellOk = false
        if (needsShell) {
            // Android 的 shell（root/Shizuku uid）读不到系统剪贴板：规则要求写入时，
            // 同时把内容以环境变量 `CLIPBOARD` 传给命令，脚本用 $CLIPBOARD 就能读到。
            val clipboardEnv = if (rule.writeClipboardOnLongPress) {
                LinkRuleClipboardContent.expand(rule, rawUrl)
            } else {
                null
            }
            shellOk = runShellAction(context, result.url, clipboardEnv)
        }

        val success = when (rule.action) {
            LinkRuleAction.OPEN_URL -> opened
            LinkRuleAction.RUN_SHELL -> shellOk
            // 旧组合动作在 migrateLegacyShell() 里已经迁移；保留分支只为枚举穷尽。
            LinkRuleAction.OPEN_URL_AND_RUN_SHELL -> opened
        }

        if (opened || shellOk) {
            recordRuleHit(context, result)
        }
        runCatching {
            LinkDispatchHistoryRepository.record(
                context = context,
                rawUrl = rawUrl,
                finalUrl = result.url,
                matchedRuleName = LinkDispatcher.ruleDisplayName(rule, result.inputUrl)
                    .ifBlank { rule.name },
                targetPackage = rule.targetPackage,
                isSuccess = success,
                isReDispatch = rule.resolveStrategy == LinkResolveStrategy.REDISPATCH,
                steps = steps,
            )
        }
        return success
    }

    /** POSIX 单引号转义：内容里带单引号也能安全塞进环境变量。 */
    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private suspend fun runShellAction(
        context: Context,
        command: String,
        clipboardEnv: String? = null,
    ): Boolean {
        if (command.isBlank()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    R.string.link_dispatch_shell_missing_command,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return false
        }
        // 前缀一个环境变量赋值：`CLIPBOARD='…' <原命令>`，脚本里可直接用 $CLIPBOARD。
        val effectiveCommand = if (clipboardEnv != null) {
            "CLIPBOARD=${shellQuote(clipboardEnv)} " + command
        } else {
            command
        }
        val label = ShellCommandResultDelivery.defaultLabel(command)
        val mode = ShellCommandModeResolver.currentDefault()
        val outcome = withContext(Dispatchers.IO) {
            ShellCommandRunner.execute(
                context = context.applicationContext,
                command = ShellCommand(
                    label = label,
                    command = effectiveCommand,
                    executionMode = mode,
                ),
            )
        }
        withContext(Dispatchers.Main) {
            ShellCommandResultDelivery.deliver(
                context = context,
                label = label,
                // 规则触发的 Shell 通常是"默默做一件事"，成功不需要气泡；失败仍会给提示
                // （ShellResultDisplay.NONE 的语义就是：成功静默、失败 Toast）。
                display = ShellResultDisplay.NONE,
                outcome = outcome,
            )
        }
        return outcome.exitCode == 0
    }

    private suspend fun recordRuleHit(context: Context, result: LinkDispatchResult) {
        val rule = (result as? LinkDispatchResult.Routed)?.rule ?: return
        try {
            LinkRuleRepository.updateRules(context) { current ->
                current.map {
                    if (it.id == rule.id) it.copy(
                        hitCount = it.hitCount + 1,
                        lastHitAt = System.currentTimeMillis()
                    ) else it
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Ignore statistics write failure
        }
    }

    internal suspend fun launch(
        context: Context,
        url: String,
        targetPackage: String,
        excludeFromRecents: Boolean,
        component: String? = null,
        forceWindowMode: Boolean? = null,
        preheatEnabled: Boolean = false,
        preheatDelayMs: Long = 0L,
    ): Boolean = withContext(Dispatchers.Main) {
        restoreFrozenTargetIfNeeded(context, targetPackage)
        val intent = buildLaunchIntent(url, targetPackage, excludeFromRecents, component)
            ?: run {
                Toast.makeText(context, R.string.link_dispatch_no_app, Toast.LENGTH_SHORT).show()
                return@withContext false
            }

        val openInSmallWindow = forceWindowMode?.let { !it } ?: LinkRuleRepository.isOpenInSmallWindowEnabled(context)
        val appSettings = runCatching {
            SettingsFlowHolder.settingsFlow(context.applicationContext)?.firstOrNull()
        }.getOrNull() ?: AppSettings(freeWindow = com.slideindex.app.settings.FreeWindowSettings(freeWindowEnabled = true))
        val targetSettings = appSettings.copy(freeWindow = appSettings.freeWindow.copy(freeWindowEnabled = true))
        val windowMode = if (openInSmallWindow) {
            targetSettings.resolvedFreeWindowMode().windowingMode
        } else {
            null
        }

        // 目标 Activity 未导出时不能走普通 startActivity / 小窗启动：
        // 复用「应用内直达」已经在用的 Root / Shizuku / Assistant 提权链路。
        val targetComponent = intent.component
        val targetInstalled = targetComponent == null || runCatching {
            context.packageManager.getApplicationInfo(targetComponent.packageName, 0)
        }.isSuccess
        // 未安装的目标不要误判成“未导出”：继续走普通启动/浏览器兜底，
        // 否则会被提权链路吞掉并最终只弹一个“没有应用”。
        val targetExported = targetComponent == null ||
            !targetInstalled ||
            PackageActivityResolver.isActivityExported(
                context,
                targetComponent.packageName,
                targetComponent.className,
            )
        // 规则开关优先；未导出 + 小窗时和 LinkGo 一样强制预热一次。
        val shouldPreheat = preheatEnabled || (!targetExported && windowMode != null)
        if (shouldPreheat) {
            preheatTarget(context, intent, preheatDelayMs)
        }
        if (!targetExported) {
            val launched = launchPrivileged(context, intent, windowMode)
            if (!launched) {
                Toast.makeText(context, R.string.link_dispatch_no_app, Toast.LENGTH_SHORT).show()
            }
            return@withContext launched
        }

        val success = runCatching {
            if (openInSmallWindow) {
                FreeWindowLauncher.launch(
                    context = context,
                    intent = intent,
                    settings = targetSettings,
                    fullscreen = false
                )
            } else {
                context.startActivity(intent)
            }
            true
        }.getOrElse { false }

        if (success) return@withContext true

        // 尝试降级：如果是 component 指定启动失败，回退为纯包名或系统选择
        if (intent.component != null) {
            val unpinned = Intent(intent).apply { this.component = null }
            val fallbackSuccess = runCatching {
                if (openInSmallWindow) {
                    FreeWindowLauncher.launch(
                        context = context,
                        intent = unpinned,
                        settings = targetSettings,
                        fullscreen = false
                    )
                } else {
                    context.startActivity(unpinned)
                }
                true
            }.getOrElse { false }
            if (fallbackSuccess) return@withContext true
        }

        // 终极回退：系统浏览器/系统选择器
        val systemFallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (excludeFromRecents) addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }
        val systemSuccess = runCatching {
            context.startActivity(systemFallback)
            true
        }.getOrElse { false }

        if (!systemSuccess) {
            Toast.makeText(context, R.string.link_dispatch_no_app, Toast.LENGTH_SHORT).show()
        }
        systemSuccess
    }

    /**
     * 链接跳转前先恢复被冰箱冻结/暂停的显式目标包（对齐 LinkGo-X 的预检解冻顺序）。
     *
     * 仅在规则/调用方指定了目标包时才有对象可查；处于 ACTIVE 时只做一次本地状态查询，
     * 不会触发提权。恢复失败不阻断原启动链，仍由原链提示或回退。
     */
    private suspend fun restoreFrozenTargetIfNeeded(context: Context, targetPackage: String) {
        if (targetPackage.isBlank() || targetPackage == context.packageName) return
        try {
            FreezerOperations.restoreForLaunch(context, AppTarget(targetPackage))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 解冻失败不阻断原启动链。
        }
    }

    /**
     * 目标应用预热：先拉起它的 launcher 入口，让进程/窗口系统先热起来。
     *
     * 必须在主线程调用；失败不影响后续真正的启动。
     */
    private suspend fun preheatTarget(context: Context, intent: Intent, delayMs: Long) {
        val packageName = intent.component?.packageName ?: intent.`package` ?: return
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName)
        }.getOrNull() ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launchIntent) }
        delay(delayMs.takeIf { it > 0L } ?: DEFAULT_PREHEAT_DELAY_MS)
    }

    private suspend fun launchPrivileged(
        context: Context,
        intent: Intent,
        windowMode: Int?,
    ): Boolean {
        val result = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine { continuation ->
                val accepted = NonExportedActivityLauncher.launch(
                    context = context,
                    intent = intent,
                    windowMode = windowMode,
                ) { success ->
                    if (continuation.isActive) continuation.resume(success)
                }
                if (!accepted && continuation.isActive) {
                    continuation.resume(false)
                }
            }
        }
        return result == true
    }

    fun buildLaunchIntent(
        url: String,
        targetPackage: String,
        excludeFromRecents: Boolean,
        component: String?
    ): Intent? {
        val normalized = PickResultUrl.normalizeOpenableUrl(url) ?: url
        val intent = if (normalized.startsWith("intent://", ignoreCase = true)) {
            runCatching {
                Intent.parseUri(normalized, Intent.URI_INTENT_SCHEME)
            }.getOrNull() ?: return null
        } else {
            val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return null
            Intent(Intent.ACTION_VIEW, uri)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (excludeFromRecents) intent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        if (targetPackage.isNotEmpty()) {
            intent.setPackage(targetPackage)
            component?.let { activity ->
                intent.component = ComponentName.unflattenFromString(
                    if ('/' in activity) activity else "$targetPackage/$activity"
                )
            }
        }
        return intent
    }
}

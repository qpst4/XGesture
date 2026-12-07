package com.slideindex.app.activity

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.resolvedFreeWindowMode
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandDisplayResolver
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.shell.ShellCommandResultDelivery
import com.slideindex.app.shell.ShellResultDisplay
import com.slideindex.app.shortcuts.DynamicShortcutsManager
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.FreeWindowBootstrap
import com.slideindex.app.util.FreeWindowLauncher
import com.slideindex.app.util.ShellCommandRunner
import com.slideindex.app.util.ShortcutLaunchDispatcher
import com.slideindex.app.util.TaskManagerUtil

object ActivityShortcutLauncher {
    fun launch(
        context: Context,
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean = false
    ): Boolean {
        // 小窗：先把宿主包开成 freeform 任务，再把直达 Intent 发进去。Component / Intent /
        // 动态快捷方式都适用；shell / 图片 / 文件不是“启动界面”，不预热。
        if (canBootstrap(shortcut, settings, longPressTriggered)) {
            val packageName = packageForBootstrap(shortcut)
            if (FreeWindowBootstrap.run(context, packageName, settings) {
                    launchCore(context, shortcut, settings, longPressTriggered, joinExistingTask = true)
                }
            ) {
                return true
            }
        }
        return launchCore(context, shortcut, settings, longPressTriggered, joinExistingTask = false)
    }

    fun launch(
        context: Context,
        packageName: String,
        activityClassName: String,
        settings: AppSettings,
        longPressTriggered: Boolean = false
    ): Boolean {
        if (packageName.isBlank() || activityClassName.isBlank()) return false
        if (packageName.isNotBlank() && settings.freeWindowEnabled &&
            !settings.shouldLaunchFullscreen(longPressTriggered)
        ) {
            if (FreeWindowBootstrap.run(context, packageName, settings) {
                    launchComponent(
                        context = context,
                        packageName = packageName,
                        activityClassName = activityClassName,
                        settings = settings,
                        longPressTriggered = longPressTriggered,
                        joinExistingTask = true,
                    )
                }
            ) {
                return true
            }
        }
        return launchComponent(
            context = context,
            packageName = packageName,
            activityClassName = activityClassName,
            settings = settings,
            longPressTriggered = longPressTriggered,
            joinExistingTask = false,
        )
    }

    private fun launchCore(
        context: Context,
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean,
        joinExistingTask: Boolean,
    ): Boolean = when (shortcut.kind) {
        ActivityShortcutKind.COMPONENT -> launchComponent(
            context = context,
            packageName = shortcut.packageName,
            activityClassName = shortcut.activityClassName,
            settings = settings,
            longPressTriggered = longPressTriggered,
            joinExistingTask = joinExistingTask,
        )
        ActivityShortcutKind.DYNAMIC -> launchDynamic(
            context = context,
            shortcut = shortcut,
            settings = settings,
            longPressTriggered = longPressTriggered,
            showFailureToast = true,
            joinExistingTask = joinExistingTask,
        )
        ActivityShortcutKind.INTENT -> {
            if (ActivityShortcutImageSupport.isImageShortcut(shortcut)) {
                launchImage(context, shortcut)
            } else if (ActivityShortcutFileSupport.isFileShortcut(shortcut)) {
                launchFile(context, shortcut, settings, longPressTriggered, joinExistingTask)
            } else {
                // 应用快捷方式优先按 ID 解析；失败再退回 intent URI（老数据兜底）。
                val launchedByShortcutId = shortcut.isAppShortcut &&
                    launchDynamic(
                        context = context,
                        shortcut = shortcut,
                        settings = settings,
                        longPressTriggered = longPressTriggered,
                        showFailureToast = false,
                        joinExistingTask = joinExistingTask,
                    )
                if (launchedByShortcutId) {
                    true
                } else {
                    launchIntents(context, shortcut, settings, longPressTriggered, joinExistingTask)
                }
            }
        }
    }

    private fun launchComponent(
        context: Context,
        packageName: String,
        activityClassName: String,
        settings: AppSettings,
        longPressTriggered: Boolean,
        joinExistingTask: Boolean,
    ): Boolean {
        if (packageName.isBlank() || activityClassName.isBlank()) return false
        val intent = Intent()
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setComponent(ComponentName(packageName, activityClassName))
        return ShortcutLaunchDispatcher.launch(
            context = context,
            packageName = packageName,
            intent = intent,
            exportedLaunch = { target ->
                startActivity(context, target, settings, longPressTriggered, joinExistingTask)
            },
            onFailure = { failure ->
                ShortcutLaunchDispatcher.showFailure(context, failure)
            },
            windowMode = windowModeFor(settings, longPressTriggered),
        )
    }

    private fun launchDynamic(
        context: Context,
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean,
        showFailureToast: Boolean,
        joinExistingTask: Boolean,
    ): Boolean {
        if (shortcut.shortcutId.isNotBlank()) {
            val pinnedRecord = DynamicShortcutsManager.getPinnedRecords(context)
                .firstOrNull { it.packageName == shortcut.packageName && it.shortcutId == shortcut.shortcutId }
            if (pinnedRecord != null) {
                if (DynamicShortcutsManager.launchShortcut(
                        context = context,
                        packageName = shortcut.packageName,
                        shortcutId = shortcut.shortcutId,
                        userSerial = pinnedRecord.userSerial,
                    )
                ) {
                    return true
                }
            } else if (DynamicShortcutsManager.launchShortcut(context, shortcut.packageName, shortcut.shortcutId)) {
                return true
            }
        }
        val resolved = AppShortcutLoader.resolveShortcutForLaunch(
            context = context,
            packageName = shortcut.packageName,
            shortcutId = shortcut.shortcutId,
            label = shortcut.label,
        )
        val intent = resolved.shortcutIntent
        if (intent != null) {
            return ShortcutLaunchDispatcher.launch(
                context = context,
                packageName = shortcut.packageName,
                intent = intent,
                exportedLaunch = { target ->
                    startActivity(context, target, settings, longPressTriggered, joinExistingTask)
                },
                onFailure = { failure ->
                    if (showFailureToast) {
                        ShortcutLaunchDispatcher.showFailure(context, failure)
                    }
                },
                windowMode = windowModeFor(settings, longPressTriggered),
            )
        }
        val started = TaskManagerUtil.startPublishedShortcut(shortcut.packageName, shortcut.shortcutId)
        if (!started && showFailureToast) {
            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
        }
        return started
    }

    private fun launchIntents(
        context: Context,
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean,
        joinExistingTask: Boolean,
    ): Boolean {
        for (uri in shortcut.intentUris) {
            if (ActivityShortcutShellSupport.isShellUri(uri)) {
                val command = ActivityShortcutShellSupport.decodeCommand(uri)
                if (command.isNotBlank()) {
                    val mode = ShellCommandModeResolver.forShortcut(
                        shortcutId = shortcut.shortcutId,
                        command = command,
                        savedCommands = settings.shellCommands,
                        defaultMode = ShellCommandModeResolver.currentDefault(),
                    )
                    // 应用内直达也只存了命令文本：按 id + 文本回查命令面板里的条目，
                    // 取它的「结果显示」；查不到保持旧行为（成功静默、失败提示）。
                    val saved = ShellCommandDisplayResolver.resolve(
                        commandLine = command,
                        savedCommands = settings.shellCommands,
                        preferredId = shortcut.shortcutId,
                    )
                    val label = ShellCommandResultDelivery.labelFor(
                        saved = saved,
                        fallback = shortcut.label.ifBlank {
                            ShellCommandResultDelivery.defaultLabel(command)
                        },
                    )
                    val display = saved?.resultDisplay ?: ShellResultDisplay.NONE
                    // 执行可能耗时数秒，不能占着拉起快捷方式的主线程。
                    Thread {
                        val outcome = ShellCommandRunner.execute(
                            context = context,
                            command = ShellCommand(
                                label = label,
                                command = command,
                                executionMode = mode,
                            ),
                        )
                        Handler(Looper.getMainLooper()).post {
                            ShellCommandResultDelivery.deliver(
                                context = context,
                                label = label,
                                display = display,
                                outcome = outcome,
                            )
                        }
                    }.start()
                    return true
                }
                continue
            }
            val intent = runCatching {
                Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }.getOrNull() ?: continue
            val launched = ShortcutLaunchDispatcher.launch(
                context = context,
                packageName = shortcut.packageName,
                intent = intent,
                exportedLaunch = { target ->
                    startActivity(context, target, settings, longPressTriggered, joinExistingTask)
                },
                windowMode = windowModeFor(settings, longPressTriggered),
            )
            if (launched) return true
        }
        Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
        return false
    }

    private fun launchImage(context: Context, shortcut: ActivityShortcut): Boolean {
        val config = ActivityShortcutImageSupport.configFrom(shortcut) ?: return false
        return runCatching {
            ShortcutImagePreviewActivity.start(context, config)
            true
        }.getOrElse {
            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun launchFile(
        context: Context,
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean,
        joinExistingTask: Boolean,
    ): Boolean {
        val config = ActivityShortcutFileSupport.configFrom(shortcut) ?: return false
        val uri = runCatching { Uri.parse(config.fileUri) }.getOrNull() ?: return false
        val intent = if (config.isShareMode) {
            Intent(Intent.ACTION_SEND).apply {
                type = config.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "file", uri)
                if (config.isTextMode) {
                    putExtra(Intent.EXTRA_TEXT, config.fileUri)
                }
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, config.mimeType.ifBlank { "*/*" })
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (config.targetPackage.isNotBlank() && config.targetActivity.isNotBlank()) {
            intent.component = ComponentName(config.targetPackage, config.targetActivity)
        } else if (config.targetPackage.isNotBlank()) {
            intent.setPackage(config.targetPackage)
        }

        return runCatching {
            if (config.targetPackage.isNotBlank()) {
                ShortcutLaunchDispatcher.launch(
                    context = context,
                    packageName = config.targetPackage,
                    intent = intent,
                    exportedLaunch = { target ->
                        startActivity(context, target, settings, longPressTriggered, joinExistingTask)
                    },
                    onFailure = { failure ->
                        ShortcutLaunchDispatcher.showFailure(context, failure)
                    },
                    windowMode = windowModeFor(settings, longPressTriggered),
                )
            } else {
                startActivity(context, intent, settings, longPressTriggered, joinExistingTask)
            }
        }.getOrElse {
            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * 预热过（[joinExistingTask] = true）时**普通启动**，让 Intent 落进刚建好的 freeform 任务；
     * 否则沿用原来的 `FreeWindowLauncher.launch`（ActivityOptions 带 bounds）。
     */
    private fun startActivity(
        context: Context,
        intent: Intent,
        settings: AppSettings,
        longPressTriggered: Boolean,
        joinExistingTask: Boolean,
    ): Boolean {
        return runCatching {
            val fullscreen = settings.shouldLaunchFullscreen(longPressTriggered)
            if (joinExistingTask && !fullscreen && settings.freeWindowEnabled) {
                context.startActivity(intent)
            } else {
                FreeWindowLauncher.launch(context, intent, settings, fullscreen)
            }
            true
        }.getOrDefault(false)
    }

    private fun canBootstrap(
        shortcut: ActivityShortcut,
        settings: AppSettings,
        longPressTriggered: Boolean,
    ): Boolean {
        if (!settings.freeWindowEnabled || settings.shouldLaunchFullscreen(longPressTriggered)) return false
        if (ActivityShortcutShellSupport.isShellShortcut(shortcut)) return false
        if (ActivityShortcutImageSupport.isImageShortcut(shortcut)) return false
        if (ActivityShortcutFileSupport.isFileShortcut(shortcut)) return false
        return packageForBootstrap(shortcut).isNotBlank()
    }

    /** 预热需要目标包名；INTENT 条目可能只存了 URI，从 component / package 里补。 */
    private fun packageForBootstrap(shortcut: ActivityShortcut): String {
        if (shortcut.packageName.isNotBlank()) return shortcut.packageName
        val uri = shortcut.intentUris.firstOrNull() ?: return ""
        return runCatching {
            val intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
            intent.component?.packageName ?: intent.`package`.orEmpty()
        }.getOrDefault("")
    }

    private fun windowModeFor(settings: AppSettings, longPressTriggered: Boolean): Int? =
        if (settings.freeWindowEnabled && !settings.shouldLaunchFullscreen(longPressTriggered)) {
            settings.resolvedFreeWindowMode().windowingMode
        } else {
            null
        }
}

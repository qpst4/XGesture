package com.slideindex.app.duallauncher

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.GestureShortcutPayload
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType

/**
 * 双环槽位与圆环槽位共用同一套动作/应用/快捷方式选择器，这里只做存储形态的互转。
 *
 * 双环槽位保存的是 `GestureAction.type + raw payload`；快速启动器条目则按自身类型编码。
 * 转换必须保证转一圈后执行目标不变，图标/自定义图标不在双环 MVP 范围内。
 */
internal fun DualRingSlot.toQuickLauncherItem(): QuickLauncherItem? {
    val action = GestureAction.from(GestureActionType.fromId(actionTypeId), actionPayload)
    return when (action) {
        is GestureAction.LaunchApp -> QuickLauncherItem.app(
            packageName = action.packageName,
            label = label,
            cloneUserId = action.cloneUserId,
        )
        is GestureAction.LaunchShortcut -> action.toQuickLauncherItem(label)
        else -> QuickLauncherItem.action(action, label)
    }
}

internal fun QuickLauncherItem.toDualRingSlot(): DualRingSlot? = when (type) {
    QuickLauncherItemType.APP -> DualRingSlot(
        label = label.ifBlank { appTarget?.packageName ?: payload },
        actionTypeId = GestureActionType.LAUNCH_APP.id,
        actionPayload = payload,
    )
    QuickLauncherItemType.ACTION -> {
        val action = QuickLauncherItemCodec.parseActionPayload(payload)
        if (action == null || action is GestureAction.None) {
            null
        } else {
            DualRingSlot(
                label = label,
                actionTypeId = action.type.id,
                actionPayload = action.toDualRingPayload(),
            )
        }
    }
    QuickLauncherItemType.SHORTCUT -> toLaunchShortcut()?.let { action ->
        DualRingSlot(
            label = label.ifBlank { action.label },
            actionTypeId = action.type.id,
            actionPayload = action.payloadKey,
        )
    }
    QuickLauncherItemType.WIDGET,
    QuickLauncherItemType.FOLDER,
    -> null
}

private fun GestureAction.toDualRingPayload(): String = when (this) {
    is GestureAction.LaunchApp -> AppTarget.encode(packageName, cloneUserId)
    is GestureAction.LaunchShortcut -> payloadKey
    else -> payload
}

private fun QuickLauncherItem.toLaunchShortcut(): GestureAction.LaunchShortcut? {
    if (type != QuickLauncherItemType.SHORTCUT) return null
    QuickLauncherItemCodec.parseIntentPayload(payload)?.let { intentUri ->
        return GestureAction.LaunchShortcut.intent(
            intentUri = intentUri,
            label = label,
            hostPackage = GestureShortcutPayload.intentHostPackage(payload),
        )
    }
    QuickLauncherItemCodec.parseIntentListPayload(payload)?.let { intentUris ->
        return GestureAction.LaunchShortcut.intents(
            intentUris = intentUris,
            label = label,
            hostPackage = GestureShortcutPayload.intentHostPackage(payload),
        )
    }
    QuickLauncherItemCodec.parseShortcutPayload(payload)?.let { (pkg, id) ->
        return GestureAction.LaunchShortcut.dynamic(pkg, id, label)
    }
    return GestureAction.LaunchShortcut.component(payload, label)
}

private fun GestureAction.LaunchShortcut.toQuickLauncherItem(slotLabel: String): QuickLauncherItem {
    val effectiveLabel = slotLabel.ifBlank { label }
    return when (val decoded = GestureShortcutPayload.decode(payloadKey)) {
        is GestureShortcutPayload.Decoded.Dynamic ->
            QuickLauncherItem.dynamicShortcut(decoded.packageName, decoded.shortcutId, effectiveLabel)
        is GestureShortcutPayload.Decoded.Component ->
            QuickLauncherItem.shortcut(decoded.componentFlat, effectiveLabel)
        is GestureShortcutPayload.Decoded.IntentShortcut ->
            QuickLauncherItem.intentShortcut(
                intentUri = decoded.intentUri,
                label = effectiveLabel,
                hostPackage = GestureShortcutPayload.intentHostPackage(payloadKey),
            )
        is GestureShortcutPayload.Decoded.IntentsShortcut ->
            QuickLauncherItem.intentShortcuts(
                intentUris = decoded.intentUris,
                label = effectiveLabel,
                hostPackage = GestureShortcutPayload.intentHostPackage(payloadKey),
            )
        null -> QuickLauncherItem.action(this, effectiveLabel)
    }
}

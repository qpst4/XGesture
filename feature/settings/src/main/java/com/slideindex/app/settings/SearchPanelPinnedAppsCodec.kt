package com.slideindex.app.settings

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import java.util.Base64

/**
 * 搜索面板「固定项（应用 / 动作 / 快捷方式）」列表的编解码。
 *
 * 与 [HolographicLauncherAppPackagesCodec] 同一套做法：DataStore 的 `stringSetPreferencesKey`
 * 不保证顺序，而固定项**按用户排列的顺序显示**，所以存成「单元素 Set 的一根编码串」。
 *
 * 条目格式：
 * - 应用：裸包名（主实例）或 `包名\u0002userId`（分身），与旧版完全兼容；
 * - 动作 / 快捷方式：`!act:<typeId>:<base64url(payload)>`，包名不可能以 `!` 开头，
 *   且 Base64URL 不含 [ENTRY_SEPARATOR]，因此不会与旧数据或分隔符冲突。
 */
object SearchPanelPinnedAppsCodec {

    /** 固定项数量上限：一屏 dock 再多也放不下，超过这个数没有意义。 */
    const val MAX_ENTRIES = 20

    /** ASCII RS，包名和 Base64URL 里都不可能出现。 */
    private const val ENTRY_SEPARATOR = '\u001E'

    /** 分身分隔符（与 `AppTarget` 保持一致）。 */
    private const val CLONE_SEPARATOR = '\u0002'

    /** 非应用固定项（动作 / 快捷方式）前缀。 */
    private const val ACTION_PREFIX = "!act:"

    fun encode(targets: List<String>): Set<String> {
        val normalized = normalize(targets)
        if (normalized.isEmpty()) return emptySet()
        return setOf(normalized.joinToString(ENTRY_SEPARATOR.toString()))
    }

    fun decode(encoded: Set<String>?): List<String> {
        val raw = encoded?.firstOrNull() ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return normalize(raw.split(ENTRY_SEPARATOR))
    }

    /** 判断某条目标键是否是动作 / 快捷方式条目（非裸应用键）。 */
    fun isActionTarget(target: String): Boolean = target.startsWith(ACTION_PREFIX)

    /** 将任意 [GestureAction] 编码为固定项目标键；[GestureAction.LaunchApp] 保持原应用键格式。 */
    fun encodeAction(action: GestureAction): String {
        if (action is GestureAction.LaunchApp) {
            return if (action.cloneUserId > 0) {
                "${action.packageName}$CLONE_SEPARATOR${action.cloneUserId}"
            } else {
                action.packageName
            }
        }
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(action.payload.toByteArray(Charsets.UTF_8))
        return "$ACTION_PREFIX${action.type.id}:$payload"
    }

    /** 将固定项目标键解码为 [GestureAction]；损坏条目返回 null。 */
    fun decodeAction(target: String): GestureAction? {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return null
        if (!isActionTarget(trimmed)) {
            val sep = trimmed.indexOf(CLONE_SEPARATOR)
            return if (sep < 0) {
                GestureAction.LaunchApp(packageName = trimmed)
            } else {
                val pkg = trimmed.substring(0, sep)
                if (pkg.isEmpty()) return null
                val userId = trimmed.substring(sep + 1).toIntOrNull() ?: 0
                GestureAction.LaunchApp(packageName = pkg, cloneUserId = userId)
            }
        }
        val body = trimmed.removePrefix(ACTION_PREFIX)
        val sep = body.indexOf(':')
        if (sep <= 0) return null
        val typeId = body.substring(0, sep).toIntOrNull() ?: return null
        val type = GestureActionType.fromStoredId(typeId) ?: return null
        val payload = runCatching {
            String(Base64.getUrlDecoder().decode(body.substring(sep + 1)), Charsets.UTF_8)
        }.getOrNull() ?: return null
        return GestureAction.from(type, payload)
    }

    /** 去掉空项与重复项（保留首次出现的顺序），并夹住长度上限。 */
    fun normalize(targets: List<String>): List<String> {
        val seen = LinkedHashSet<String>(targets.size)
        targets.forEach { target ->
            val trimmed = target.trim()
            if (trimmed.isNotEmpty()) seen += trimmed
        }
        return seen.take(MAX_ENTRIES)
    }
}

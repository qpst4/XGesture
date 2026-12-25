package com.slideindex.app.appcontrol

import android.os.Build
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.util.TaskManagerUtil

internal enum class NetworkChangeFailure {
    UNSUPPORTED,
    NO_PRIVILEGE,
    INVALID_PACKAGE,
    COMMAND_FAILED,
    VERIFY_FAILED,
}

internal data class NetworkToggleResult(
    val success: Boolean = false,
    val blocked: Boolean,
    val failure: NetworkChangeFailure? = null,
    val detail: String = "",
)

internal data class NetworkRulesSnapshot(
    val blockedPackages: Set<String> = emptySet(),
    val failure: NetworkChangeFailure? = null,
    val detail: String = "",
)

/**
 * 按应用联网限制：走 Android 12+ 系统自带的 OEM deny chain 3，不创建 VPN。
 *
 * 命令由 shell/root 身份执行（现有 Shizuku/Root 通道）。这里不写任何自定义持久化：
 * 系统链才是真源，页面加载时重新读取；因此换机/重装/卸载后不会留下本应用自己的「影子状态」。
 * 所有方法都会访问 binder/shell，调用方必须放在 IO 线程。
 */
internal object AppNetworkControl {
    private const val MIN_SDK = Build.VERSION_CODES.S
    private const val QUERY_BATCH_SIZE = 80
    private const val COMMAND_TIMEOUT_MS = 15_000L
    private val PACKAGE_NAME = Regex("""^[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+$""")
    private val PACKAGE_STATE = Regex(
        """([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+):(allow|deny|allowed|denied|true|false|enabled|disabled|enable|disable)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun isSupported(sdk: Int = Build.VERSION.SDK_INT): Boolean = sdk >= MIN_SDK

    fun isValidPackageName(raw: String): Boolean = PACKAGE_NAME.matches(raw)

    /**
     * 多个只读 `get` 串成一条 shell 调用，避免每安装包一次 binder 往返。
     * 包名先按 `PACKAGE_NAME` 白名单过滤，再进 shell；不用拼接原始用户输入。
     */
    fun buildBatchQueryCommand(packageNames: Collection<String>): String =
        packageNames.asSequence()
            .filter(::isValidPackageName)
            .distinct()
            .joinToString("; ") { "cmd connectivity get-package-networking-enabled '$it'" }

    /** `chain:enabled` / `chain:disabled`；异常文本返回 null。 */
    fun parseChainEnabled(output: String): Boolean? {
        val normalized = output.trim().lowercase()
        return when {
            normalized.contains("chain:disabled") -> false
            normalized.contains("chain:enabled") -> true
            else -> null
        }
    }

    /**
     * 输出行形如 `com.example.app:allow` / `com.example.app:deny`。
     * 实测 Shizuku 的降级提示可能直接拼在首个包名前面（无换行），所以不能假设包名一定在行首。
     * 返回「这个包当前是否被系统实际拒绝联网」；只保留 wanted 里的包名。
     */
    fun parseBlockedStates(output: String, wanted: Set<String>): Map<String, Boolean> {
        val parsed = linkedMapOf<String, Boolean>()
        output.lineSequence().forEach { rawLine ->
            PACKAGE_STATE.findAll(rawLine).forEach { match ->
                val packageName = match.groupValues[1]
                if (packageName !in wanted) return@forEach
                val blocked = when (match.groupValues[2].lowercase()) {
                    "allow", "allowed", "true", "enabled", "enable" -> false
                    "deny", "denied", "false", "disabled", "disable" -> true
                    else -> null
                }
                if (blocked != null) parsed[packageName] = blocked
            }
        }
        return parsed
    }

    fun readBlockedPackages(packages: Collection<String>): NetworkRulesSnapshot {
        if (!isSupported()) return NetworkRulesSnapshot(failure = NetworkChangeFailure.UNSUPPORTED)
        if (!TaskManagerUtil.hasPrivilegedAccess()) {
            return NetworkRulesSnapshot(failure = NetworkChangeFailure.NO_PRIVILEGE)
        }
        val wanted = packages.filter(::isValidPackageName).distinct().toSet()
        if (wanted.isEmpty()) return NetworkRulesSnapshot()

        val chain = runShell("cmd connectivity get-chain3-enabled")
        if (!chain.success) {
            return NetworkRulesSnapshot(
                failure = NetworkChangeFailure.COMMAND_FAILED,
                detail = "get-chain3-enabled exit=${chain.exitCode}: ${chain.output.take(240)}",
            )
        }
        val chainEnabled = parseChainEnabled(chain.output)
            ?: return NetworkRulesSnapshot(
                failure = NetworkChangeFailure.COMMAND_FAILED,
                detail = "unrecognized chain state: ${chain.output.take(240)}",
            )
        // 帮助文本明确写着：chain 关闭时 deny bit 不生效，所以此时没有任何包被本功能断网。
        if (!chainEnabled) return NetworkRulesSnapshot()

        val parsed = linkedMapOf<String, Boolean>()
        wanted.chunked(QUERY_BATCH_SIZE).forEach { batch ->
            val result = runShell(buildBatchQueryCommand(batch))
            if (!result.success && result.output.isBlank()) {
                return NetworkRulesSnapshot(
                    failure = NetworkChangeFailure.COMMAND_FAILED,
                    detail = "query exit=${result.exitCode}: ${result.output.take(240)}",
                )
            }
            parsed.putAll(parseBlockedStates(result.output, batch.toSet()))
        }
        if (parsed.isEmpty()) {
            return NetworkRulesSnapshot(
                failure = NetworkChangeFailure.COMMAND_FAILED,
                detail = "no package networking state parsed (queried=${wanted.size})",
            )
        }
        return NetworkRulesSnapshot(
            blockedPackages = parsed.filterValues { it }.keys,
            detail = if (parsed.size < wanted.size) {
                "unparsed=${wanted.size - parsed.size}/${wanted.size}"
            } else {
                ""
            },
        )
    }

    fun setBlocked(packageName: String, blocked: Boolean): NetworkToggleResult {
        if (!isSupported()) return NetworkToggleResult(false, blocked, NetworkChangeFailure.UNSUPPORTED)
        if (!TaskManagerUtil.hasPrivilegedAccess()) {
            return NetworkToggleResult(false, blocked, NetworkChangeFailure.NO_PRIVILEGE)
        }
        if (!isValidPackageName(packageName)) {
            return NetworkToggleResult(false, blocked, NetworkChangeFailure.INVALID_PACKAGE)
        }

        val chain = runShell("cmd connectivity get-chain3-enabled")
        val wasEnabled = if (chain.success) parseChainEnabled(chain.output) else null
        if (blocked && !chain.success) {
            return NetworkToggleResult(
                failure = NetworkChangeFailure.COMMAND_FAILED,
                blocked = blocked,
                detail = "get-chain3-enabled exit=${chain.exitCode}: ${chain.output.take(240)}",
            )
        }
        var enabledByUs = false
        if (blocked && wasEnabled != true) {
            val enable = runShell("cmd connectivity set-chain3-enabled true")
            if (!enable.success) {
                return NetworkToggleResult(
                    failure = NetworkChangeFailure.COMMAND_FAILED,
                    blocked = blocked,
                    detail = "set-chain3-enabled exit=${enable.exitCode}: ${enable.output.take(240)}",
                )
            }
            enabledByUs = true
        }

        val allow = !blocked
        val set = runShell(
            "cmd connectivity set-package-networking-enabled $allow '$packageName'"
        )
        if (!set.success) {
            if (enabledByUs) runShell("cmd connectivity set-chain3-enabled false")
            return NetworkToggleResult(
                failure = NetworkChangeFailure.COMMAND_FAILED,
                blocked = blocked,
                detail = "set-package-networking-enabled exit=${set.exitCode}: ${set.output.take(240)}",
            )
        }

        val verify = runShell("cmd connectivity get-package-networking-enabled '$packageName'")
        val observed = parseBlockedStates(verify.output, setOf(packageName))[packageName]
        if (verify.success && observed == blocked) {
            return NetworkToggleResult(success = true, blocked = blocked)
        }
        return NetworkToggleResult(
            success = false,
            blocked = blocked,
            failure = NetworkChangeFailure.VERIFY_FAILED,
            detail = "verify exit=${verify.exitCode}, observed=$observed: ${verify.output.take(240)}",
        )
    }

    private fun runShell(command: String): TaskManagerUtil.ShellCommandResult =
        TaskManagerUtil.runShellCommandLine(
            command = command,
            useRoot = PrivilegeGateway.isRootMode(),
            timeoutMs = COMMAND_TIMEOUT_MS,
        )
}

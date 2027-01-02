package com.slideindex.app.eta.agent.magpie

import android.content.Context
import java.io.File

/** Magpie 本机网关的私有存储布局，运行数据与可卸载的二进制分开保存。 */
internal object MagpieStorage {
    private const val ROOT_DIR = "magpie"
    private const val GATEWAY_HOST = "127.0.0.1"
    private const val GATEWAY_PORT = 3425

    fun rootDir(context: Context): File = File(context.filesDir, ROOT_DIR)

    fun runtimeDir(context: Context): File = File(rootDir(context), "runtime")

    fun currentDir(context: Context): File = File(runtimeDir(context), "current")

    fun installingDir(context: Context): File = File(runtimeDir(context), "installing")

    fun previousDir(context: Context): File = File(runtimeDir(context), "previous")

    fun binaryFile(context: Context): File = File(currentDir(context), "magpie")

    fun markerFile(context: Context): File = File(rootDir(context), "install-status")

    fun dataDir(context: Context): File = File(rootDir(context), "data")

    fun logFile(context: Context): File = File(rootDir(context), "logs/gateway.log")

    fun pidFile(context: Context): File = File(rootDir(context), "logs/gateway.pid")

    fun webKeyFile(context: Context): File = File(dataDir(context), ".web-key")

    fun cacheDir(context: Context): File = File(context.cacheDir, "magpie")

    fun artifactDir(context: Context): File = File(context.cacheDir, "magpie-installer")

    /**
     * 通过 nativeLibraryDir 内的 proot 加载器运行应用私有目录中的二进制。
     * Android 禁止以应用身份直接 exec 私有目录里的可执行文件，proot 只负责加载，
     * guest 仍以当前应用 UID 运行，不申请 Root。
     */
    fun processBuilder(
        context: Context,
        binary: File,
        arguments: List<String>,
        webKey: String?,
        pidFile: File? = null,
    ): ProcessBuilder {
        val nativeDirectory = File(context.applicationInfo.nativeLibraryDir)
        val prootExec = File(nativeDirectory, "libproot_exec.so")
        val prootLoader = File(nativeDirectory, "libproot_loader.so")
        check(prootExec.isFile && prootLoader.isFile) { "proot_loader_missing" }
        val temporaryDirectory = File(cacheDir(context), "proot").apply { mkdirs() }
        val prootCommand = listOf(
            prootExec.absolutePath,
            "--root-id",
            "--link2symlink",
            "--kill-on-exit",
            "--sysvipc",
            "-r",
            "/",
            "-w",
            "/",
            binary.absolutePath,
        ) + arguments
        val command = if (pidFile == null) {
            prootCommand
        } else {
            pidFile.parentFile?.mkdirs()
            listOf(
                "/system/bin/sh",
                "-c",
                "echo \$\$ > \"\$1\"; shift; exec \"\$@\"",
                "magpie",
                pidFile.absolutePath,
            ) + prootCommand
        }
        val builder = ProcessBuilder(command).directory(context.filesDir)
        configureEnvironment(builder, context, webKey)
        builder.environment()["PROOT_LOADER"] = prootLoader.absolutePath
        builder.environment()["PROOT_TMP_DIR"] = temporaryDirectory.absolutePath
        return builder
    }

    private fun configureEnvironment(
        builder: ProcessBuilder,
        context: Context,
        webKey: String?,
    ): ProcessBuilder {
        val data = dataDir(context).apply { mkdirs() }
        val cache = cacheDir(context).apply { mkdirs() }
        val environment = builder.environment()
        environment["HOME"] = data.absolutePath
        environment["XDG_CONFIG_HOME"] = data.absolutePath
        environment["XDG_CACHE_HOME"] = cache.absolutePath
        environment["TMPDIR"] = cache.absolutePath
        environment["MAGPIE_NO_KEYCHAIN"] = "1"
        environment["MAGPIE_ADDR"] = "$GATEWAY_HOST:$GATEWAY_PORT"
        if (webKey == null) {
            environment.remove("MAGPIE_WEB_KEY")
        } else {
            environment["MAGPIE_WEB_KEY"] = webKey
        }
        environment.remove("LD_PRELOAD")
        val inheritedPath = environment["PATH"].orEmpty()
        if ("/system/bin" !in inheritedPath.split(':')) {
            environment["PATH"] = listOf("/system/bin", "/system/xbin", inheritedPath)
                .filter { it.isNotBlank() }
                .joinToString(":")
        }
        return builder
    }

    fun readPid(context: Context): Long? =
        runCatching { pidFile(context).readText().trim().toLong() }.getOrNull()

    fun clearPid(context: Context) {
        runCatching { pidFile(context).delete() }
    }

    fun managedPid(context: Context): Long? {
        val tracked = readPid(context)
        if (tracked != null) {
            if (isMagpieProcess(context, tracked)) return tracked
            clearPid(context)
        }
        return magpieProcessIds(context).firstOrNull()
    }

    fun isMagpieProcess(context: Context, pid: Long): Boolean {
        val commandLine = runCatching {
            File("/proc/$pid/cmdline").readBytes().toString(Charsets.UTF_8)
        }.getOrNull()
        return commandLine?.contains(binaryFile(context).absolutePath) == true
    }

    /** 加载器和 proot 内的 guest 都是应用 UID 的独立进程，停止时必须一并处理。 */
    fun magpieProcessIds(context: Context): List<Long> {
        val binaryPath = binaryFile(context).absolutePath
        val selfPid = android.os.Process.myPid().toLong()
        return runCatching {
            File("/proc").listFiles().orEmpty().mapNotNull { directory ->
                val pid = directory.name.toLongOrNull() ?: return@mapNotNull null
                if (pid == selfPid) return@mapNotNull null
                val commandLine = runCatching {
                    File(directory, "cmdline").readBytes().toString(Charsets.UTF_8)
                }.getOrNull() ?: return@mapNotNull null
                pid.takeIf { commandLine.contains(binaryPath) }
            }
        }.getOrDefault(emptyList())
    }
}

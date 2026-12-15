// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import java.io.File
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 解析当前桌面端启动方式并在退出清理后以完全脱离的独立 cgroup / 会话拉起新进程，
 * 用于在重新安装或升级替换磁盘 JAR 后原地快速重启。
 */
object DesktopAppRestarter {
    private const val DEFAULT_MAIN_CLASS = "im.yunluo7.hikaria.MainKt"
    private const val ARCH_PACKAGED_LAUNCHER = "/opt/hikaria-desktop/bin/Hikaria"
    private const val ARCH_WRAPPER_LAUNCHER = "/usr/bin/hikaria"
    private val MAC_APP_BINARY_REGEX = Regex("""^(.+\.app)/Contents/MacOS/.+$""")
    private val SYSTEMD_RUN_CANDIDATES = listOf("/usr/bin/systemd-run", "/bin/systemd-run")
    private val SETSID_CANDIDATES = listOf("/usr/bin/setsid", "/bin/setsid", "/usr/sbin/setsid")
    private val POSIX_ENV_NAME_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private const val MAX_SYSTEMD_ENV_VALUE_LENGTH = 4096
    // jpackage / libjli 在进程内注入的内部重入标记；若继承给新进程会跳过 cfg 解析并直接打印 java 用法后退出
    private val LAUNCHER_INTERNAL_ENV_KEYS = setOf(
        "_JPACKAGE_LAUNCHER",
        "_JAVA_VERSION_SET",
        "_JAVA_SPLASH_FILE",
        "_JAVA_SPLASH_JAR",
    )
    private val LAUNCHER_INTERNAL_ENV_PREFIXES = listOf("JAVA_MAIN_CLASS_")
    private val EXCLUDED_SYSTEMD_ENV_KEYS = LAUNCHER_INTERNAL_ENV_KEYS + setOf(
        // 一次性启动激活标识，避免新实例复用过期的焦点/启动令牌
        "XDG_ACTIVATION_TOKEN",
        "DESKTOP_STARTUP_ID",
        // systemd 单元实例运行时变量
        "INVOCATION_ID",
        "JOURNAL_STREAM",
        "SYSTEMD_EXEC_PID",
        "MANAGERPID",
        "MANAGERPIDFDID",
        "MEMORY_PRESSURE_WATCH",
        "MEMORY_PRESSURE_WRITE",
        "NOTIFY_SOCKET",
        "WATCHDOG_PID",
        "WATCHDOG_USEC",
        "LISTEN_PID",
        "LISTEN_FDS",
        "LISTEN_FDNAMES",
        "MAINPID",
        "PIDFILE",
        "CREDENTIALS_DIRECTORY",
        "RUNTIME_DIRECTORY",
        "STATE_DIRECTORY",
        "CACHE_DIRECTORY",
        "LOGS_DIRECTORY",
        "CONFIGURATION_DIRECTORY",
        // shell / 进程级瞬态变量
        "_",
        "SHLVL",
        "OLDPWD",
        "PWD",
        // AppImage 临时挂载变量（重启时新进程会重新挂载）
        "APPIMAGE",
        "APPDIR",
        "ARGV0",
        "OWD",
    )
    private val EXCLUDED_SYSTEMD_ENV_PREFIXES = LAUNCHER_INTERNAL_ENV_PREFIXES + listOf("SYSTEMD_INVOCATION_")
    private const val POSIX_WAIT_AND_EXEC_SCRIPT =
        """pid="${'$'}1"; log="${'$'}2"; shift 2; i=0; while [ "${'$'}i" -lt 50 ] && kill -0 "${'$'}pid" 2>/dev/null; do sleep 0.1; i=${'$'}((i + 1)); done; if [ -n "${'$'}log" ]; then printf '[%s] old pid=%s exited (polls=%s), exec:' "${'$'}(date -Iseconds 2>/dev/null || echo now)" "${'$'}pid" "${'$'}i" >> "${'$'}log" 2>/dev/null; printf ' %s' "${'$'}@" >> "${'$'}log" 2>/dev/null; printf '\n' >> "${'$'}log" 2>/dev/null; fi; exec "${'$'}@" </dev/null >/dev/null 2>&1"""
    private const val POSIX_DOUBLE_FORK_SHELL =
        """script="${'$'}1"; shift; nohup /bin/sh -c "${'$'}script" _ "${'$'}@" </dev/null >/dev/null 2>&1 &"""

    /**
     * 在启动时提前加载关键类并探测启动路径，避免升级覆盖磁盘 JAR 后首次点击重启触发类加载失败。
     */
    fun preload() {
        runCatching {
            resolveRestartCommand()
            findSystemdRunPath()
            findSetsidPath()
            ProcessBuilder(emptyList())
        }
    }

    internal fun stripDeletedSuffix(path: String): String =
        path.removeSuffix(" (deleted)").trim()

    fun resolveRestartCommand(): List<String>? {
        val processInfo = runCatching { ProcessHandle.current().info() }.getOrNull()
        return resolveRestartCommand(
            osName = System.getProperty("os.name").orEmpty(),
            appImageEnv = System.getenv("APPIMAGE"),
            jpackageAppPath = System.getProperty("jpackage.app-path"),
            processCommand = processInfo?.command()?.orElse(null),
            processArgs = processInfo?.arguments()?.orElse(null)?.toList().orEmpty(),
            jvmInputArgs = null,
            javaHome = System.getProperty("java.home"),
            classPath = System.getProperty("java.class.path"),
            sunJavaCommand = System.getProperty("sun.java.command"),
        )
    }

    internal fun resolveRestartCommand(
        osName: String,
        appImageEnv: String?,
        jpackageAppPath: String?,
        processCommand: String?,
        processArgs: List<String>,
        jvmInputArgs: List<String>?,
        javaHome: String?,
        classPath: String?,
        sunJavaCommand: String?,
        fileExists: (String) -> Boolean = { File(it).isFile },
        isDirectory: (String) -> Boolean = { File(it).isDirectory },
        isExecutable: (String) -> Boolean = { File(it).let { f -> f.isFile && f.canExecute() } },
    ): List<String>? {
        val lowerOs = osName.lowercase(Locale.ROOT)
        val isWindows = lowerOs.contains("win")
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        val cleanArgs = processArgs.filter { it.isNotBlank() }

        // 1. Linux AppImage
        if (!isWindows && !isMac && !appImageEnv.isNullOrBlank()) {
            val cleanAppImage = stripDeletedSuffix(appImageEnv)
            if (cleanAppImage.isNotBlank() && fileExists(cleanAppImage)) {
                return listOf(cleanAppImage) + cleanArgs
            }
        }

        // 2. macOS .app bundle（通过 open -n 重新打开 .app 包，确保升级替换后加载新 Bundle）
        if (isMac) {
            val candidates = listOfNotNull(jpackageAppPath, processCommand)
                .map { stripDeletedSuffix(it) }
                .filter { it.isNotBlank() }
            for (candidate in candidates) {
                val bundlePath = MAC_APP_BINARY_REGEX.matchEntire(candidate)?.groupValues?.get(1)
                if (bundlePath != null && isDirectory(bundlePath)) {
                    return if (cleanArgs.isNotEmpty()) {
                        listOf("open", "-n", bundlePath, "--args") + cleanArgs
                    } else {
                        listOf("open", "-n", bundlePath)
                    }
                }
            }
        }

        // 3. jpackage 原生启动器（覆盖 Linux / Windows / 其他安装包）
        if (!jpackageAppPath.isNullOrBlank()) {
            val cleanPath = stripDeletedSuffix(jpackageAppPath)
            if (!isWindows && !isMac && cleanPath == ARCH_PACKAGED_LAUNCHER && isExecutable(ARCH_WRAPPER_LAUNCHER)) {
                return listOf(ARCH_WRAPPER_LAUNCHER) + cleanArgs
            }
            if (cleanPath.isNotBlank() && fileExists(cleanPath)) {
                return listOf(cleanPath) + cleanArgs
            }
        }

        // 4. 直接启动的原生可执行文件（排除 java/javaw）
        if (!processCommand.isNullOrBlank()) {
            val cleanCmd = stripDeletedSuffix(processCommand)
            val exeName = File(cleanCmd).name.lowercase(Locale.ROOT)
            val isJavaLauncher = exeName == "java" || exeName == "javaw" || exeName == "java.exe" || exeName == "javaw.exe"
            if (!isJavaLauncher && cleanCmd.isNotBlank()) {
                if (!isWindows && !isMac && cleanCmd == ARCH_PACKAGED_LAUNCHER && isExecutable(ARCH_WRAPPER_LAUNCHER)) {
                    return listOf(ARCH_WRAPPER_LAUNCHER) + cleanArgs
                }
                if (fileExists(cleanCmd)) {
                    return listOf(cleanCmd) + cleanArgs
                }
            }
        }

        // 5. JVM 开发/JAR 运行回退（仅此时才反射读取 java.management，避免精简 jlink 运行时缺少该模块时崩溃）
        val javaExecutable = resolveJavaExecutable(
            isWindows = isWindows,
            javaHome = javaHome,
            processCommand = processCommand,
            fileExists = fileExists,
        ) ?: return null

        val cp = classPath?.takeIf { it.isNotBlank() } ?: return null
        val effectiveJvmArgs = jvmInputArgs ?: readJvmInputArgumentsReflectively()
        val filteredJvmArgs = effectiveJvmArgs.filterNot { arg ->
            arg.startsWith("-agentlib:jdwp") || arg.startsWith("-Xrunjdwp")
        }
        val (mainClass, mainArgs) = parseSunJavaCommand(sunJavaCommand)
        return buildList {
            add(javaExecutable)
            addAll(filteredJvmArgs)
            add("-cp")
            add(cp)
            add(mainClass)
            addAll(mainArgs)
        }
    }

    private fun readJvmInputArgumentsReflectively(): List<String> = runCatching {
        val factoryClass = Class.forName("java.lang.management.ManagementFactory")
        val mxBean = factoryClass.getMethod("getRuntimeMXBean").invoke(null) ?: return@runCatching emptyList()
        @Suppress("UNCHECKED_CAST")
        (mxBean.javaClass.getMethod("getInputArguments").invoke(mxBean) as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
    }.getOrDefault(emptyList())

    private fun resolveJavaExecutable(
        isWindows: Boolean,
        javaHome: String?,
        processCommand: String?,
        fileExists: (String) -> Boolean,
    ): String? {
        val binName = if (isWindows) "java.exe" else "java"
        if (!javaHome.isNullOrBlank()) {
            val sep = if (javaHome.endsWith("/") || javaHome.endsWith("\\")) "" else File.separator
            val candidate = "${javaHome}${sep}bin${File.separator}$binName"
            if (fileExists(candidate)) return candidate
        }
        if (!processCommand.isNullOrBlank()) {
            val cleanCmd = stripDeletedSuffix(processCommand)
            val exeName = File(cleanCmd).name.lowercase(Locale.ROOT)
            if ((exeName == "java" || exeName == "javaw" || exeName == "java.exe" || exeName == "javaw.exe") &&
                fileExists(cleanCmd)
            ) {
                return cleanCmd
            }
        }
        return null
    }

    private fun parseSunJavaCommand(sunJavaCommand: String?): Pair<String, List<String>> {
        val tokens = sunJavaCommand
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.split(Regex("""\s+"""))
            ?: return DEFAULT_MAIN_CLASS to emptyList()
        val mainClass = tokens.firstOrNull()?.takeIf { it.isNotBlank() } ?: DEFAULT_MAIN_CLASS
        return mainClass to tokens.drop(1)
    }

    internal fun findSystemdRunPath(
        isExecutable: (String) -> Boolean = { File(it).let { f -> f.isFile && f.canExecute() } },
    ): String? = SYSTEMD_RUN_CANDIDATES.firstOrNull(isExecutable)

    internal fun findSetsidPath(
        isExecutable: (String) -> Boolean = { File(it).let { f -> f.isFile && f.canExecute() } },
    ): String? = SETSID_CANDIDATES.firstOrNull(isExecutable)

    private fun escapePowerShellSingleQuoted(value: String): String =
        value.replace("'", "''")

    /**
     * PowerShell 5.1 的 `Start-Process -ArgumentList @(...)` 会直接用空格拼接各元素而不会自动加引号；
     * 若参数包含空白、双引号或为空串，则按 Win32 CommandLineToArgvW 规则包裹并转义。
     */
    internal fun quoteWin32ArgumentIfNeeded(arg: String): String {
        if (arg.isNotEmpty() && arg.none { it.isWhitespace() || it == '"' }) {
            return arg
        }
        val sb = StringBuilder(arg.length + 4)
        sb.append('"')
        var backslashes = 0
        for (ch in arg) {
            when (ch) {
                '\\' -> backslashes++
                '"' -> {
                    repeat(backslashes * 2 + 1) { sb.append('\\') }
                    sb.append('"')
                    backslashes = 0
                }
                else -> {
                    if (backslashes > 0) {
                        repeat(backslashes) { sb.append('\\') }
                        backslashes = 0
                    }
                    sb.append(ch)
                }
            }
        }
        if (backslashes > 0) {
            repeat(backslashes * 2) { sb.append('\\') }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun selectSystemdForwardedEnv(env: Map<String, String>): List<Pair<String, String>> {
        val staleAppDir = env["APPDIR"]?.takeIf { it.isNotBlank() }
        return env.entries
            .asSequence()
            .filter { (key, value) ->
                key !in EXCLUDED_SYSTEMD_ENV_KEYS &&
                    EXCLUDED_SYSTEMD_ENV_PREFIXES.none { key.startsWith(it) } &&
                    POSIX_ENV_NAME_REGEX.matches(key) &&
                    value.isNotEmpty() &&
                    value.length <= MAX_SYSTEMD_ENV_VALUE_LENGTH &&
                    '\u0000' !in value &&
                    '\r' !in value &&
                    '\n' !in value &&
                    (staleAppDir == null || !value.contains(staleAppDir))
            }
            .sortedBy { it.key }
            .map { it.key to it.value }
            .toList()
    }

    internal fun buildSystemdRunLauncherCommand(
        systemdRunPath: String,
        command: List<String>,
        waitPid: Long,
        logPath: String = "",
        unitName: String = "hikaria-restart-${waitPid}-${System.nanoTime()}",
        env: Map<String, String> = System.getenv(),
    ): List<String> {
        require(command.isNotEmpty()) { "Restart command must not be empty" }
        return buildList {
            add(systemdRunPath)
            add("--user")
            add("--no-block")
            add("--collect")
            add("--unit=$unitName")
            add("--description=Hikaria Desktop Restart")
            for ((key, value) in selectSystemdForwardedEnv(env)) {
                add("--setenv=$key=$value")
            }
            add("--")
            add("/bin/sh")
            add("-c")
            add(POSIX_WAIT_AND_EXEC_SCRIPT)
            add("_")
            add(waitPid.toString())
            add(logPath)
            addAll(command)
        }
    }

    internal fun buildDetachedLauncherCommand(
        osName: String,
        command: List<String>,
        waitPid: Long,
        setsidPath: String? = findSetsidPath(),
        logPath: String = "",
    ): List<String> {
        require(command.isNotEmpty()) { "Restart command must not be empty" }
        val lowerOs = osName.lowercase(Locale.ROOT)
        val isWindows = lowerOs.contains("win")
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")

        if (isWindows) {
            val exe = escapePowerShellSingleQuoted(command.first())
            val args = command.drop(1)
            val startProcessPart = if (args.isEmpty()) {
                "Start-Process -FilePath '$exe'"
            } else {
                val argList = args.joinToString(", ") {
                    "'${escapePowerShellSingleQuoted(quoteWin32ArgumentIfNeeded(it))}'"
                }
                "Start-Process -FilePath '$exe' -ArgumentList @($argList)"
            }
            val psScript =
                "\$p = $waitPid; for (\$i = 0; \$i -lt 50; \$i++) { if (-not (Get-Process -Id \$p -ErrorAction SilentlyContinue)) { break }; Start-Sleep -Milliseconds 100 }; $startProcessPart"
            return listOf(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-WindowStyle",
                "Hidden",
                "-Command",
                psScript,
            )
        }

        if (!isMac && !setsidPath.isNullOrBlank()) {
            return listOf(
                setsidPath,
                "-f",
                "/bin/sh",
                "-c",
                POSIX_WAIT_AND_EXEC_SCRIPT,
                "_",
                waitPid.toString(),
                logPath,
            ) + command
        }

        return listOf(
            "/bin/sh",
            "-c",
            POSIX_DOUBLE_FORK_SHELL,
            "_",
            POSIX_WAIT_AND_EXEC_SCRIPT,
            waitPid.toString(),
            logPath,
        ) + command
    }

    private fun defaultRestartLogFile(): File? = runCatching {
        File(DesktopPaths.default().cacheDir, "last-restart.log")
    }.getOrNull()

    private fun writeLogLine(logFile: File?, line: String, overwrite: Boolean = false) {
        if (logFile == null) return
        runCatching {
            logFile.parentFile?.mkdirs()
            if (overwrite) {
                logFile.writeText("$line\n")
            } else {
                logFile.appendText("$line\n")
            }
        }
    }

    fun relaunchDetachedAfterExit(
        command: List<String>,
        currentPid: Long = ProcessHandle.current().pid(),
        logFile: File? = defaultRestartLogFile(),
    ): Result<Unit> = runCatching {
        require(command.isNotEmpty()) { "Restart command must not be empty" }
        val osName = System.getProperty("os.name").orEmpty()
        val lowerOs = osName.lowercase(Locale.ROOT)
        val isWindows = lowerOs.contains("win")
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        val logPath = logFile?.absolutePath.orEmpty()

        writeLogLine(
            logFile,
            "[${Instant.now()}] restart requested pid=$currentPid os=$osName appPath=${System.getProperty("jpackage.app-path")} cmd=${command.joinToString(" ")}",
            overwrite = true,
        )

        if (isWindows) {
            val launcherCmd = buildDetachedLauncherCommand(
                osName = osName,
                command = command,
                waitPid = currentPid,
                logPath = "",
            )
            val psResult = runCatching {
                startDetachedProcess(launcherCmd, sanitizePosixEnv = false)
            }
            if (psResult.isFailure) {
                writeLogLine(logFile, "powershell launch failed (${psResult.exceptionOrNull()?.message}), falling back to direct start")
                startDetachedProcess(command, sanitizePosixEnv = false)
            }
            return@runCatching
        }

        if (isMac) {
            val macLauncher = buildDetachedLauncherCommand(
                osName = osName,
                command = command,
                waitPid = currentPid,
                setsidPath = null,
                logPath = logPath,
            )
            val proc = startDetachedProcess(macLauncher, sanitizePosixEnv = true)
            val finished = proc.waitFor(3, TimeUnit.SECONDS)
            if (finished && proc.exitValue() != 0) {
                throw IllegalStateException("macOS detached launcher exited with status ${proc.exitValue()}")
            }
            return@runCatching
        }

        val failures = mutableListOf<String>()

        // Linux 策略 1：通过 systemd-run --user --no-block --collect 脱离当前 app-niri-*.scope 的 KillMode=control-group
        val systemdRunPath = findSystemdRunPath()
        if (systemdRunPath != null) {
            val unitName = "hikaria-restart-${currentPid}-${System.nanoTime()}"
            val systemdCmd = buildSystemdRunLauncherCommand(
                systemdRunPath = systemdRunPath,
                command = command,
                waitPid = currentPid,
                logPath = logPath,
                unitName = unitName,
            )
            val res = runCatching {
                val proc = startDetachedProcess(systemdCmd, sanitizePosixEnv = true)
                val finished = proc.waitFor(3, TimeUnit.SECONDS)
                if (!finished) {
                    throw IllegalStateException("systemd-run timed out")
                }
                if (proc.exitValue() != 0) {
                    throw IllegalStateException("systemd-run exited with status ${proc.exitValue()}")
                }
            }
            if (res.isSuccess) {
                writeLogLine(logFile, "launched via systemd-run unit=$unitName")
                return@runCatching
            }
            val msg = res.exceptionOrNull()?.message ?: "unknown error"
            failures += "systemd-run: $msg"
            writeLogLine(logFile, "systemd-run failed: $msg")
        }

        // Linux 策略 2：回退 setsid -f
        val setsidPath = findSetsidPath()
        if (setsidPath != null) {
            val setsidCmd = buildDetachedLauncherCommand(
                osName = osName,
                command = command,
                waitPid = currentPid,
                setsidPath = setsidPath,
                logPath = logPath,
            )
            val res = runCatching {
                val proc = startDetachedProcess(setsidCmd, sanitizePosixEnv = true)
                val finished = proc.waitFor(3, TimeUnit.SECONDS)
                if (finished && proc.exitValue() != 0) {
                    throw IllegalStateException("setsid exited with status ${proc.exitValue()}")
                }
            }
            if (res.isSuccess) {
                writeLogLine(logFile, "launched via setsid -f")
                return@runCatching
            }
            val msg = res.exceptionOrNull()?.message ?: "unknown error"
            failures += "setsid: $msg"
            writeLogLine(logFile, "setsid failed: $msg")
        }

        // Linux 策略 3：回退 nohup /bin/sh 双重 fork
        val shellCmd = buildDetachedLauncherCommand(
            osName = osName,
            command = command,
            waitPid = currentPid,
            setsidPath = null,
            logPath = logPath,
        )
        val res = runCatching {
            val proc = startDetachedProcess(shellCmd, sanitizePosixEnv = true)
            val finished = proc.waitFor(3, TimeUnit.SECONDS)
            if (finished && proc.exitValue() != 0) {
                throw IllegalStateException("shell detached launcher exited with status ${proc.exitValue()}")
            }
        }
        if (res.isSuccess) {
            writeLogLine(logFile, "launched via nohup/sh fallback")
            return@runCatching
        }
        val msg = res.exceptionOrNull()?.message ?: "unknown error"
        failures += "nohup/sh: $msg"
        writeLogLine(logFile, "nohup/sh failed: $msg")
        throw IllegalStateException(failures.joinToString("; "))
    }

    private fun startDetachedProcess(
        command: List<String>,
        sanitizePosixEnv: Boolean,
    ): Process {
        val builder = ProcessBuilder(command)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
        val childEnv = builder.environment()
        childEnv.keys.removeAll { key ->
            key in LAUNCHER_INTERNAL_ENV_KEYS ||
                LAUNCHER_INTERNAL_ENV_PREFIXES.any { key.startsWith(it) }
        }
        if (sanitizePosixEnv) {
            childEnv.remove("XDG_ACTIVATION_TOKEN")
            childEnv.remove("DESKTOP_STARTUP_ID")
        }
        val devNull = File("/dev/null")
        if (devNull.exists()) {
            builder.redirectInput(ProcessBuilder.Redirect.from(devNull))
        }
        return builder.start()
    }

    fun relaunchDetached(command: List<String>): Result<Unit> =
        relaunchDetachedAfterExit(command)
}

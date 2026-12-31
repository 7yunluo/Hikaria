// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.io.File
import java.util.Locale

enum class WindowsAutoStartState {
    UNAVAILABLE,
    NOT_REGISTERED,
    ENABLED,
    DISABLED_BY_SYSTEM,
}

/**
 * Windows 开机自启管理器，读写 `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`
 * 并同步处理 `Explorer\StartupApproved\Run` 审批状态（与 Windows 安装程序保持一致）。
 */
object WindowsAutoStartManager {
    internal const val RUN_REG_SUBKEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    internal const val STARTUP_APPROVED_RUN_REG_SUBKEY =
        "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run"
    internal const val RUN_VALUE_NAME = "HikariaDesktop"
    internal val STARTUP_APPROVED_ENABLED_BYTES: ByteArray =
        byteArrayOf(0x02, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

    internal fun stripExtendedPathPrefix(path: String): String {
        val normalized = path.trim().replace('/', '\\')
        return when {
            normalized.startsWith("""\\?\UNC\""", ignoreCase = true) ->
                """\\""" + normalized.substring(8)
            normalized.startsWith("""\\?\""") ->
                normalized.substring(4)
            else -> normalized
        }
    }

    internal fun formatRunCommand(exePath: String): String =
        "\"${stripExtendedPathPrefix(exePath)}\""

    internal fun extractExecutablePath(runCommand: String?): String? {
        val trimmed = runCommand?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith('"')) {
            val endQuote = trimmed.indexOf('"', startIndex = 1)
            if (endQuote <= 1) return null
            return trimmed.substring(1, endQuote).trim().takeIf { it.isNotEmpty() }
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.endsWith(".exe")) {
            return trimmed
        }
        val exeIdx = lower.indexOf(".exe")
        if (exeIdx > 0) {
            val end = exeIdx + 4
            if (end == trimmed.length || trimmed[end].isWhitespace()) {
                return trimmed.substring(0, end).trim().takeIf { it.isNotEmpty() }
            }
        }
        return trimmed.split(Regex("""\s+""")).firstOrNull()?.takeIf { it.isNotEmpty() }
    }

    internal fun isStartupApprovedEnabled(bytes: ByteArray?): Boolean {
        if (bytes == null || bytes.isEmpty()) return true
        return (bytes[0].toInt() and 0x01) == 0
    }

    internal fun normalizePathForCompare(path: String): String =
        stripExtendedPathPrefix(path).trimEnd('\\').lowercase(Locale.ROOT)

    internal fun isRegisteredPathMismatch(runCommand: String?, currentExePath: String): Boolean {
        val registered = extractExecutablePath(runCommand) ?: return true
        return normalizePathForCompare(registered) != normalizePathForCompare(currentExePath)
    }

    internal fun resolvePackagedExecutablePath(
        osName: String = System.getProperty("os.name").orEmpty(),
        jpackageAppPath: String? = System.getProperty("jpackage.app-path"),
        processCommand: String? = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
        fileExists: (String) -> Boolean = { File(it).isFile },
    ): String? {
        if (!DesktopPlatform.isWindowsOs(osName)) return null
        val candidates = listOfNotNull(jpackageAppPath, processCommand)
            .map { stripExtendedPathPrefix(it) }
            .filter { it.isNotEmpty() }
        for (candidate in candidates) {
            val fileName = candidate.substringAfterLast('\\').substringAfterLast('/').lowercase(Locale.ROOT)
            val isJavaLauncher = fileName == "java.exe" || fileName == "javaw.exe" ||
                fileName == "java" || fileName == "javaw"
            if (!isJavaLauncher && fileName.endsWith(".exe") && fileExists(candidate)) {
                return candidate
            }
        }
        return null
    }

    internal fun evaluateStatus(
        isSupported: Boolean,
        runCommand: String?,
        startupApprovedBytes: ByteArray?,
        fileExists: (String) -> Boolean = { File(it).isFile },
    ): WindowsAutoStartState {
        if (!isSupported) return WindowsAutoStartState.UNAVAILABLE
        val exePath = extractExecutablePath(runCommand) ?: return WindowsAutoStartState.NOT_REGISTERED
        if (!fileExists(exePath)) return WindowsAutoStartState.NOT_REGISTERED
        if (!isStartupApprovedEnabled(startupApprovedBytes)) {
            return WindowsAutoStartState.DISABLED_BY_SYSTEM
        }
        return WindowsAutoStartState.ENABLED
    }

    fun isSupported(): Boolean = resolvePackagedExecutablePath() != null

    fun currentStatus(): WindowsAutoStartState {
        if (!isSupported()) return WindowsAutoStartState.UNAVAILABLE
        val runCmd = readRunRegistryValue()
        val approvedBytes = readStartupApprovedBytes()
        return evaluateStatus(
            isSupported = true,
            runCommand = runCmd,
            startupApprovedBytes = approvedBytes,
        )
    }

    fun setEnabled(enabled: Boolean): Result<WindowsAutoStartState> {
        val exePath = resolvePackagedExecutablePath()
            ?: return Result.failure(IllegalStateException("仅在打包安装后的 Hikaria.exe 运行态支持 Windows 开机自启"))
        return runCatching {
            if (enabled) {
                if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY)) {
                    Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY)
                }
                Advapi32Util.registrySetStringValue(
                    WinReg.HKEY_CURRENT_USER,
                    RUN_REG_SUBKEY,
                    RUN_VALUE_NAME,
                    formatRunCommand(exePath),
                )
                writeStartupApprovedEnabled()
            } else {
                deleteRegistryValueIfExists(RUN_REG_SUBKEY, RUN_VALUE_NAME)
                deleteRegistryValueIfExists(STARTUP_APPROVED_RUN_REG_SUBKEY, RUN_VALUE_NAME)
            }
            val verified = currentStatus()
            if (enabled && verified != WindowsAutoStartState.ENABLED) {
                throw IllegalStateException("写入 Windows 开机自启注册表后校验未生效")
            }
            if (!enabled && verified == WindowsAutoStartState.ENABLED) {
                throw IllegalStateException("移除 Windows 开机自启注册表后校验未生效")
            }
            verified
        }
    }

    /**
     * 若用户已启用开机自启且未在系统设置中禁用，但注册表中记录的旧可执行路径已失效（如手动移动安装目录），
     * 自动更新为当前运行中的 `Hikaria.exe` 路径。
     */
    fun repairRegisteredPathIfNeeded() {
        val currentExe = resolvePackagedExecutablePath() ?: return
        val runCmd = readRunRegistryValue() ?: return
        val registeredPath = extractExecutablePath(runCmd) ?: return
        val approvedBytes = readStartupApprovedBytes()
        if (!isStartupApprovedEnabled(approvedBytes)) return
        if (File(registeredPath).isFile) return
        if (!isRegisteredPathMismatch(runCmd, currentExe)) return
        runCatching {
            if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY)) {
                Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY)
            }
            Advapi32Util.registrySetStringValue(
                WinReg.HKEY_CURRENT_USER,
                RUN_REG_SUBKEY,
                RUN_VALUE_NAME,
                formatRunCommand(currentExe),
            )
            writeStartupApprovedEnabled()
        }
    }

    private fun readRunRegistryValue(): String? = runCatching {
        if (!Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY, RUN_VALUE_NAME)) {
            return@runCatching null
        }
        val raw = Advapi32Util.registryGetValue(WinReg.HKEY_CURRENT_USER, RUN_REG_SUBKEY, RUN_VALUE_NAME) as? String
            ?: return@runCatching null
        expandWindowsEnvVars(raw)
    }.getOrNull()

    private fun readStartupApprovedBytes(): ByteArray? = runCatching {
        if (!Advapi32Util.registryValueExists(
                WinReg.HKEY_CURRENT_USER,
                STARTUP_APPROVED_RUN_REG_SUBKEY,
                RUN_VALUE_NAME,
            )
        ) {
            return@runCatching null
        }
        Advapi32Util.registryGetBinaryValue(
            WinReg.HKEY_CURRENT_USER,
            STARTUP_APPROVED_RUN_REG_SUBKEY,
            RUN_VALUE_NAME,
        )
    }.getOrNull()

    private fun writeStartupApprovedEnabled() {
        runCatching {
            if (Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, STARTUP_APPROVED_RUN_REG_SUBKEY)) {
                Advapi32Util.registrySetBinaryValue(
                    WinReg.HKEY_CURRENT_USER,
                    STARTUP_APPROVED_RUN_REG_SUBKEY,
                    RUN_VALUE_NAME,
                    STARTUP_APPROVED_ENABLED_BYTES,
                )
            }
        }
    }

    private fun deleteRegistryValueIfExists(subKey: String, valueName: String) {
        if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, subKey, valueName)) {
            Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, subKey, valueName)
        }
    }

    internal fun expandWindowsEnvVars(
        raw: String,
        env: Map<String, String> = System.getenv(),
    ): String {
        if (!raw.contains('%')) return raw
        val envLookup = env.entries.associate { (k, v) -> k.uppercase(Locale.ROOT) to v }
        return Regex("""%([^%\s]+)%""").replace(raw) { match ->
            val key = match.groupValues[1].uppercase(Locale.ROOT)
            envLookup[key] ?: match.value
        }
    }
}

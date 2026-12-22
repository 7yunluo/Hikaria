// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.DesktopBuildInfo
import im.yunluo7.hikaria.data.CurrentAppBuild
import im.yunluo7.hikaria.data.GithubActionsUpdateController
import im.yunluo7.hikaria.data.UpdatePlatform
import im.yunluo7.hikaria.data.normalizeCpuArch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.Locale

internal val desktopUpdateController = GithubActionsUpdateController()
internal val desktopUpdateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

internal fun detectLinuxDistroHint(
    platform: UpdatePlatform = UpdatePlatform.detectDesktop(),
    osReleaseContent: String? = null,
): String {
    if (platform != UpdatePlatform.LINUX) return ""
    val content = osReleaseContent ?: runCatching {
        val file = File("/etc/os-release")
        if (file.isFile) file.readText(Charsets.UTF_8) else ""
    }.getOrDefault("")
    val lower = content.lowercase(Locale.US)
    return when {
        lower.contains("id=arch") ||
            lower.contains("id=\"arch\"") ||
            lower.contains("id_like=arch") ||
            lower.contains("id_like=\"arch") ||
            lower.contains("cachyos") ||
            lower.contains("endeavouros") ||
            lower.contains("manjaro") -> "arch"
        lower.contains("id=ubuntu") ||
            lower.contains("id=\"ubuntu\"") ||
            lower.contains("id=debian") ||
            lower.contains("id=\"debian\"") ||
            lower.contains("id_like=debian") ||
            lower.contains("id_like=\"debian") ||
            lower.contains("id_like=ubuntu") ||
            lower.contains("id_like=\"ubuntu") -> "ubuntu"
        else -> ""
    }
}

internal fun currentDesktopAppBuild(): CurrentAppBuild {
    val platform = UpdatePlatform.detectDesktop()
    return CurrentAppBuild(
        versionName = DesktopBuildInfo.VERSION_NAME,
        platform = platform,
        arch = normalizeCpuArch(),
        commitSha = DesktopBuildInfo.GIT_COMMIT_SHA,
        commitEpochSeconds = DesktopBuildInfo.GIT_COMMIT_EPOCH_SECONDS,
        githubRunId = DesktopBuildInfo.GITHUB_RUN_ID,
        githubRunNumber = DesktopBuildInfo.GITHUB_RUN_NUMBER,
        githubWorkflowFile = DesktopBuildInfo.GITHUB_WORKFLOW_FILE,
        isDebugBuild = false,
        linuxDistroHint = detectLinuxDistroHint(platform),
    )
}

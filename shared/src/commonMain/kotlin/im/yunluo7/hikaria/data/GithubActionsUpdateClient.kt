// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class UpdatePlatform(
    val displayName: String,
    val workflowFile: String,
) {
    ANDROID("Android", "build-android.yml"),
    WINDOWS("Windows", "build-windows.yml"),
    MACOS("macOS", "build-macos.yml"),
    LINUX("Linux", "build-linux.yml"),
    ;

    companion object {
        fun detectDesktop(osName: String = System.getProperty("os.name").orEmpty()): UpdatePlatform {
            val lower = osName.lowercase(Locale.US)
            return when {
                lower.contains("win") -> WINDOWS
                lower.contains("mac") || lower.contains("darwin") -> MACOS
                else -> LINUX
            }
        }
    }
}

fun normalizeCpuArch(osArch: String = System.getProperty("os.arch").orEmpty()): String {
    val lower = osArch.trim().lowercase(Locale.US)
    return when {
        lower.contains("aarch64") || lower.contains("arm64") -> "arm64"
        lower.contains("x86_64") || lower.contains("amd64") || lower.contains("x64") -> "x86_64"
        lower.isEmpty() -> "x86_64"
        else -> lower
    }
}

private val UPDATE_TIME_YMD_HM: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
private val UPDATE_TIME_HM: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

fun formatUpdateEpochSeconds(
    epochSeconds: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    if (epochSeconds <= 0L) return ""
    return Instant.ofEpochSecond(epochSeconds).atZone(zoneId).format(UPDATE_TIME_YMD_HM)
}

@Immutable
data class CurrentAppBuild(
    val versionName: String,
    val platform: UpdatePlatform,
    val arch: String = "",
    val commitSha: String = "",
    val commitEpochSeconds: Long = 0L,
    val githubRunId: Long = 0L,
    val githubRunNumber: Int = 0,
    val githubWorkflowFile: String = "",
    val isDebugBuild: Boolean = false,
    val linuxDistroHint: String = "",
) {
    val normalizedCommitSha: String
        get() = commitSha.trim().lowercase(Locale.US)

    val shortCommitSha: String
        get() = normalizedCommitSha.take(7)

    val buildTagLabel: String
        get() = buildString {
            val cleanVersion = versionName.trim().removePrefix("v")
            if (cleanVersion.isNotEmpty()) {
                append('v').append(cleanVersion)
            }
            if (githubRunNumber > 0) {
                if (isNotEmpty()) append(" · ")
                append('#').append(githubRunNumber)
            }
            if (shortCommitSha.isNotEmpty()) {
                if (isNotEmpty()) append(' ')
                append('(').append(shortCommitSha).append(')')
            }
        }
}

@Immutable
data class GithubActionsArtifact(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val expired: Boolean,
)

@Immutable
data class GithubActionsCommitItem(
    val sha: String,
    val title: String,
    val author: String,
    val commitEpochSeconds: Long = 0L,
) {
    val shortSha: String
        get() = sha.trim().take(7)
}

@Immutable
data class GithubActionsRunInfo(
    val runId: Long,
    val runNumber: Int,
    val workflowFile: String,
    val workflowName: String,
    val branch: String,
    val event: String,
    val headSha: String,
    val commitTitle: String,
    val commitAuthor: String,
    val commitEpochSeconds: Long,
    val updatedEpochSeconds: Long,
    val htmlUrl: String,
    val artifacts: List<GithubActionsArtifact> = emptyList(),
    val recommendedArtifacts: List<GithubActionsArtifact> = emptyList(),
    val aheadBy: Int? = null,
    val recentCommits: List<GithubActionsCommitItem> = emptyList(),
) {
    val shortSha: String
        get() = headSha.trim().take(7)

    val displayEpochSeconds: Long
        get() = updatedEpochSeconds.takeIf { it > 0L } ?: commitEpochSeconds

    val hasActiveArtifacts: Boolean
        get() = artifacts.any { !it.expired }
}

enum class UpdateCheckStatus {
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    CURRENT_IS_NEWER,
    UNKNOWN_CURRENT_BUILD,
    NO_BUILDS_FOUND,
    ERROR,
}

@Immutable
data class UpdateCheckResult(
    val status: UpdateCheckStatus,
    val currentBuild: CurrentAppBuild,
    val latestRun: GithubActionsRunInfo? = null,
    val workflowRunsUrl: String = GithubActionsUpdateClient.workflowPageUrl(currentBuild.platform),
    val message: String = "",
    val checkedAtEpochMillis: Long = System.currentTimeMillis(),
)

class GithubActionsUpdateClient(
    private val client: OkHttpClient = defaultClient(),
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val webBaseUrl: String = DEFAULT_WEB_BASE_URL,
    private val repoOwner: String = DEFAULT_REPO_OWNER,
    private val repoName: String = DEFAULT_REPO_NAME,
    private val branch: String = DEFAULT_BRANCH,
) {
    private val normalizedApiBase: String = apiBaseUrl.trimEnd('/')
    private val normalizedWebBase: String = webBaseUrl.trimEnd('/')
    private val repoFullName: String = "$repoOwner/$repoName"

    suspend fun checkForUpdates(currentBuild: CurrentAppBuild): UpdateCheckResult = withContext(Dispatchers.IO) {
        val workflowFile = currentBuild.platform.workflowFile
        val fallbackWorkflowUrl = "$normalizedWebBase/$repoOwner/$repoName/actions/workflows/$workflowFile"
        val userAgent = buildUserAgent(currentBuild.versionName)
        val runsUrl = "$normalizedApiBase/repos/$repoOwner/$repoName/actions/workflows/$workflowFile/runs" +
            "?branch=$branch&status=success&per_page=$WORKFLOW_RUNS_PAGE_SIZE"

        val runsResponse = executeGetJson(runsUrl, userAgent)
        if (runsResponse.errorMessage != null) {
            return@withContext UpdateCheckResult(
                status = UpdateCheckStatus.ERROR,
                currentBuild = currentBuild,
                latestRun = null,
                workflowRunsUrl = fallbackWorkflowUrl,
                message = runsResponse.errorMessage,
            )
        }

        val runs = runCatching {
            parseSuccessfulRuns(
                rawJson = runsResponse.body,
                workflowFile = workflowFile,
                expectedRepoFullName = repoFullName,
                expectedBranch = branch,
                fallbackUrl = fallbackWorkflowUrl,
                allowedWebOrigin = normalizedWebBase,
            )
        }.getOrElse { error ->
            return@withContext UpdateCheckResult(
                status = UpdateCheckStatus.ERROR,
                currentBuild = currentBuild,
                latestRun = null,
                workflowRunsUrl = fallbackWorkflowUrl,
                message = "解析 GitHub Actions 响应失败：${error.message ?: error.javaClass.simpleName}",
            )
        }

        val latest = runs.firstOrNull()
        if (latest == null) {
            return@withContext UpdateCheckResult(
                status = UpdateCheckStatus.NO_BUILDS_FOUND,
                currentBuild = currentBuild,
                latestRun = null,
                workflowRunsUrl = fallbackWorkflowUrl,
                message = "暂未在 $branch 分支找到成功的 ${currentBuild.platform.displayName} 构建",
            )
        }

        val status = evaluateUpdateStatus(
            currentBuild = currentBuild,
            latestRun = latest,
            recentRuns = runs,
        )

        val needRecentCommits = (status == UpdateCheckStatus.UPDATE_AVAILABLE || status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD) &&
            latest.headSha.isNotBlank() &&
            !latest.headSha.equals(currentBuild.normalizedCommitSha, ignoreCase = true)

        val (artifacts, commitSummary) = coroutineScope {
            val artifactsDeferred = async {
                fetchArtifacts(runId = latest.runId, userAgent = userAgent)
            }
            val commitsDeferred = async {
                if (needRecentCommits) {
                    fetchRecentCommits(
                        headSha = latest.headSha,
                        stopAtSha = currentBuild.normalizedCommitSha,
                        userAgent = userAgent,
                    )
                } else {
                    null
                }
            }
            artifactsDeferred.await() to commitsDeferred.await()
        }

        val recommended = selectRecommendedArtifacts(artifacts, currentBuild)
        val enrichedRun = latest.copy(
            artifacts = artifacts,
            recommendedArtifacts = recommended,
            aheadBy = commitSummary?.aheadBy,
            recentCommits = commitSummary?.commits.orEmpty(),
        )

        val message = buildStatusMessage(
            status = status,
            currentBuild = currentBuild,
            latestRun = enrichedRun,
        )

        UpdateCheckResult(
            status = status,
            currentBuild = currentBuild,
            latestRun = enrichedRun,
            workflowRunsUrl = fallbackWorkflowUrl,
            message = message,
        )
    }

    private fun fetchArtifacts(runId: Long, userAgent: String): List<GithubActionsArtifact> {
        if (runId <= 0L) return emptyList()
        val url = "$normalizedApiBase/repos/$repoOwner/$repoName/actions/runs/$runId/artifacts?per_page=20"
        val response = executeGetJson(url, userAgent)
        if (response.errorMessage != null || response.body.isBlank()) return emptyList()
        return runCatching { parseArtifacts(response.body) }.getOrDefault(emptyList())
    }

    private fun fetchRecentCommits(
        headSha: String,
        stopAtSha: String,
        userAgent: String,
    ): CommitWindowResult? {
        if (headSha.isBlank()) return null
        val url = "$normalizedApiBase/repos/$repoOwner/$repoName/commits?sha=$headSha&per_page=$COMMITS_PAGE_SIZE"
        val response = executeGetJson(url, userAgent)
        if (response.errorMessage != null || response.body.isBlank()) return null
        return runCatching { parseCommitWindow(response.body, stopAtSha) }.getOrNull()
    }

    private data class JsonHttpResponse(
        val body: String = "",
        val errorMessage: String? = null,
    )

    private fun executeGetJson(url: String, userAgent: String): JsonHttpResponse = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.byteStream()?.use { stream ->
                String(
                    readBoundedBytesOrThrow(
                        input = stream,
                        maxBytes = MAX_API_RESPONSE_BYTES,
                        tooLargeMessage = "GitHub API 响应体积超出限制",
                    ),
                    Charsets.UTF_8,
                )
            }.orEmpty()
            if (!response.isSuccessful) {
                val rateRemaining = response.header("X-RateLimit-Remaining")?.trim()
                val rateReset = response.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
                val errMsg = formatHttpError(
                    code = response.code,
                    rateRemaining = rateRemaining,
                    rateResetEpochSeconds = rateReset,
                )
                return@use JsonHttpResponse(errorMessage = errMsg)
            }
            JsonHttpResponse(body = responseBody)
        }
    }.getOrElse { error ->
        if (error is CancellationException) throw error
        JsonHttpResponse(
            errorMessage = "无法连接 GitHub API：${error.message ?: error.javaClass.simpleName}",
        )
    }

    internal data class CommitWindowResult(
        val aheadBy: Int?,
        val commits: List<GithubActionsCommitItem>,
    )

    companion object {
        const val DEFAULT_API_BASE_URL: String = "https://api.github.com"
        const val DEFAULT_WEB_BASE_URL: String = "https://github.com"
        const val DEFAULT_REPO_OWNER: String = "7yunluo"
        const val DEFAULT_REPO_NAME: String = "Hikaria"
        const val DEFAULT_BRANCH: String = "main"
        const val REPO_WEB_URL: String = "$DEFAULT_WEB_BASE_URL/$DEFAULT_REPO_OWNER/$DEFAULT_REPO_NAME"
        const val RELEASES_WEB_URL: String = "$REPO_WEB_URL/releases"

        private const val WORKFLOW_RUNS_PAGE_SIZE = 10
        private const val COMMITS_PAGE_SIZE = 10
        private const val MAX_DISPLAY_COMMITS = 6
        private const val MAX_API_RESPONSE_BYTES = 2L * 1024L * 1024L

        fun workflowPageUrl(platform: UpdatePlatform): String =
            "$REPO_WEB_URL/actions/workflows/${platform.workflowFile}"

        fun parseIsoEpochSeconds(raw: String?): Long {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return 0L
            return runCatching { OffsetDateTime.parse(trimmed).toEpochSecond() }
                .recoverCatching { Instant.parse(trimmed).epochSecond }
                .getOrDefault(0L)
        }

        fun extractWorkflowFileName(workflowRef: String?): String {
            val clean = workflowRef?.trim().orEmpty()
            if (clean.isEmpty()) return ""
            val beforeAt = clean.substringBefore('@')
            val fileName = beforeAt.substringAfterLast('/')
            return if (fileName.endsWith(".yml", ignoreCase = true) || fileName.endsWith(".yaml", ignoreCase = true)) {
                fileName
            } else {
                ""
            }
        }

        fun formatHttpError(
            code: Int,
            rateRemaining: String? = null,
            rateResetEpochSeconds: Long? = null,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): String {
            val isRateLimited = code == 429 || (code == 403 && rateRemaining == "0")
            if (isRateLimited) {
                val resetLabel = rateResetEpochSeconds
                    ?.takeIf { it > 0L }
                    ?.let { Instant.ofEpochSecond(it).atZone(zoneId).format(UPDATE_TIME_HM) }
                return if (resetLabel != null) {
                    "GitHub API 请求频率已达上限，请于 $resetLabel 后重试，或直接打开 GitHub Actions 查看"
                } else {
                    "GitHub API 请求频率已达上限，请稍后再试，或直接打开 GitHub Actions 查看"
                }
            }
            return "GitHub API 返回 HTTP $code"
        }

        fun parseSuccessfulRuns(
            rawJson: String,
            workflowFile: String,
            expectedRepoFullName: String = "$DEFAULT_REPO_OWNER/$DEFAULT_REPO_NAME",
            expectedBranch: String = DEFAULT_BRANCH,
            fallbackUrl: String = "$REPO_WEB_URL/actions/workflows/$workflowFile",
            allowedWebOrigin: String = DEFAULT_WEB_BASE_URL,
        ): List<GithubActionsRunInfo> {
            val root = JSONObject(rawJson)
            val array = root.optJSONArray("workflow_runs") ?: return emptyList()
            val result = ArrayList<GithubActionsRunInfo>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val status = obj.optString("status").trim().lowercase(Locale.US)
                val conclusion = obj.optString("conclusion").trim().lowercase(Locale.US)
                if (status != "completed" || conclusion != "success") continue

                val event = obj.optString("event").trim().lowercase(Locale.US)
                if (event == "pull_request" || event == "pull_request_target") continue

                val runBranch = obj.optString("head_branch").trim()
                if (expectedBranch.isNotBlank() && runBranch.isNotEmpty() && !runBranch.equals(expectedBranch, ignoreCase = true)) {
                    continue
                }

                val headRepoFullName = obj.optJSONObject("head_repository")?.optString("full_name")?.trim().orEmpty()
                if (expectedRepoFullName.isNotBlank() &&
                    headRepoFullName.isNotEmpty() &&
                    !headRepoFullName.equals(expectedRepoFullName, ignoreCase = true)
                ) {
                    continue
                }

                val runId = obj.optLong("id", 0L)
                val runNumber = obj.optInt("run_number", 0)
                val headSha = obj.optString("head_sha").trim().lowercase(Locale.US)
                if (runId <= 0L && headSha.isEmpty()) continue

                val headCommit = obj.optJSONObject("head_commit")
                val commitMessage = headCommit?.optString("message")?.trim().orEmpty()
                val firstLineMessage = commitMessage.lineSequence().firstOrNull()?.trim().orEmpty()
                val displayTitle = obj.optString("display_title").trim()
                val commitTitle = firstLineMessage.ifEmpty { displayTitle }
                val commitAuthor = headCommit?.optJSONObject("author")?.optString("name")?.trim().orEmpty()
                val commitEpoch = parseIsoEpochSeconds(headCommit?.optString("timestamp"))
                    .takeIf { it > 0L }
                    ?: parseIsoEpochSeconds(obj.optString("created_at"))
                val updatedEpoch = parseIsoEpochSeconds(obj.optString("updated_at"))
                    .takeIf { it > 0L }
                    ?: parseIsoEpochSeconds(obj.optString("created_at"))
                val htmlUrl = sanitizeWebUrl(
                    raw = obj.optString("html_url"),
                    fallback = fallbackUrl,
                    allowedOrigin = allowedWebOrigin,
                )

                result.add(
                    GithubActionsRunInfo(
                        runId = runId,
                        runNumber = runNumber,
                        workflowFile = workflowFile,
                        workflowName = obj.optString("name").trim().ifEmpty { workflowFile },
                        branch = runBranch.ifEmpty { expectedBranch },
                        event = event,
                        headSha = headSha,
                        commitTitle = commitTitle,
                        commitAuthor = commitAuthor,
                        commitEpochSeconds = commitEpoch,
                        updatedEpochSeconds = updatedEpoch,
                        htmlUrl = htmlUrl,
                    ),
                )
            }
            return result
        }

        fun parseArtifacts(rawJson: String): List<GithubActionsArtifact> {
            val root = JSONObject(rawJson)
            val array = root.optJSONArray("artifacts") ?: return emptyList()
            val result = ArrayList<GithubActionsArtifact>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optLong("id", 0L)
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val sizeInBytes = obj.optLong("size_in_bytes", 0L).coerceAtLeast(0L)
                val expired = obj.optBoolean("expired", false)
                result.add(
                    GithubActionsArtifact(
                        id = id,
                        name = name,
                        sizeInBytes = sizeInBytes,
                        expired = expired,
                    ),
                )
            }
            return result
        }

        internal fun parseCommitWindow(rawJson: String, stopAtSha: String): CommitWindowResult {
            val array = JSONArray(rawJson)
            val cleanStop = stopAtSha.trim().lowercase(Locale.US)
            val collected = ArrayList<GithubActionsCommitItem>(minOf(array.length(), MAX_DISPLAY_COMMITS))
            var matchedIndex: Int? = null
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val sha = obj.optString("sha").trim().lowercase(Locale.US)
                if (sha.isEmpty()) continue
                if (cleanStop.isNotEmpty() && matchesCommitSha(sha, cleanStop)) {
                    matchedIndex = i
                    break
                }
                if (collected.size < MAX_DISPLAY_COMMITS) {
                    val commitObj = obj.optJSONObject("commit")
                    val rawMessage = commitObj?.optString("message")?.trim().orEmpty()
                    val title = rawMessage.lineSequence().firstOrNull()?.trim().orEmpty()
                    val authorObj = commitObj?.optJSONObject("author")
                    val author = authorObj?.optString("name")?.trim().orEmpty()
                    val commitEpoch = parseIsoEpochSeconds(
                        commitObj?.optJSONObject("committer")?.optString("date")
                            ?: authorObj?.optString("date"),
                    )
                    collected.add(
                        GithubActionsCommitItem(
                            sha = sha,
                            title = title,
                            author = author,
                            commitEpochSeconds = commitEpoch,
                        ),
                    )
                }
            }
            return CommitWindowResult(
                aheadBy = matchedIndex,
                commits = collected,
            )
        }

        fun evaluateUpdateStatus(
            currentBuild: CurrentAppBuild,
            latestRun: GithubActionsRunInfo,
            recentRuns: List<GithubActionsRunInfo> = emptyList(),
        ): UpdateCheckStatus {
            val currentSha = currentBuild.normalizedCommitSha
            val latestSha = latestRun.headSha.trim().lowercase(Locale.US)
            val sameWorkflow = currentBuild.githubWorkflowFile.isNotBlank() &&
                currentBuild.githubWorkflowFile.equals(latestRun.workflowFile, ignoreCase = true)

            if (currentBuild.githubRunId > 0L && latestRun.runId == currentBuild.githubRunId) {
                return UpdateCheckStatus.UP_TO_DATE
            }

            if (currentSha.isNotEmpty() && latestSha.isNotEmpty() && matchesCommitSha(latestSha, currentSha)) {
                return if (sameWorkflow && currentBuild.githubRunNumber > 0 && latestRun.runNumber > currentBuild.githubRunNumber) {
                    UpdateCheckStatus.UPDATE_AVAILABLE
                } else {
                    UpdateCheckStatus.UP_TO_DATE
                }
            }

            if (sameWorkflow && currentBuild.githubRunNumber > 0 && latestRun.runNumber > 0) {
                return when {
                    latestRun.runNumber > currentBuild.githubRunNumber -> UpdateCheckStatus.UPDATE_AVAILABLE
                    latestRun.runNumber < currentBuild.githubRunNumber -> UpdateCheckStatus.CURRENT_IS_NEWER
                    else -> UpdateCheckStatus.UP_TO_DATE
                }
            }

            val olderRunMatched = recentRuns.drop(1).any { run ->
                (currentBuild.githubRunId > 0L && run.runId == currentBuild.githubRunId) ||
                    (currentSha.isNotEmpty() && run.headSha.isNotBlank() && matchesCommitSha(run.headSha, currentSha))
            }
            if (olderRunMatched) {
                return UpdateCheckStatus.UPDATE_AVAILABLE
            }

            if (currentBuild.commitEpochSeconds > 0L && latestRun.commitEpochSeconds > 0L) {
                return when {
                    latestRun.commitEpochSeconds > currentBuild.commitEpochSeconds -> UpdateCheckStatus.UPDATE_AVAILABLE
                    latestRun.commitEpochSeconds < currentBuild.commitEpochSeconds -> UpdateCheckStatus.CURRENT_IS_NEWER
                    currentSha.isNotEmpty() && latestSha.isNotEmpty() && !matchesCommitSha(latestSha, currentSha) ->
                        UpdateCheckStatus.UPDATE_AVAILABLE
                    else -> UpdateCheckStatus.UP_TO_DATE
                }
            }

            if (currentSha.isEmpty()) {
                return UpdateCheckStatus.UNKNOWN_CURRENT_BUILD
            }

            return UpdateCheckStatus.UPDATE_AVAILABLE
        }

        fun selectRecommendedArtifacts(
            artifacts: List<GithubActionsArtifact>,
            currentBuild: CurrentAppBuild,
        ): List<GithubActionsArtifact> {
            val active = artifacts.filter { !it.expired }
            if (active.isEmpty()) return emptyList()
            val arch = normalizeCpuArch(currentBuild.arch)
            return when (currentBuild.platform) {
                UpdatePlatform.ANDROID -> {
                    val release = active.filter {
                        it.name.equals("Hikaria-Android-Release", ignoreCase = true) ||
                            (it.name.contains("android", ignoreCase = true) && it.name.contains("release", ignoreCase = true))
                    }
                    val debug = active.filter {
                        it.name.equals("Debug-Android-APKs", ignoreCase = true) ||
                            (it.name.contains("android", ignoreCase = true) && it.name.contains("debug", ignoreCase = true))
                    }
                    val ordered = if (currentBuild.isDebugBuild) {
                        (debug + release).distinctBy { it.name }
                    } else {
                        release.ifEmpty { debug }
                    }
                    ordered.ifEmpty { active }
                }
                UpdatePlatform.WINDOWS -> {
                    val exact = active.filter { it.name.equals("Hikaria-Windows-$arch", ignoreCase = true) }
                    if (exact.isNotEmpty()) return exact
                    val byArch = active.filter {
                        it.name.contains("windows", ignoreCase = true) && it.name.contains(arch, ignoreCase = true)
                    }
                    byArch.ifEmpty { active.filter { it.name.contains("windows", ignoreCase = true) }.ifEmpty { active } }
                }
                UpdatePlatform.MACOS -> {
                    val exact = active.filter { it.name.equals("Hikaria-macOS-$arch", ignoreCase = true) }
                    if (exact.isNotEmpty()) return exact
                    val byArch = active.filter {
                        it.name.contains("macos", ignoreCase = true) && it.name.contains(arch, ignoreCase = true)
                    }
                    byArch.ifEmpty { active.filter { it.name.contains("macos", ignoreCase = true) }.ifEmpty { active } }
                }
                UpdatePlatform.LINUX -> {
                    val archMatched = active.filter { it.name.contains(arch, ignoreCase = true) }.ifEmpty { active }
                    val hint = currentBuild.linuxDistroHint.trim().lowercase(Locale.US)
                    when {
                        hint.contains("arch") -> archMatched.sortedByDescending {
                            it.name.contains("arch", ignoreCase = true)
                        }
                        hint.contains("ubuntu") || hint.contains("debian") -> archMatched.sortedByDescending {
                            it.name.contains("ubuntu", ignoreCase = true)
                        }
                        else -> archMatched.sortedBy { it.name.lowercase(Locale.US) }
                    }
                }
            }
        }

        private fun matchesCommitSha(a: String, b: String): Boolean {
            val left = a.trim().lowercase(Locale.US)
            val right = b.trim().lowercase(Locale.US)
            if (left.isEmpty() || right.isEmpty()) return false
            if (left == right) return true
            val minLen = minOf(left.length, right.length)
            return minLen >= 7 && (left.startsWith(right) || right.startsWith(left))
        }

        private fun sanitizeWebUrl(raw: String?, fallback: String, allowedOrigin: String): String {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean.any { it == '\r' || it == '\n' || it == '\u0000' }) {
                return fallback
            }
            val originPrefix = allowedOrigin.trimEnd('/') + "/"
            return if (clean.startsWith(originPrefix, ignoreCase = true)) clean else fallback
        }

        private fun buildUserAgent(versionName: String): String {
            val safeVersion = versionName.trim().filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
                .ifEmpty { "0.0.0" }
            return "Hikaria/$safeVersion"
        }

        private fun buildStatusMessage(
            status: UpdateCheckStatus,
            currentBuild: CurrentAppBuild,
            latestRun: GithubActionsRunInfo,
        ): String = when (status) {
            UpdateCheckStatus.UPDATE_AVAILABLE -> {
                val aheadText = latestRun.aheadBy?.takeIf { it > 0 }?.let { "领先 $it 个提交 · " }.orEmpty()
                "发现新构建 #${latestRun.runNumber} (${latestRun.shortSha}) · ${aheadText}${latestRun.commitTitle}"
            }
            UpdateCheckStatus.UP_TO_DATE ->
                "已是最新构建 · #${latestRun.runNumber} (${latestRun.shortSha})"
            UpdateCheckStatus.CURRENT_IS_NEWER ->
                "当前构建新于 GitHub Actions 最新成功构建 (#${latestRun.runNumber} · ${latestRun.shortSha})"
            UpdateCheckStatus.UNKNOWN_CURRENT_BUILD ->
                "未检测到当前提交信息 · 最新构建 #${latestRun.runNumber} (${latestRun.shortSha})"
            UpdateCheckStatus.NO_BUILDS_FOUND ->
                "暂未找到成功的 ${currentBuild.platform.displayName} 构建"
            UpdateCheckStatus.ERROR ->
                "检查更新失败"
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}

class GithubActionsUpdateController(
    private val client: GithubActionsUpdateClient = GithubActionsUpdateClient(),
) {
    var isChecking: Boolean by mutableStateOf(false)
        private set

    var lastResult: UpdateCheckResult? by mutableStateOf(null)
        private set

    suspend fun check(currentBuild: CurrentAppBuild): UpdateCheckResult {
        if (isChecking) {
            return lastResult ?: UpdateCheckResult(
                status = UpdateCheckStatus.ERROR,
                currentBuild = currentBuild,
                message = "正在检查更新中…",
            )
        }
        isChecking = true
        return try {
            val result = client.checkForUpdates(currentBuild)
            lastResult = result
            result
        } finally {
            isChecking = false
        }
    }
}

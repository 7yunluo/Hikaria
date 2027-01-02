// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import im.yunluo7.hikaria.protocol.SharedHttpClients
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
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

fun directAssetFormatLabel(assetName: String): String {
    val lower = assetName.trim().lowercase(Locale.US)
    return when {
        lower.endsWith(".apk") -> "Android APK"
        lower.endsWith(".exe") -> "Windows 安装程序"
        lower.endsWith(".dmg") -> "macOS DMG"
        lower.endsWith(".pkg.tar.zst") -> "Arch Linux (.pkg.tar.zst)"
        lower.endsWith(".deb") -> "Ubuntu / Debian (.deb)"
        lower.endsWith(".tar.gz") -> "便携包 (.tar.gz)"
        else -> assetName
    }
}

private val UPDATE_TIME_YMD_HM: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
private val UPDATE_TIME_HM: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val HEX_DIGITS = "0123456789abcdef"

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
data class DirectDownloadAsset(
    val name: String,
    val sizeInBytes: Long,
    val sha256: String,
    val downloadUrl: String,
)

@Immutable
data class UpdateDownloadProgress(
    val assetName: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

@Immutable
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: UpdateDownloadProgress) : UpdateDownloadState
    data class Verifying(val assetName: String) : UpdateDownloadState
    data class Downloaded(
        val asset: DirectDownloadAsset,
        val localPath: String,
        val sha256: String,
    ) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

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
    val directAssets: List<DirectDownloadAsset> = emptyList(),
    val recommendedDirectAssets: List<DirectDownloadAsset> = emptyList(),
    val aheadBy: Int? = null,
    val recentCommits: List<GithubActionsCommitItem> = emptyList(),
) {
    val shortSha: String
        get() = headSha.trim().take(7)

    val displayEpochSeconds: Long
        get() = updatedEpochSeconds.takeIf { it > 0L } ?: commitEpochSeconds

    val hasActiveArtifacts: Boolean
        get() = artifacts.any { !it.expired }

    val primaryDirectAsset: DirectDownloadAsset?
        get() = recommendedDirectAssets.firstOrNull() ?: directAssets.firstOrNull()

    val hasDirectDownload: Boolean
        get() = primaryDirectAsset != null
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
    private val downloadClient: OkHttpClient = defaultDownloadClient(client),
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val webBaseUrl: String = DEFAULT_WEB_BASE_URL,
    private val repoOwner: String = DEFAULT_REPO_OWNER,
    private val repoName: String = DEFAULT_REPO_NAME,
    private val branch: String = DEFAULT_BRANCH,
    private val nightlyTag: String = DEFAULT_NIGHTLY_TAG,
) {
    private val normalizedApiBase: String = apiBaseUrl.trimEnd('/')
    private val normalizedWebBase: String = webBaseUrl.trimEnd('/')
    private val repoFullName: String = "$repoOwner/$repoName"
    private val allowedDownloadPrefix: String = "$normalizedWebBase/$repoOwner/$repoName/releases/download/"

    suspend fun checkForUpdates(currentBuild: CurrentAppBuild): UpdateCheckResult = withContext(Dispatchers.IO) {
        val workflowFile = currentBuild.platform.workflowFile
        val fallbackWorkflowUrl = "$normalizedWebBase/$repoOwner/$repoName/actions/workflows/$workflowFile"
        val userAgent = buildUserAgent(currentBuild.versionName)

        // 1) Prefer rolling Nightly release manifest (direct download + SHA-256, zero GitHub API rate limit)
        val manifestRun = fetchNightlyManifest(
            currentBuild = currentBuild,
            fallbackWorkflowUrl = fallbackWorkflowUrl,
            userAgent = userAgent,
        )
        if (manifestRun != null) {
            val status = evaluateUpdateStatus(
                currentBuild = currentBuild,
                latestRun = manifestRun,
            )
            val needRecentCommits = (status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD) &&
                manifestRun.headSha.isNotBlank() &&
                !manifestRun.headSha.equals(currentBuild.normalizedCommitSha, ignoreCase = true)

            val commitSummary = if (needRecentCommits) {
                fetchRecentCommits(
                    headSha = manifestRun.headSha,
                    stopAtSha = currentBuild.normalizedCommitSha,
                    userAgent = userAgent,
                )
            } else {
                null
            }

            val recommendedDirect = selectRecommendedDirectAssets(manifestRun.directAssets, currentBuild)
            val enriched = manifestRun.copy(
                recommendedDirectAssets = recommendedDirect,
                aheadBy = commitSummary?.aheadBy,
                recentCommits = commitSummary?.commits.orEmpty(),
            )
            return@withContext UpdateCheckResult(
                status = status,
                currentBuild = currentBuild,
                latestRun = enriched,
                workflowRunsUrl = fallbackWorkflowUrl,
                message = buildStatusMessage(status, currentBuild, enriched),
            )
        }

        // 2) Fallback to GitHub Actions workflow runs API if nightly manifest is not published yet
        val runsUrl = "$normalizedApiBase/repos/$repoOwner/$repoName/actions/workflows/$workflowFile/runs" +
            "?branch=$branch&status=success&per_page=$WORKFLOW_RUNS_PAGE_SIZE"

        val runsResponse = executeGetJson(runsUrl, userAgent, isGitHubApi = true)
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

        val needRecentCommits = (status == UpdateCheckStatus.UPDATE_AVAILABLE ||
            status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD) &&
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

        UpdateCheckResult(
            status = status,
            currentBuild = currentBuild,
            latestRun = enrichedRun,
            workflowRunsUrl = fallbackWorkflowUrl,
            message = buildStatusMessage(status, currentBuild, enrichedRun),
        )
    }

    suspend fun downloadAsset(
        asset: DirectDownloadAsset,
        shortSha: String,
        destDir: File,
        versionName: String = "0.0.0",
        onProgress: suspend (UpdateDownloadProgress) -> Unit = {},
        onVerifying: suspend () -> Unit = {},
    ): UpdateDownloadState {
        val callerContext = currentCoroutineContext()
        return withContext(Dispatchers.IO) {
            val cleanUrl = asset.downloadUrl.trim()
            if (!isAllowedDownloadUrl(cleanUrl, allowedDownloadPrefix)) {
                return@withContext UpdateDownloadState.Failed("下载地址不受信任，已阻止下载")
            }

            val fileName = buildLocalUpdateFileName(shortSha, asset.name)
            if (!destDir.exists() && !destDir.mkdirs()) {
                return@withContext UpdateDownloadState.Failed("无法创建更新缓存目录：${destDir.absolutePath}")
            }
            val destFile = File(destDir, fileName)
            val partFile = File(destDir, "$fileName.part")

            // Reuse already downloaded and verified file when identical SHA-256 is present
            val expectedSha = asset.sha256.trim().lowercase(Locale.US)
            if (destFile.isFile && expectedSha.length == 64) {
                withContext(callerContext) { onVerifying() }
                val existingSha = runCatching { computeFileSha256(destFile) }.getOrNull()
                if (existingSha != null && existingSha.equals(expectedSha, ignoreCase = true)) {
                    return@withContext UpdateDownloadState.Downloaded(
                        asset = asset,
                        localPath = destFile.absolutePath,
                        sha256 = existingSha,
                    )
                }
            }

            cleanupStaleUpdateFiles(destDir, keepNames = setOf(partFile.name))
            runCatching { partFile.delete() }

            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", buildUserAgent(versionName))
                .header("Accept", "application/octet-stream")
                .get()
                .build()

            val call = downloadClient.newCall(request)
            val job = currentCoroutineContext().job
            val cancelHandle = job.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    call.cancel()
                }
            }

            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateDownloadState.Failed("下载更新包失败（HTTP ${response.code}）")
                    }
                    val body = response.body
                        ?: return@withContext UpdateDownloadState.Failed("下载响应内容为空")
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: asset.sizeInBytes.coerceAtLeast(0L)
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReportBytes = 0L
                    var lastReportMs = 0L

                    withContext(callerContext) {
                        onProgress(
                            UpdateDownloadProgress(
                                assetName = asset.name,
                                downloadedBytes = 0L,
                                totalBytes = totalBytes,
                            ),
                        )
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (downloaded - lastReportBytes >= PROGRESS_REPORT_STEP_BYTES ||
                                    now - lastReportMs >= PROGRESS_REPORT_INTERVAL_MS
                                ) {
                                    lastReportBytes = downloaded
                                    lastReportMs = now
                                    val snapshot = UpdateDownloadProgress(
                                        assetName = asset.name,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                    )
                                    withContext(callerContext) { onProgress(snapshot) }
                                }
                            }
                            output.flush()
                            runCatching { output.fd.sync() }
                        }
                    }

                    val finalProgress = UpdateDownloadProgress(
                        assetName = asset.name,
                        downloadedBytes = downloaded,
                        totalBytes = if (totalBytes > 0L) totalBytes else downloaded,
                    )
                    withContext(callerContext) {
                        onProgress(finalProgress)
                        onVerifying()
                    }

                    val actualSha = bytesToHex(digest.digest())
                    if (expectedSha.isNotEmpty() && !actualSha.equals(expectedSha, ignoreCase = true)) {
                        runCatching { partFile.delete() }
                        return@withContext UpdateDownloadState.Failed("更新包 SHA-256 校验未通过，请重新下载")
                    }

                    moveFileReplacing(partFile, destFile)
                    UpdateDownloadState.Downloaded(
                        asset = asset,
                        localPath = destFile.absolutePath,
                        sha256 = actualSha,
                    )
                }
            } catch (ce: CancellationException) {
                runCatching { partFile.delete() }
                throw ce
            } catch (t: Throwable) {
                runCatching { partFile.delete() }
                UpdateDownloadState.Failed("下载更新包失败：${t.message ?: t.javaClass.simpleName}")
            } finally {
                cancelHandle.dispose()
            }
        }
    }

    private fun fetchNightlyManifest(
        currentBuild: CurrentAppBuild,
        fallbackWorkflowUrl: String,
        userAgent: String,
    ): GithubActionsRunInfo? {
        val manifestFile = nightlyManifestFileName(currentBuild)
        val url = "$normalizedWebBase/$repoOwner/$repoName/releases/download/$nightlyTag/$manifestFile"
        val response = executeGetJson(url, userAgent, isGitHubApi = false)
        if (response.errorMessage != null || response.body.isBlank()) return null
        return runCatching {
            parseNightlyManifest(
                rawJson = response.body,
                expectedWorkflowFile = currentBuild.platform.workflowFile,
                fallbackUrl = fallbackWorkflowUrl,
                allowedWebOrigin = normalizedWebBase,
                allowedDownloadPrefix = allowedDownloadPrefix,
            )
        }.getOrNull()
    }

    private fun fetchArtifacts(runId: Long, userAgent: String): List<GithubActionsArtifact> {
        if (runId <= 0L) return emptyList()
        val url = "$normalizedApiBase/repos/$repoOwner/$repoName/actions/runs/$runId/artifacts?per_page=20"
        val response = executeGetJson(url, userAgent, isGitHubApi = true)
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
        val response = executeGetJson(url, userAgent, isGitHubApi = true)
        if (response.errorMessage != null || response.body.isBlank()) return null
        return runCatching { parseCommitWindow(response.body, stopAtSha) }.getOrNull()
    }

    private data class JsonHttpResponse(
        val body: String = "",
        val errorMessage: String? = null,
    )

    private fun executeGetJson(
        url: String,
        userAgent: String,
        isGitHubApi: Boolean,
    ): JsonHttpResponse = runCatching {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Cache-Control", "no-cache")
            .get()
        if (isGitHubApi) {
            reqBuilder
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
        } else {
            reqBuilder.header("Accept", "application/json, */*")
        }
        client.newCall(reqBuilder.build()).execute().use { response ->
            val responseBody = response.body?.byteStream()?.use { stream ->
                String(
                    readBoundedBytesOrThrow(
                        input = stream,
                        maxBytes = MAX_API_RESPONSE_BYTES,
                        tooLargeMessage = "更新清单响应体积超出限制",
                    ),
                    Charsets.UTF_8,
                ).trimStart('\uFEFF')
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
            errorMessage = "无法连接 GitHub：${error.message ?: error.javaClass.simpleName}",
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
        const val DEFAULT_NIGHTLY_TAG: String = "nightly"
        const val REPO_WEB_URL: String = "$DEFAULT_WEB_BASE_URL/$DEFAULT_REPO_OWNER/$DEFAULT_REPO_NAME"
        const val RELEASES_WEB_URL: String = "$REPO_WEB_URL/releases"

        private const val WORKFLOW_RUNS_PAGE_SIZE = 10
        private const val COMMITS_PAGE_SIZE = 10
        private const val MAX_DISPLAY_COMMITS = 6
        private const val MAX_API_RESPONSE_BYTES = 2L * 1024L * 1024L
        private const val PROGRESS_REPORT_STEP_BYTES = 128L * 1024L
        private const val PROGRESS_REPORT_INTERVAL_MS = 100L
        private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

        fun workflowPageUrl(platform: UpdatePlatform): String =
            "$REPO_WEB_URL/actions/workflows/${platform.workflowFile}"

        fun nightlyManifestFileName(currentBuild: CurrentAppBuild): String = when (currentBuild.platform) {
            UpdatePlatform.ANDROID -> "build-meta-android.json"
            UpdatePlatform.WINDOWS -> "build-meta-windows-${normalizeCpuArch(currentBuild.arch)}.json"
            UpdatePlatform.MACOS -> "build-meta-macos-${normalizeCpuArch(currentBuild.arch)}.json"
            UpdatePlatform.LINUX -> "build-meta-linux-${normalizeCpuArch(currentBuild.arch)}.json"
        }

        fun parseNightlyManifest(
            rawJson: String,
            expectedWorkflowFile: String,
            fallbackUrl: String = "$REPO_WEB_URL/actions/workflows/$expectedWorkflowFile",
            allowedWebOrigin: String = DEFAULT_WEB_BASE_URL,
            allowedDownloadPrefix: String = "$REPO_WEB_URL/releases/download/",
        ): GithubActionsRunInfo? {
            val root = JSONObject(rawJson.trimStart('\uFEFF'))
            val headSha = root.optString("commitSha").trim().lowercase(Locale.US)
            val runId = root.optLong("runId", 0L)
            val runNumber = root.optInt("runNumber", 0)
            if (headSha.isEmpty() && runId <= 0L) return null

            val workflowFile = root.optString("workflowFile").trim().ifEmpty { expectedWorkflowFile }
            val workflowName = root.optString("workflowName").trim().ifEmpty { workflowFile }
            val branch = root.optString("branch").trim().ifEmpty { DEFAULT_BRANCH }
            val commitTitle = root.optString("commitTitle").trim().lineSequence().firstOrNull()?.trim().orEmpty()
            val commitAuthor = root.optString("commitAuthor").trim()
            val commitEpoch = root.optLong("commitEpochSeconds", 0L).coerceAtLeast(0L)
            val updatedEpoch = root.optLong("updatedEpochSeconds", 0L).coerceAtLeast(0L)
            val htmlUrl = sanitizeWebUrl(
                raw = root.optString("htmlUrl"),
                fallback = fallbackUrl,
                allowedOrigin = allowedWebOrigin,
            )

            val assetsArray = root.optJSONArray("assets")
            val directAssets = ArrayList<DirectDownloadAsset>(assetsArray?.length() ?: 0)
            if (assetsArray != null) {
                for (i in 0 until assetsArray.length()) {
                    val obj = assetsArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    val downloadUrl = obj.optString("downloadUrl").trim()
                    if (name.isEmpty() || !isSafeAssetName(name)) continue
                    if (!isAllowedDownloadUrl(downloadUrl, allowedDownloadPrefix)) continue
                    val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                    val rawSha = obj.optString("sha256").trim().lowercase(Locale.US)
                    val validSha = if (SHA256_REGEX.matches(rawSha)) rawSha else ""
                    directAssets.add(
                        DirectDownloadAsset(
                            name = name,
                            sizeInBytes = sizeBytes,
                            sha256 = validSha,
                            downloadUrl = downloadUrl,
                        ),
                    )
                }
            }
            if (directAssets.isEmpty()) return null

            return GithubActionsRunInfo(
                runId = runId,
                runNumber = runNumber,
                workflowFile = workflowFile,
                workflowName = workflowName,
                branch = branch,
                event = "push",
                headSha = headSha,
                commitTitle = commitTitle,
                commitAuthor = commitAuthor,
                commitEpochSeconds = commitEpoch,
                updatedEpochSeconds = updatedEpoch,
                htmlUrl = htmlUrl,
                directAssets = directAssets,
            )
        }

        fun selectRecommendedDirectAssets(
            assets: List<DirectDownloadAsset>,
            currentBuild: CurrentAppBuild,
        ): List<DirectDownloadAsset> {
            if (assets.isEmpty()) return emptyList()
            val arch = normalizeCpuArch(currentBuild.arch)
            return when (currentBuild.platform) {
                UpdatePlatform.ANDROID -> {
                    assets.sortedByDescending { it.name.endsWith(".apk", ignoreCase = true) }
                }
                UpdatePlatform.WINDOWS -> {
                    val matched = assets.filter {
                        it.name.endsWith(".exe", ignoreCase = true) && it.name.contains(arch, ignoreCase = true)
                    }
                    matched.ifEmpty { assets.filter { it.name.endsWith(".exe", ignoreCase = true) }.ifEmpty { assets } }
                }
                UpdatePlatform.MACOS -> {
                    val matched = assets.filter {
                        it.name.endsWith(".dmg", ignoreCase = true) && it.name.contains(arch, ignoreCase = true)
                    }
                    matched.ifEmpty { assets.filter { it.name.endsWith(".dmg", ignoreCase = true) }.ifEmpty { assets } }
                }
                UpdatePlatform.LINUX -> {
                    val hint = currentBuild.linuxDistroHint.trim().lowercase(Locale.US)
                    assets.sortedBy { asset ->
                        val lower = asset.name.lowercase(Locale.US)
                        when {
                            hint.contains("arch") -> when {
                                lower.endsWith(".pkg.tar.zst") -> 0
                                lower.endsWith(".tar.gz") -> 1
                                lower.endsWith(".deb") -> 2
                                else -> 3
                            }
                            hint.contains("ubuntu") || hint.contains("debian") -> when {
                                lower.endsWith(".deb") -> 0
                                lower.endsWith(".tar.gz") -> 1
                                lower.endsWith(".pkg.tar.zst") -> 2
                                else -> 3
                            }
                            else -> when {
                                lower.endsWith(".tar.gz") -> 0
                                lower.endsWith(".deb") -> 1
                                lower.endsWith(".pkg.tar.zst") -> 2
                                else -> 3
                            }
                        }
                    }
                }
            }
        }

        fun buildLocalUpdateFileName(shortSha: String, assetName: String): String {
            val cleanAsset = assetName.trim()
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace("..", "_")
                .filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
                .ifEmpty { "hikaria-update.bin" }
            val cleanSha = shortSha.trim().lowercase(Locale.US)
                .filter { it in '0'..'9' || it in 'a'..'f' }
                .take(7)
            if (cleanSha.isEmpty()) return cleanAsset
            return when {
                cleanAsset.startsWith("Hikaria-nightly-", ignoreCase = true) ->
                    "Hikaria-$cleanSha-${cleanAsset.substring("Hikaria-nightly-".length)}"
                cleanAsset.startsWith("hikaria-desktop-nightly-", ignoreCase = true) ->
                    "hikaria-desktop-$cleanSha-${cleanAsset.substring("hikaria-desktop-nightly-".length)}"
                else -> "$cleanSha-$cleanAsset"
            }
        }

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
            val root = JSONObject(rawJson.trimStart('\uFEFF'))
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
            val root = JSONObject(rawJson.trimStart('\uFEFF'))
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
            val array = JSONArray(rawJson.trimStart('\uFEFF'))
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

        private fun isSafeAssetName(name: String): Boolean {
            if (name.isEmpty() || name.contains("..")) return false
            return name.none { it == '/' || it == '\\' || it == '\u0000' || it == '\r' || it == '\n' }
        }

        private fun isAllowedDownloadUrl(url: String, allowedPrefix: String): Boolean {
            if (url.isEmpty() || url.any { it == '\r' || it == '\n' || it == '\u0000' }) return false
            return url.startsWith(allowedPrefix, ignoreCase = true)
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

        private fun bytesToHex(bytes: ByteArray): String {
            val chars = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                chars[i * 2] = HEX_DIGITS[v ushr 4]
                chars[i * 2 + 1] = HEX_DIGITS[v and 0x0F]
            }
            return String(chars)
        }

        private fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    if (read > 0) digest.update(buf, 0, read)
                }
            }
            return bytesToHex(digest.digest())
        }

        private fun cleanupStaleUpdateFiles(destDir: File, keepNames: Set<String>) {
            val children = destDir.listFiles() ?: return
            for (child in children) {
                if (child.isFile && child.name !in keepNames) {
                    runCatching { child.delete() }
                }
            }
        }

        private fun moveFileReplacing(source: File, target: File) {
            val moved = runCatching {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
                true
            }.getOrDefault(false)
            if (moved) return
            if (target.exists()) {
                target.delete()
            }
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = true)
                runCatching { source.delete() }
            }
        }

        private val sharedApiClient: OkHttpClient by lazy {
            SharedHttpClients.baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        private fun defaultClient(): OkHttpClient = sharedApiClient

        private fun defaultDownloadClient(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}

class GithubActionsUpdateController(
    private val client: GithubActionsUpdateClient = GithubActionsUpdateClient(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    var isChecking: Boolean by mutableStateOf(false)
        private set

    var lastResult: UpdateCheckResult? by mutableStateOf(null)
        private set

    var downloadState: UpdateDownloadState by mutableStateOf(UpdateDownloadState.Idle)
        private set

    val hasAvailableUpdate: Boolean
        get() = lastResult?.status == UpdateCheckStatus.UPDATE_AVAILABLE

    private var activeDownloadJob: Job? = null

    @Volatile
    private var lastCompletedCheckAtMs: Long = 0L

    @Volatile
    private var lastAutoFailureAtMs: Long = 0L

    fun shouldRunAutoCheck(
        nowMillis: Long = clock(),
        minIntervalMs: Long = DEFAULT_AUTO_CHECK_INTERVAL_MS,
        retryIntervalMs: Long = DEFAULT_AUTO_CHECK_RETRY_INTERVAL_MS,
    ): Boolean {
        if (isChecking) return false
        if (lastCompletedCheckAtMs > 0L) {
            val elapsed = nowMillis - lastCompletedCheckAtMs
            if (elapsed in 0L until minIntervalMs) return false
        }
        if (lastAutoFailureAtMs > 0L) {
            val elapsed = nowMillis - lastAutoFailureAtMs
            if (elapsed in 0L until retryIntervalMs) return false
        }
        return true
    }

    suspend fun check(currentBuild: CurrentAppBuild): UpdateCheckResult {
        if (isChecking) {
            return lastResult ?: UpdateCheckResult(
                status = UpdateCheckStatus.ERROR,
                currentBuild = currentBuild,
                message = "正在检查更新中…",
            )
        }
        val previousSha = lastResult?.latestRun?.headSha
        isChecking = true
        return try {
            val result = client.checkForUpdates(currentBuild)
            lastResult = result
            val now = clock()
            if (result.status == UpdateCheckStatus.ERROR) {
                lastAutoFailureAtMs = now
            } else {
                lastCompletedCheckAtMs = now
                lastAutoFailureAtMs = 0L
            }
            val nextSha = result.latestRun?.headSha
            if (activeDownloadJob?.isActive != true && previousSha != null && nextSha != previousSha) {
                downloadState = UpdateDownloadState.Idle
            }
            result
        } finally {
            isChecking = false
        }
    }

    suspend fun checkIfDue(
        currentBuild: CurrentAppBuild,
        minIntervalMs: Long = DEFAULT_AUTO_CHECK_INTERVAL_MS,
        retryIntervalMs: Long = DEFAULT_AUTO_CHECK_RETRY_INTERVAL_MS,
    ): UpdateCheckResult? {
        if (!shouldRunAutoCheck(clock(), minIntervalMs, retryIntervalMs)) return null
        val previousSha = lastResult?.latestRun?.headSha
        isChecking = true
        return try {
            val result = client.checkForUpdates(currentBuild)
            val now = clock()
            if (result.status == UpdateCheckStatus.ERROR) {
                lastAutoFailureAtMs = now
            } else {
                lastResult = result
                lastCompletedCheckAtMs = now
                lastAutoFailureAtMs = 0L
                val nextSha = result.latestRun?.headSha
                if (activeDownloadJob?.isActive != true && previousSha != null && nextSha != previousSha) {
                    downloadState = UpdateDownloadState.Idle
                }
            }
            result
        } finally {
            isChecking = false
        }
    }

    companion object {
        const val DEFAULT_AUTO_CHECK_INITIAL_DELAY_MS: Long = 3_000L
        const val DEFAULT_AUTO_CHECK_INTERVAL_MS: Long = 6L * 60L * 60L * 1000L
        const val DEFAULT_AUTO_CHECK_RETRY_INTERVAL_MS: Long = 15L * 60L * 1000L
        const val DEFAULT_AUTO_CHECK_POLL_TICK_MS: Long = 15L * 60L * 1000L
    }

    fun startDownload(
        scope: CoroutineScope,
        asset: DirectDownloadAsset,
        shortSha: String,
        destDir: File,
        versionName: String = "0.0.0",
        onDownloaded: ((File) -> Unit)? = null,
    ) {
        if (activeDownloadJob?.isActive == true) return
        downloadState = UpdateDownloadState.Downloading(
            UpdateDownloadProgress(
                assetName = asset.name,
                downloadedBytes = 0L,
                totalBytes = asset.sizeInBytes,
            ),
        )
        activeDownloadJob = scope.launch {
            try {
                val finalState = client.downloadAsset(
                    asset = asset,
                    shortSha = shortSha,
                    destDir = destDir,
                    versionName = versionName,
                    onProgress = { progress ->
                        downloadState = UpdateDownloadState.Downloading(progress)
                    },
                    onVerifying = {
                        downloadState = UpdateDownloadState.Verifying(asset.name)
                    },
                )
                downloadState = finalState
                if (finalState is UpdateDownloadState.Downloaded) {
                    onDownloaded?.invoke(File(finalState.localPath))
                }
            } catch (_: CancellationException) {
                downloadState = UpdateDownloadState.Idle
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        downloadState = UpdateDownloadState.Idle
    }
}

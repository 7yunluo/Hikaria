// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.BridgeCurrentVersionInfo
import im.yunluo7.hikaria.model.BridgeDeploymentInfo
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeSupervisorType
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdateCheckResult
import im.yunluo7.hikaria.model.BridgeUpdateCommitItem
import im.yunluo7.hikaria.model.BridgeUpdateConfig
import im.yunluo7.hikaria.model.BridgeUpdateJobState
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale

object BridgeUpdateCodec {

    private const val MIN_CHECK_INTERVAL_HOURS = 1
    private const val MAX_CHECK_INTERVAL_HOURS = 168
    private const val DEFAULT_CHECK_INTERVAL_HOURS = 1
    const val MIN_CHECK_INTERVAL_MINUTES = 5
    const val MAX_CHECK_INTERVAL_MINUTES = 10_080
    const val DEFAULT_CHECK_INTERVAL_MINUTES = 15
    private const val MAX_COMMITS_PARSED = 32
    private const val MAX_LOG_LINES_REQUEST = 2000
    private const val MAX_LOG_CHARS = 512 * 1024
    private const val EPOCH_SECONDS_THRESHOLD = 10_000_000_000L
    private const val DEFAULT_MIGRATION_WARNING =
        "本次更新包含数据库结构变更，更新前将自动备份本地 SQLite；如使用外部数据库请先手动备份"

    fun parseUpdateInfo(obj: JSONObject?): BridgeServerUpdateInfo? {
        if (obj == null) return null
        return BridgeServerUpdateInfo(
            current = parseCurrentVersion(obj.optJSONObject("current")),
            deployment = parseDeployment(obj.optJSONObject("deployment")),
            config = parseConfig(obj.optJSONObject("config")),
            check = parseCheckResult(obj.optJSONObject("check")),
            job = parseJobState(obj.optJSONObject("job")),
        )
    }

    fun parseInfoEnvelope(
        obj: JSONObject?,
        defaultError: String = "获取 Bifröst 更新信息失败",
    ): Result<BridgeServerUpdateInfo> {
        if (obj == null) {
            return Result.failure(IllegalStateException(defaultError))
        }
        if (!obj.optBoolean("ok", false)) {
            val error = obj.optCleanString("error").ifBlank { defaultError }
            return Result.failure(IllegalStateException(error))
        }
        val info = parseUpdateInfo(obj.optJSONObject("info"))
            ?: return Result.failure(IllegalStateException("Bifröst 返回的更新信息格式异常"))
        return Result.success(info)
    }

    fun parseApplyEnvelope(
        obj: JSONObject?,
        defaultError: String = "启动 Bifröst 更新失败",
    ): Result<BridgeServerUpdateApplyResult> {
        if (obj == null) {
            return Result.failure(IllegalStateException(defaultError))
        }
        if (!obj.optBoolean("ok", false)) {
            val error = obj.optCleanString("error").ifBlank { defaultError }
            return Result.failure(IllegalStateException(error))
        }
        val info = parseUpdateInfo(obj.optJSONObject("info"))
        val updateId = obj.optCleanString("updateId").ifBlank { info?.job?.updateId.orEmpty() }
        return Result.success(
            BridgeServerUpdateApplyResult(
                updateId = updateId,
                info = info,
            ),
        )
    }

    fun parseLogEnvelope(
        obj: JSONObject?,
        defaultError: String = "获取 Bifröst 更新日志失败",
    ): Result<BridgeServerUpdateLog> {
        if (obj == null) {
            return Result.failure(IllegalStateException(defaultError))
        }
        if (!obj.optBoolean("ok", false)) {
            val error = obj.optCleanString("error").ifBlank { defaultError }
            return Result.failure(IllegalStateException(error))
        }
        val updateId = obj.optCleanString("updateId")
        val rawLog = obj.optRawString("log")
        val boundedLog = if (rawLog.length > MAX_LOG_CHARS) {
            rawLog.takeLast(MAX_LOG_CHARS)
        } else {
            rawLog
        }
        return Result.success(
            BridgeServerUpdateLog(
                updateId = updateId,
                log = boundedLog,
            ),
        )
    }

    fun buildCheckPayload(force: Boolean = true): JSONObject =
        JSONObject().put("force", force)

    fun buildUpdateConfigPayload(
        autoCheckEnabled: Boolean? = null,
        checkIntervalHours: Int? = null,
        checkIntervalMinutes: Int? = null,
        channel: BridgeUpdateChannel? = null,
    ): JSONObject = JSONObject().apply {
        if (autoCheckEnabled != null) {
            put("autoCheckEnabled", autoCheckEnabled)
        }
        if (checkIntervalMinutes != null) {
            val clamped = checkIntervalMinutes.coerceIn(MIN_CHECK_INTERVAL_MINUTES, MAX_CHECK_INTERVAL_MINUTES)
            put("checkIntervalMinutes", clamped)
            put(
                "checkIntervalHours",
                ((clamped + 59) / 60).coerceIn(MIN_CHECK_INTERVAL_HOURS, MAX_CHECK_INTERVAL_HOURS),
            )
        } else if (checkIntervalHours != null) {
            put("checkIntervalHours", checkIntervalHours.coerceIn(MIN_CHECK_INTERVAL_HOURS, MAX_CHECK_INTERVAL_HOURS))
        }
        if (channel != null) {
            put("channel", channel.id)
        }
    }

    fun buildApplyPayload(
        targetCommitSha: String? = null,
        targetVersion: String? = null,
    ): JSONObject = JSONObject().apply {
        targetCommitSha?.trim()?.takeIf { it.isNotEmpty() }?.let { put("targetCommitSha", it) }
        targetVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { put("targetVersion", it) }
    }

    fun buildGetLogPayload(
        updateId: String? = null,
        maxLines: Int = 200,
    ): JSONObject = JSONObject().apply {
        updateId?.trim()?.takeIf { it.isNotEmpty() }?.let { put("updateId", it) }
        put("maxLines", maxLines.coerceIn(1, MAX_LOG_LINES_REQUEST))
    }

    private fun parseCurrentVersion(obj: JSONObject?): BridgeCurrentVersionInfo {
        if (obj == null) return BridgeCurrentVersionInfo()
        val commitSha = obj.optCleanString("commitSha")
        val shortSha = obj.optCleanString("shortSha").ifEmpty { commitSha.take(7) }
        return BridgeCurrentVersionInfo(
            version = obj.optCleanString("version"),
            protocolVersion = obj.optCleanString("protocolVersion"),
            commitSha = commitSha,
            shortSha = shortSha,
            branch = obj.optCleanString("branch"),
            buildTime = obj.optCleanString("buildTime"),
            bootId = obj.optCleanString("bootId"),
        )
    }

    private fun parseDeployment(obj: JSONObject?): BridgeDeploymentInfo {
        if (obj == null) return BridgeDeploymentInfo()
        val mode = BridgeDeploymentMode.fromId(obj.optCleanString("mode"))
        val supervisor = BridgeSupervisorType.fromId(obj.optCleanString("supervisor"))
        return BridgeDeploymentInfo(
            mode = mode,
            modeLabel = obj.optCleanString("modeLabel"),
            supervisor = supervisor,
            supervisorUnit = obj.optCleanString("supervisorUnit"),
            canSelfUpdate = obj.optBoolean("canSelfUpdate", false),
            cantUpdateReason = obj.optCleanString("cantUpdateReason"),
            manualUpdateHint = obj.optCleanString("manualUpdateHint"),
            repo = obj.optCleanString("repo"),
            platform = obj.optCleanString("platform"),
            nodeVersion = obj.optCleanString("nodeVersion"),
        )
    }

    private fun parseConfig(obj: JSONObject?): BridgeUpdateConfig {
        if (obj == null) return BridgeUpdateConfig()
        val rawHours = obj.optNullableInt("checkIntervalHours")
        val rawMinutes = obj.optNullableInt("checkIntervalMinutes")
        val parsedMinutes = when {
            rawMinutes != null && rawMinutes > 0 ->
                rawMinutes.coerceIn(MIN_CHECK_INTERVAL_MINUTES, MAX_CHECK_INTERVAL_MINUTES)

            rawHours != null && rawHours > 0 ->
                (rawHours.coerceIn(MIN_CHECK_INTERVAL_HOURS, MAX_CHECK_INTERVAL_HOURS) * 60)
                    .coerceIn(MIN_CHECK_INTERVAL_MINUTES, MAX_CHECK_INTERVAL_MINUTES)

            else -> DEFAULT_CHECK_INTERVAL_MINUTES
        }
        val parsedHours = when {
            rawHours != null -> rawHours.coerceIn(MIN_CHECK_INTERVAL_HOURS, MAX_CHECK_INTERVAL_HOURS)
            else -> ((parsedMinutes + 59) / 60).coerceIn(MIN_CHECK_INTERVAL_HOURS, MAX_CHECK_INTERVAL_HOURS)
        }
        return BridgeUpdateConfig(
            autoCheckEnabled = obj.optBoolean("autoCheckEnabled", true),
            checkIntervalHours = parsedHours,
            checkIntervalMinutes = parsedMinutes,
            channel = BridgeUpdateChannel.fromId(obj.optCleanString("channel")),
            allowRemoteApply = obj.optBoolean("allowRemoteApply", true),
        )
    }

    private fun parseCheckResult(obj: JSONObject?): BridgeUpdateCheckResult {
        if (obj == null) return BridgeUpdateCheckResult()
        val latestCommitSha = obj.optCleanString("latestCommitSha")
        val latestShortSha = obj.optCleanString("latestShortSha").ifEmpty { latestCommitSha.take(7) }
        val publishedRaw = obj.optCleanString("publishedAt")
        val publishedMs = obj.optEpochMillis("publishedAt")
        val migrationWarning = parseMigrationWarning(obj)
        val runNumber = (obj.optNullableInt("runNumber") ?: 0).coerceAtLeast(0)
        return BridgeUpdateCheckResult(
            checking = obj.optBoolean("checking", false),
            lastCheckedAt = obj.optEpochMillis("lastCheckedAt"),
            hasUpdate = obj.optBoolean("hasUpdate", false),
            sourceType = BridgeUpdateSourceType.fromId(obj.optCleanString("sourceType")),
            latestVersion = obj.optCleanString("latestVersion"),
            latestCommitSha = latestCommitSha,
            latestShortSha = latestShortSha,
            latestBranch = obj.optCleanString("latestBranch"),
            publishedAt = publishedRaw,
            publishedAtMs = publishedMs,
            releaseUrl = sanitizeHttpUrl(obj.optCleanString("releaseUrl")),
            releaseNotes = obj.optRawString("releaseNotes").trim(),
            commits = parseCommits(obj.optJSONArray("commits")),
            aheadBy = obj.optNullableInt("aheadBy")?.takeIf { it >= 0 },
            migrationWarning = migrationWarning,
            error = obj.optCleanString("error"),
            runNumber = runNumber,
            bundleUrl = sanitizeHttpUrl(obj.optCleanString("bundleUrl")),
            bundleSha256 = obj.optCleanString("bundleSha256").lowercase(Locale.US),
        )
    }

    private fun parseCommits(arr: JSONArray?): List<BridgeUpdateCommitItem> {
        if (arr == null || arr.length() == 0) return emptyList()
        val limit = minOf(arr.length(), MAX_COMMITS_PARSED)
        val out = ArrayList<BridgeUpdateCommitItem>(limit)
        for (i in 0 until limit) {
            val item = arr.optJSONObject(i) ?: continue
            val sha = item.optCleanString("sha")
            val shortSha = item.optCleanString("shortSha").ifEmpty { sha.take(7) }
            val message = item.optRawString("message").trim()
            if (sha.isEmpty() && shortSha.isEmpty() && message.isEmpty()) continue
            out.add(
                BridgeUpdateCommitItem(
                    sha = sha,
                    shortSha = shortSha,
                    message = message,
                    author = item.optCleanString("author"),
                    date = item.optCleanString("date"),
                    url = sanitizeHttpUrl(item.optCleanString("url")),
                ),
            )
        }
        return out
    }

    private fun parseJobState(obj: JSONObject?): BridgeUpdateJobState {
        if (obj == null) return BridgeUpdateJobState()
        val phase = BridgeUpdatePhase.fromId(obj.optCleanString("phase"))
        val rawProgress = obj.optNullableInt("progress") ?: 0
        return BridgeUpdateJobState(
            updateId = obj.optCleanString("updateId"),
            active = obj.optBoolean("active", phase.isInProgress),
            phase = phase,
            progress = rawProgress.coerceIn(0, 100),
            message = obj.optCleanString("message"),
            targetVersion = obj.optCleanString("targetVersion"),
            targetCommitSha = obj.optCleanString("targetCommitSha"),
            previousVersion = obj.optCleanString("previousVersion"),
            previousCommitSha = obj.optCleanString("previousCommitSha"),
            startedAt = obj.optEpochMillis("startedAt"),
            finishedAt = obj.optEpochMillis("finishedAt"),
            error = obj.optCleanString("error"),
            rollbackSucceeded = obj.optNullableBoolean("rollbackSucceeded"),
            logAvailable = obj.optBoolean("logAvailable", false),
        )
    }

    private fun parseMigrationWarning(obj: JSONObject): String {
        if (!obj.has("migrationWarning") || obj.isNull("migrationWarning")) return ""
        val raw = obj.opt("migrationWarning") ?: return ""
        return when (raw) {
            is Boolean -> if (raw) DEFAULT_MIGRATION_WARNING else ""
            is String -> {
                val clean = raw.trim()
                when {
                    clean.isEmpty() -> ""
                    clean.equals("false", ignoreCase = true) || clean.equals("null", ignoreCase = true) -> ""
                    clean.equals("true", ignoreCase = true) -> DEFAULT_MIGRATION_WARNING
                    else -> clean
                }
            }
            else -> ""
        }
    }

    private fun sanitizeHttpUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.any { it == '\r' || it == '\n' || it == '\u0000' }) return ""
        return if (clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)) {
            clean
        } else {
            ""
        }
    }

    private fun JSONObject.optCleanString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val raw = opt(key) ?: return ""
        if (raw == JSONObject.NULL) return ""
        val str = raw.toString().trim()
        return if (str.equals("null", ignoreCase = true)) "" else str
    }

    private fun JSONObject.optRawString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val raw = opt(key) ?: return ""
        if (raw == JSONObject.NULL) return ""
        val str = raw.toString()
        return if (str.equals("null", ignoreCase = true)) "" else str
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key) ?: return null
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key) ?: return null
        return when (raw) {
            is Boolean -> raw
            is String -> when (raw.trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
            else -> null
        }
    }

    private fun JSONObject.optEpochMillis(key: String): Long {
        if (!has(key) || isNull(key)) return 0L
        val raw = opt(key) ?: return 0L
        return when (raw) {
            is Number -> normalizeEpochMillis(raw.toLong())
            is String -> parseTimestampToMillis(raw)
            else -> 0L
        }
    }

    private fun normalizeEpochMillis(value: Long): Long {
        if (value <= 0L) return 0L
        return if (value < EPOCH_SECONDS_THRESHOLD) value * 1000L else value
    }

    internal fun parseTimestampToMillis(raw: String): Long {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return 0L
        clean.toLongOrNull()?.let { return normalizeEpochMillis(it) }
        return runCatching { OffsetDateTime.parse(clean).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(clean).toEpochMilli() }
            .getOrDefault(0L)
    }
}

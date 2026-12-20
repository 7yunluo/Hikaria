// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import kotlin.math.abs

const val MAX_CONCURRENT_GROUP_FILE_UPLOADS = 3
const val GROUP_FILE_COMMIT_MIN_TIMEOUT_MS = 10L * 60_000L
const val GROUP_FILE_COMMIT_MAX_TIMEOUT_MS = 4L * 3600_000L
private const val GROUP_FILE_COMMIT_MIN_THROUGHPUT_BYTES_PER_SEC = 256L * 1024L

fun computeGroupFileCommitTimeoutMs(fileSizeBytes: Long): Long {
    val safeSize = fileSizeBytes.coerceAtLeast(0L)
    val extraMs = (safeSize / GROUP_FILE_COMMIT_MIN_THROUGHPUT_BYTES_PER_SEC) * 1000L
    return (GROUP_FILE_COMMIT_MIN_TIMEOUT_MS + extraMs)
        .coerceIn(GROUP_FILE_COMMIT_MIN_TIMEOUT_MS, GROUP_FILE_COMMIT_MAX_TIMEOUT_MS)
}

enum class GroupFileUploadStatus {
    QUEUED,
    PREPARING,
    UPLOADING,
    COMMITTING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
}

@Immutable
data class GroupFileUploadTask(
    val taskId: String,
    val groupId: Long,
    val roomId: Long,
    val pid: String,
    val fileName: String,
    val fileSize: Long = 0L,
    val progress: Float = 0f,
    val status: GroupFileUploadStatus = GroupFileUploadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAtMs: Long = 0L,
    val finishedAtMs: Long? = null,
    val canRetry: Boolean = false,
    val attemptId: Int = 1,
) {
    val isActive: Boolean
        get() = status == GroupFileUploadStatus.QUEUED ||
            status == GroupFileUploadStatus.PREPARING ||
            status == GroupFileUploadStatus.UPLOADING ||
            status == GroupFileUploadStatus.COMMITTING

    val isFinished: Boolean
        get() = status == GroupFileUploadStatus.SUCCEEDED ||
            status == GroupFileUploadStatus.FAILED ||
            status == GroupFileUploadStatus.CANCELLED
}

fun shouldEmitGroupFileUploadProgress(
    lastEmittedProgress: Float,
    lastEmittedAtMs: Long,
    nextProgress: Float,
    nowMs: Long,
    minDelta: Float = 0.01f,
    minIntervalMs: Long = 180L,
): Boolean {
    val clamped = nextProgress.coerceIn(0f, 1f)
    if (lastEmittedAtMs <= 0L || clamped <= 0f || clamped >= 1f) return true
    if (abs(clamped - lastEmittedProgress) >= minDelta) return true
    return nowMs - lastEmittedAtMs >= minIntervalMs
}
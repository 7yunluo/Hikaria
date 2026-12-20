// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.GROUP_FILE_COMMIT_MAX_TIMEOUT_MS
import im.yunluo7.hikaria.data.GROUP_FILE_COMMIT_MIN_TIMEOUT_MS
import im.yunluo7.hikaria.data.GroupFileUploadStatus
import im.yunluo7.hikaria.data.GroupFileUploadTask
import im.yunluo7.hikaria.data.computeGroupFileCommitTimeoutMs
import im.yunluo7.hikaria.data.copyStreamToFileWithSha256
import im.yunluo7.hikaria.data.shouldEmitGroupFileUploadProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class GroupFileUploadModelsTest {

    @Test
    fun commitTimeoutScalesWithFileSizeAndClamps() {
        assertEquals(GROUP_FILE_COMMIT_MIN_TIMEOUT_MS, computeGroupFileCommitTimeoutMs(-1L))
        assertEquals(GROUP_FILE_COMMIT_MIN_TIMEOUT_MS, computeGroupFileCommitTimeoutMs(0L))

        val oneHundredMb = 100L * 1024L * 1024L
        val expected100Mb = GROUP_FILE_COMMIT_MIN_TIMEOUT_MS + 400L * 1000L
        assertEquals(expected100Mb, computeGroupFileCommitTimeoutMs(oneHundredMb))

        val oneGb = 1024L * 1024L * 1024L
        assertTrue(computeGroupFileCommitTimeoutMs(oneGb) > expected100Mb)

        val huge = 100L * 1024L * 1024L * 1024L
        assertEquals(GROUP_FILE_COMMIT_MAX_TIMEOUT_MS, computeGroupFileCommitTimeoutMs(huge))
    }

    @Test
    fun taskLifecycleFlagsMatchStatuses() {
        val activeStatuses = listOf(
            GroupFileUploadStatus.QUEUED,
            GroupFileUploadStatus.PREPARING,
            GroupFileUploadStatus.UPLOADING,
            GroupFileUploadStatus.COMMITTING,
        )
        val finishedStatuses = listOf(
            GroupFileUploadStatus.SUCCEEDED,
            GroupFileUploadStatus.FAILED,
            GroupFileUploadStatus.CANCELLED,
        )
        for (status in activeStatuses) {
            val task = GroupFileUploadTask("t1", 123L, -123L, "/", "a.bin", status = status)
            assertTrue("Expected active for $status", task.isActive)
            assertFalse("Expected not finished for $status", task.isFinished)
        }
        for (status in finishedStatuses) {
            val task = GroupFileUploadTask("t1", 123L, -123L, "/", "a.bin", status = status)
            assertFalse("Expected not active for $status", task.isActive)
            assertTrue("Expected finished for $status", task.isFinished)
        }
    }

    @Test
    fun progressThrottlingEmitsBoundariesDeltaAndInterval() {
        assertTrue(shouldEmitGroupFileUploadProgress(-1f, 0L, 0.001f, 1000L))
        assertTrue(shouldEmitGroupFileUploadProgress(0.5f, 1000L, 0f, 1010L))
        assertTrue(shouldEmitGroupFileUploadProgress(0.5f, 1000L, 1f, 1010L))
        assertFalse(shouldEmitGroupFileUploadProgress(0.50f, 1000L, 0.505f, 1050L))
        assertTrue(shouldEmitGroupFileUploadProgress(0.50f, 1000L, 0.52f, 1050L))
        assertTrue(shouldEmitGroupFileUploadProgress(0.50f, 1000L, 0.505f, 1200L))
    }

    @Test
    fun copyStreamToFileWithSha256CopiesUnboundedAndComputesDigest() {
        val payload = ByteArray(256 * 1024 + 37) { idx -> (idx * 31).toByte() }
        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }
        val tempFile = File.createTempFile("gfs_stream_test_", ".bin")
        var lastCopied = 0L
        try {
            val (size, sha256) = copyStreamToFileWithSha256(ByteArrayInputStream(payload), tempFile) { copied ->
                lastCopied = copied
            }
            assertEquals(payload.size.toLong(), size)
            assertEquals(payload.size.toLong(), lastCopied)
            assertEquals(expectedHash, sha256)
            assertEquals(payload.size.toLong(), tempFile.length())
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun copyStreamToFileWithSha256DeletesTempFileOnAbort() {
        val tempFile = File.createTempFile("gfs_stream_abort_", ".bin")
        val failingStream = object : InputStream() {
            private var remaining = 100_000
            override fun read(): Int {
                if (remaining <= 0) throw IllegalStateException("aborted")
                remaining--
                return 0x42
            }
        }
        val err = runCatching {
            copyStreamToFileWithSha256(failingStream, tempFile) { copied ->
                if (copied >= 64 * 1024) throw IllegalStateException("cancelled")
            }
        }.exceptionOrNull()
        assertTrue(err is IllegalStateException)
        assertFalse("Temp file should be deleted on failure", tempFile.exists())
    }
}
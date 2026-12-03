// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Disk-backed LRU cache for compressed outgoing videos, keyed by the SHA-256 of the source video
 * and encoding profile version so repeated sends skip re-transcoding and produce identical hashes.
 */
class OutgoingVideoCacheStore(
    private val cacheDir: File,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
) {
    private val lock = Any()

    fun getCachedFile(cacheKey: String): File? = synchronized(lock) {
        if (cacheKey.isBlank()) return null
        val target = File(cacheDir, "$cacheKey.mp4")
        if (!target.exists() || !target.isFile || target.length() <= 0L) {
            return null
        }
        target.setLastModified(System.currentTimeMillis())
        return target
    }

    fun putCompressedFile(cacheKey: String, compressedFile: File): File = synchronized(lock) {
        require(cacheKey.isNotBlank()) { "cacheKey must not be blank" }
        require(compressedFile.exists() && compressedFile.isFile && compressedFile.length() > 0L) {
            "compressedFile does not exist or is empty: ${compressedFile.absolutePath}"
        }
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }

        val targetName = "$cacheKey.mp4"
        val target = File(cacheDir, targetName)
        if (compressedFile.canonicalFile == target.canonicalFile) {
            target.setLastModified(System.currentTimeMillis())
            evictIfNeeded(protectedName = targetName)
            return target
        }

        val tmp = File(cacheDir, "$targetName.tmp.${System.nanoTime()}")
        try {
            compressedFile.copyTo(tmp, overwrite = true)
            if (target.exists() && !target.delete()) {
                tmp.copyTo(target, overwrite = true)
                runCatching { tmp.delete() }
            } else if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                runCatching { tmp.delete() }
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }

        target.setLastModified(System.currentTimeMillis())
        evictIfNeeded(protectedName = targetName)
        return target
    }

    private fun evictIfNeeded(protectedName: String?) {
        val entries = cacheDir.listFiles() ?: return
        val now = System.currentTimeMillis()
        val cachedFiles = mutableListOf<File>()
        for (file in entries) {
            if (!file.isFile) continue
            if (file.name.contains(".tmp.")) {
                if (now - file.lastModified() > ORPHAN_TMP_TTL_MS) {
                    runCatching { file.delete() }
                }
                continue
            }
            if (file.name.endsWith(".mp4")) {
                if (file.length() <= 0L) {
                    runCatching { file.delete() }
                } else {
                    cachedFiles.add(file)
                }
            }
        }

        var count = cachedFiles.size
        var totalBytes = cachedFiles.sumOf { it.length() }
        if (count <= maxEntries && totalBytes <= maxTotalBytes) {
            return
        }

        cachedFiles.sortBy { it.lastModified() }
        for (candidate in cachedFiles) {
            if (count <= maxEntries && totalBytes <= maxTotalBytes) break
            if (candidate.name == protectedName) continue
            val len = candidate.length()
            if (runCatching { candidate.delete() }.getOrDefault(false)) {
                count -= 1
                totalBytes -= len
            }
        }
    }

    companion object {
        const val PROFILE_VERSION: String = "v1_720p_2500k_128k"
        const val DEFAULT_MAX_ENTRIES: Int = 16
        const val DEFAULT_MAX_TOTAL_BYTES: Long = 256L * 1024L * 1024L
        private const val ORPHAN_TMP_TTL_MS: Long = 10L * 60L * 1000L

        fun buildCacheKey(
            sourceSha256Hex: String,
            profileVersion: String = PROFILE_VERSION,
        ): String {
            val cleanHash = sourceSha256Hex.lowercase().replace(Regex("[^a-f0-9]"), "")
            val cleanProfile = profileVersion.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            return "${cleanProfile}_$cleanHash"
        }

        fun computeFileSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

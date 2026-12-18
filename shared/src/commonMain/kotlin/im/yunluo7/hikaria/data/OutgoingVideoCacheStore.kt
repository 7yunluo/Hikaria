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

    private class CachedFileMeta(
        val file: File,
        val size: Long,
        val lastModified: Long,
    )

    private fun evictIfNeeded(protectedName: String?) {
        val entries = cacheDir.listFiles() ?: return
        val now = System.currentTimeMillis()
        val cachedFiles = ArrayList<CachedFileMeta>(entries.size)
        var totalBytes = 0L
        for (file in entries) {
            if (!file.isFile) continue
            val name = file.name
            if (name.contains(".tmp.")) {
                if (now - file.lastModified() > ORPHAN_TMP_TTL_MS) {
                    runCatching { file.delete() }
                }
                continue
            }
            if (name.endsWith(".mp4")) {
                val size = file.length()
                if (size <= 0L) {
                    runCatching { file.delete() }
                } else {
                    cachedFiles.add(CachedFileMeta(file = file, size = size, lastModified = file.lastModified()))
                    totalBytes += size
                }
            }
        }

        var count = cachedFiles.size
        if (count <= maxEntries && totalBytes <= maxTotalBytes) {
            return
        }

        cachedFiles.sortWith(CACHED_FILE_LRU_ORDER)
        for (i in cachedFiles.indices) {
            if (count <= maxEntries && totalBytes <= maxTotalBytes) break
            val candidate = cachedFiles[i]
            if (candidate.file.name == protectedName) continue
            if (runCatching { candidate.file.delete() }.getOrDefault(false)) {
                count -= 1
                totalBytes -= candidate.size
            }
        }
    }

    companion object {
        const val PROFILE_VERSION: String = "v1_720p_2500k_128k"
        const val DEFAULT_MAX_ENTRIES: Int = 16
        const val DEFAULT_MAX_TOTAL_BYTES: Long = 256L * 1024L * 1024L
        private const val ORPHAN_TMP_TTL_MS: Long = 10L * 60L * 1000L
        private const val HEX_CHARS = "0123456789abcdef"

        private val CACHED_FILE_LRU_ORDER = Comparator<CachedFileMeta> { a, b ->
            a.lastModified.compareTo(b.lastModified)
        }

        private val VIDEO_SHA256_THREAD_LOCAL: ThreadLocal<MessageDigest> = ThreadLocal.withInitial {
            MessageDigest.getInstance("SHA-256")
        }

        fun buildCacheKey(
            sourceSha256Hex: String,
            profileVersion: String = PROFILE_VERSION,
        ): String {
            val sb = StringBuilder(profileVersion.length + 1 + sourceSha256Hex.length)
            for (i in profileVersion.indices) {
                val ch = profileVersion[i]
                if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_' || ch == '-') {
                    sb.append(ch)
                } else {
                    sb.append('_')
                }
            }
            sb.append('_')
            for (i in sourceSha256Hex.indices) {
                val ch = sourceSha256Hex[i]
                when {
                    ch in '0'..'9' || ch in 'a'..'f' -> sb.append(ch)
                    ch in 'A'..'F' -> sb.append((ch.code + 32).toChar())
                }
            }
            return sb.toString()
        }

        fun computeFileSha256Hex(file: File): String {
            val digest = VIDEO_SHA256_THREAD_LOCAL.get() ?: MessageDigest.getInstance("SHA-256")
            digest.reset()
            val buf = ByteArray(64 * 1024)
            try {
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                    }
                }
                val hash = digest.digest()
                val chars = CharArray(hash.size * 2)
                for (i in hash.indices) {
                    val v = hash[i].toInt() and 0xFF
                    chars[i * 2] = HEX_CHARS[v ushr 4]
                    chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
                }
                return String(chars)
            } catch (t: Throwable) {
                digest.reset()
                throw t
            }
        }
    }
}

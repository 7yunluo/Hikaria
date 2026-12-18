// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import java.io.File
import java.io.FileOutputStream

/** 桌面端账号注册表持久化存储（configDir/accounts.json）。 */
class DesktopAccountRegistryStore(
    private val file: File,
) {
    private val ioLock = Any()
    private var lastWrittenContent: String? = null
    private var lastWrittenMtime: Long = -1L
    private var lastWrittenLen: Long = -1L

    fun load(legacyPrefs: DesktopPreferences? = null): AccountRegistryState = synchronized(ioLock) {
        if (file.exists() && file.isFile) {
            val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            if (!raw.isNullOrBlank()) {
                lastWrittenContent = raw
                lastWrittenMtime = file.lastModified()
                lastWrittenLen = file.length()
                return@synchronized AccountRegistryCodec.decode(raw)
            }
        }
        val legacyConfig = legacyPrefs?.load()?.bridgeConfig
        val seededUrl = legacyConfig?.serverUrl
            ?.takeIf {
                it.isNotBlank() &&
                    (it != BridgeConfig.DEFAULT_BRIDGE_URL || Ed25519Auth.isValidPrivateKeyHex(legacyConfig.privateKey))
            }
            .orEmpty()
        val initial = AccountRegistryState().let { base ->
            if (seededUrl.isNotBlank()) base.withServerUrl(LEGACY_ACCOUNT_ID, seededUrl) else base
        }
        save(initial)
        initial
    }

    fun save(state: AccountRegistryState) = synchronized(ioLock) {
        val encoded = AccountRegistryCodec.encode(state)
        if (encoded == lastWrittenContent &&
            file.isFile &&
            file.lastModified() == lastWrittenMtime &&
            file.length() == lastWrittenLen
        ) {
            return@synchronized
        }
        writeAtomically(encoded)
        lastWrittenContent = encoded
        lastWrittenMtime = file.lastModified()
        lastWrittenLen = file.length()
    }

    private fun writeAtomically(content: String) {
        file.parentFile?.mkdirs()
        val tmpFile = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmpFile.renameTo(file)) {
                tmpFile.copyTo(file, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }
}

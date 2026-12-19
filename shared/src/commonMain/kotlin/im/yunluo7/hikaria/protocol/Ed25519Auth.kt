// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/**
 * 与 icalingua-bridge-oicq (@noble/ed25519@1.7.1) 完全兼容的 Ed25519 挑战签名工具。
 *
 * 注意：Bridge 下发的 MD5 salt 是 32 位 hex 字符串，服务端验签时按 hex 解码为 16 字节原始消息，
 * 而不是按 UTF-8 32 字节。
 */
object Ed25519Auth {

    fun normalizePrivateKeyHex(raw: String): String {
        val stripped = raw.filterNot { it.isWhitespace() }
        val withoutPrefix = if (stripped.startsWith("0x", ignoreCase = true)) {
            stripped.substring(2)
        } else {
            stripped
        }
        return withoutPrefix.lowercase()
    }

    fun isValidPrivateKeyHex(privateKeyHex: String): Boolean {
        val clean = normalizePrivateKeyHex(privateKeyHex)
        if (clean.length != 64) return false
        return clean.all { it in '0'..'9' || it in 'a'..'f' }
    }

    fun signChallengeHex(saltHex: String, privateKeyHex: String): String {
        val messageBytes = hexToBytes(saltHex.filterNot { it.isWhitespace() })
        val seed = hexToBytes(normalizePrivateKeyHex(privateKeyHex))
        require(seed.size == 32) { "Ed25519 私钥必须为 32 字节（64 位 hex）" }

        val privateKey = Ed25519PrivateKeyParameters(seed, 0)
        val signer = Ed25519Signer()
        signer.init(true, privateKey)
        signer.update(messageBytes, 0, messageBytes.size)
        return bytesToHex(signer.generateSignature())
    }

    fun derivePublicKeyHex(privateKeyHex: String): String {
        val seed = hexToBytes(normalizePrivateKeyHex(privateKeyHex))
        require(seed.size == 32) { "Ed25519 私钥必须为 32 字节（64 位 hex）" }
        val privateKey = Ed25519PrivateKeyParameters(seed, 0)
        return bytesToHex(privateKey.generatePublicKey().encoded)
    }

    fun verifyChallengeHex(signatureHex: String, saltHex: String, publicKeyHex: String): Boolean {
        val sig = hexToBytes(signatureHex.filterNot { it.isWhitespace() })
        val msg = hexToBytes(saltHex.filterNot { it.isWhitespace() })
        val pubBytes = hexToBytes(publicKeyHex.filterNot { it.isWhitespace() })
        if (sig.size != 64 || pubBytes.size != 32) return false
        val publicKey = Ed25519PublicKeyParameters(pubBytes, 0)
        val verifier = Ed25519Signer()
        verifier.init(false, publicKey)
        verifier.update(msg, 0, msg.size)
        return verifier.verifySignature(sig)
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "十六进制字符串长度必须为偶数" }
        return ByteArray(clean.length / 2) { index ->
            val hi = Character.digit(clean[index * 2], 16)
            val lo = Character.digit(clean[index * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "非法十六进制字符" }
            ((hi shl 4) or lo).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.Ed25519Auth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ed25519AuthTest {

    // Test vector from icalingua-bridge-oicq/README.md (local test keypair only)
    private val testPrivHex = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    private val testPubHex = "207a067892821e25d770f1fba0c47c11ff4b813e54162ece9eb839e076231ab6"

    @Test
    fun derivesExpectedPublicKeyFromReadmeVector() {
        assertEquals(testPubHex, Ed25519Auth.derivePublicKeyHex(testPrivHex))
    }

    @Test
    fun signsAndVerifiesMd5ChallengeHex() {
        val saltHex = "d41d8cd98f00b204e9800998ecf8427e"
        val sigHex = Ed25519Auth.signChallengeHex(saltHex, testPrivHex)
        assertEquals(128, sigHex.length)
        assertTrue(Ed25519Auth.verifyChallengeHex(sigHex, saltHex, testPubHex))
        assertFalse(Ed25519Auth.verifyChallengeHex(sigHex, "00000000000000000000000000000000", testPubHex))
    }

    @Test
    fun validatesPrivateKeyHexFormat() {
        assertTrue(Ed25519Auth.isValidPrivateKeyHex(testPrivHex))
        assertFalse(Ed25519Auth.isValidPrivateKeyHex("1234"))
        assertFalse(Ed25519Auth.isValidPrivateKeyHex("z".repeat(64)))
    }
}

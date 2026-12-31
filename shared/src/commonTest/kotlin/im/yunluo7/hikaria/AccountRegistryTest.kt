// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryCodec
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AccountScopedPreferenceKeys
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.isValidAccountId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRegistryTest {

    @Test
    fun missingOrCorruptRegistryFallsBackToLegacyAccount() {
        listOf(null, "", "not json", "{}", """{"accounts":[{"id":"../evil"}]}""").forEach { raw ->
            val state = AccountRegistryCodec.decode(raw)
            assertEquals(listOf(LEGACY_ACCOUNT_ID), state.accounts.map { it.id })
            assertEquals(LEGACY_ACCOUNT_ID, state.activeId)
        }
    }

    @Test
    fun roundTripKeepsOrderActiveAndIdentity() {
        val state = AccountRegistryState()
            .withIdentity(LEGACY_ACCOUNT_ID, 10001L, "主号")
            .withAdded(AccountProfile(id = "a0123456789", serverUrl = "https://b.example", createdAtMs = 5L))
            .withRenamed("a0123456789", "  小号\n ")
        val decoded = AccountRegistryCodec.decode(AccountRegistryCodec.encode(state))
        assertEquals(state, decoded)
        assertEquals("a0123456789", decoded.activeId)
        assertEquals("小号", decoded.active.displayName)
        assertEquals("主号", decoded.find(LEGACY_ACCOUNT_ID)?.displayName)
    }

    @Test
    fun decodeDropsDuplicateAndInvalidIdsAndRepairsActive() {
        val raw = """{"activeId":"missing","accounts":[
            {"id":"default","uin":1},{"id":"default","uin":2},{"id":"Bad Id"},{"id":"a1"}]}"""
        val state = AccountRegistryCodec.decode(raw)
        assertEquals(listOf("default", "a1"), state.accounts.map { it.id })
        assertEquals(1L, state.find("default")?.uin)
        assertEquals("default", state.activeId)
    }

    @Test
    fun activeAndLastAccountCannotBeRemoved() {
        val single = AccountRegistryState()
        assertSame(single, single.withRemoved(LEGACY_ACCOUNT_ID))
        val two = single.withAdded(AccountProfile(id = "a1"))
        assertSame(two, two.withRemoved("a1"))
        val removed = two.withRemoved(LEGACY_ACCOUNT_ID)
        assertEquals(listOf("a1"), removed.accounts.map { it.id })
    }

    @Test
    fun addRejectsDuplicatesAndInvalidIds() {
        val state = AccountRegistryState()
        assertSame(state, state.withAdded(AccountProfile(id = LEGACY_ACCOUNT_ID)))
        assertSame(state, state.withAdded(AccountProfile(id = "../x")))
        val inactive = state.withAdded(AccountProfile(id = "a2"), activate = false)
        assertEquals(LEGACY_ACCOUNT_ID, inactive.activeId)
        assertEquals("a2", inactive.withActive("a2").activeId)
        assertSame(inactive, inactive.withActive("nope"))
    }

    @Test
    fun identityUpdateKeepsKnownValuesAndIsNoOpWhenUnchanged() {
        val state = AccountRegistryState().withIdentity(LEGACY_ACCOUNT_ID, 42L, "昵称")
        assertSame(state, state.withIdentity(LEGACY_ACCOUNT_ID, 42L, "昵称"))
        val kept = state.withIdentity(LEGACY_ACCOUNT_ID, 0L, " ")
        assertEquals(42L, kept.active.uin)
        assertEquals("昵称", kept.active.nick)
    }

    @Test
    fun generatedIdsAreValidAndUnique() {
        val existing = mutableSetOf(LEGACY_ACCOUNT_ID)
        repeat(50) {
            val id = AccountRegistryCodec.newAccountId(existing)
            assertTrue(isValidAccountId(id))
            assertFalse(id in existing)
            existing += id
        }
        assertNotEquals(LEGACY_ACCOUNT_ID, AccountRegistryCodec.newAccountId(existing))
    }

    @Test
    fun displayNameFallsBackThroughLabelNickUin() {
        assertEquals("未登录账号", AccountProfile(id = "a1").displayName)
        assertEquals("123", AccountProfile(id = "a1", uin = 123L).displayName)
        assertEquals("n", AccountProfile(id = "a1", uin = 123L, nick = "n").displayName)
        assertEquals("l", AccountProfile(id = "a1", uin = 123L, nick = "n", label = "l").displayName)
    }

    @Test
    fun bridgeCredentialsAreAccountScoped() {
        assertTrue(AccountScopedPreferenceKeys.isAccountScoped("bridge_private_key"))
        assertTrue(AccountScopedPreferenceKeys.isAccountScoped("bridge_server_url"))
        assertTrue(AccountScopedPreferenceKeys.isAccountScoped("include_muted_in_unread"))
        assertFalse(AccountScopedPreferenceKeys.isAccountScoped("theme_mode"))
    }
}

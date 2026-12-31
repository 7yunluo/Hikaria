// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 内置旧数据所在的账号 ID，沿用升级前的存储位置。 */
const val LEGACY_ACCOUNT_ID = "default"

fun isValidAccountId(id: String): Boolean {
    val len = id.length
    if (len == 0 || len > 32) return false
    val first = id[0]
    if (first !in 'a'..'z' && first !in '0'..'9') return false
    for (i in 1 until len) {
        val ch = id[i]
        if (ch !in 'a'..'z' && ch !in '0'..'9' && ch != '_' && ch != '-') return false
    }
    return true
}

/** 账号注册表中的一个账号条目（不含私钥）。 */
@Immutable
data class AccountProfile(
    val id: String,
    val label: String = "",
    val uin: Long = 0L,
    val nick: String = "",
    val serverUrl: String = "",
    val createdAtMs: Long = 0L,
) {
    val isLegacy: Boolean get() = id == LEGACY_ACCOUNT_ID

    /** 账号菜单与设置页显示的名称。 */
    val displayName: String
        get() = label.trim().ifEmpty {
            nick.trim().ifEmpty { if (uin > 0L) uin.toString() else "未登录账号" }
        }

    /** 显示名下方的次要说明。 */
    val subtitle: String
        get() = when {
            uin > 0L -> "QQ $uin"
            serverUrl.isNotBlank() -> serverUrl
            else -> "尚未配置 Bifröst"
        }
}

/** 全部账号与当前激活账号。 */
@Immutable
data class AccountRegistryState(
    val accounts: List<AccountProfile> = listOf(AccountProfile(id = LEGACY_ACCOUNT_ID)),
    val activeId: String = LEGACY_ACCOUNT_ID,
) {
    val active: AccountProfile
        get() = accounts.firstOrNull { it.id == activeId } ?: accounts.first()

    fun find(id: String): AccountProfile? = accounts.firstOrNull { it.id == id }

    fun withAdded(profile: AccountProfile, activate: Boolean = true): AccountRegistryState {
        if (!isValidAccountId(profile.id) || find(profile.id) != null) return this
        return copy(
            accounts = accounts + profile,
            activeId = if (activate) profile.id else activeId,
        )
    }

    /** 移除账号；当前激活账号与最后一个账号不可移除。 */
    fun withRemoved(id: String): AccountRegistryState {
        if (id == activeId || accounts.size <= 1 || find(id) == null) return this
        return copy(accounts = accounts.filterNot { it.id == id })
    }

    fun withActive(id: String): AccountRegistryState =
        if (find(id) == null) this else copy(activeId = id)

    fun withRenamed(id: String, label: String): AccountRegistryState =
        update(id) { it.copy(label = label.replace("\n", " ").trim().take(MAX_LABEL_LENGTH)) }

    fun withIdentity(id: String, uin: Long, nick: String): AccountRegistryState =
        update(id) { current ->
            val nextUin = if (uin > 0L) uin else current.uin
            val nextNick = nick.trim().ifEmpty { current.nick }
            if (nextUin == current.uin && nextNick == current.nick) current
            else current.copy(uin = nextUin, nick = nextNick)
        }

    fun withServerUrl(id: String, serverUrl: String): AccountRegistryState =
        update(id) { current ->
            val clean = serverUrl.trim()
            if (clean == current.serverUrl) current else current.copy(serverUrl = clean)
        }

    private fun update(id: String, transform: (AccountProfile) -> AccountProfile): AccountRegistryState {
        var changed = false
        val next = accounts.map { profile ->
            if (profile.id != id) return@map profile
            val updated = transform(profile)
            if (updated != profile) changed = true
            updated
        }
        return if (changed) copy(accounts = next) else this
    }

    companion object {
        const val MAX_LABEL_LENGTH = 32
    }
}

/** 账号注册表的 JSON 编解码与 ID 生成。 */
object AccountRegistryCodec {

    fun encode(state: AccountRegistryState): String {
        val arr = JSONArray()
        state.accounts.forEach { profile ->
            arr.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("label", profile.label)
                    .put("uin", profile.uin)
                    .put("nick", profile.nick)
                    .put("serverUrl", profile.serverUrl)
                    .put("createdAtMs", profile.createdAtMs),
            )
        }
        return JSONObject()
            .put("version", 1)
            .put("activeId", state.activeId)
            .put("accounts", arr)
            .toString()
    }

    /** 解析注册表；缺失、损坏或为空时回退为仅含旧账号的注册表。 */
    fun decode(raw: String?): AccountRegistryState {
        if (raw.isNullOrBlank()) return AccountRegistryState()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return AccountRegistryState()
        val arr = obj.optJSONArray("accounts")
        val seen = HashSet<String>()
        val accounts = ArrayList<AccountProfile>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id", "").trim()
                if (!isValidAccountId(id) || !seen.add(id)) continue
                accounts += AccountProfile(
                    id = id,
                    label = item.optString("label", "").take(AccountRegistryState.MAX_LABEL_LENGTH),
                    uin = item.optLong("uin", 0L).coerceAtLeast(0L),
                    nick = item.optString("nick", ""),
                    serverUrl = item.optString("serverUrl", ""),
                    createdAtMs = item.optLong("createdAtMs", 0L),
                )
            }
        }
        if (accounts.isEmpty()) {
            accounts += AccountProfile(id = LEGACY_ACCOUNT_ID)
        }
        val requestedActive = obj.optString("activeId", "")
        val activeId = accounts.firstOrNull { it.id == requestedActive }?.id ?: accounts.first().id
        return AccountRegistryState(accounts = accounts, activeId = activeId)
    }

    fun newAccountId(existing: Collection<String>): String {
        while (true) {
            val id = "a" + UUID.randomUUID().toString().replace("-", "").take(10)
            if (id !in existing) return id
        }
    }
}

/** 按账号独立保存的偏好键；其余键为全局（外观、窗口、系统集成）。 */
object AccountScopedPreferenceKeys {
    val KEYS: Set<String> = setOf(
        "bridge_server_url",
        "bridge_server_urls",
        "bridge_pinned_server_url",
        "bridge_private_key",
        "notification_mode",
        "notify_priority",
        "disable_at_all",
        "include_muted_in_unread",
        "remove_group_emotes",
        "notify_system_requests",
        "anti_recall_enabled",
        "global_chat_wallpaper",
        "room_chat_wallpapers",
        "played_voice_ids",
        "recent_reaction_keys",
        "bridge_sticker_sync",
        "bridge_draft_sync",
        "blocked_words",
        "custom_message_summary_enabled",
        "custom_message_summary",
        "cache_last_cleanup_ms",
    )

    fun isAccountScoped(key: String): Boolean = key in KEYS
}

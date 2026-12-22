// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import im.yunluo7.hikaria.model.BridgeSessionState

data class KeepAliveStatus(
    val shouldRunService: Boolean,
    val title: String,
    val subtitle: String,
    val showReconnectAction: Boolean = false,
)

object KeepAlivePolicy {

    fun resolveStatus(
        keepAliveEnabled: Boolean,
        hasValidConfig: Boolean,
        manuallyDisconnected: Boolean,
        sessionState: BridgeSessionState,
        isNetworkAvailable: Boolean = true,
        appName: String = "Hikaria",
    ): KeepAliveStatus {
        val resolvedAppName = appName.ifBlank { "Hikaria" }
        if (!keepAliveEnabled || !hasValidConfig || manuallyDisconnected || sessionState is BridgeSessionState.AuthFailed) {
            return KeepAliveStatus(
                shouldRunService = false,
                title = resolvedAppName,
                subtitle = if (sessionState is BridgeSessionState.AuthFailed) "鉴权失败" else "后台保活已停止",
                showReconnectAction = false,
            )
        }
        return when (sessionState) {
            is BridgeSessionState.Connected -> {
                val nick = sessionState.account.nick.ifBlank { sessionState.account.uin.toString() }
                val subtitle = when {
                    !isNetworkAvailable -> "网络已断开，等待恢复…"
                    sessionState.account.online -> "Bifröst 实时在线"
                    else -> "QQ 账号离线，等待恢复"
                }
                KeepAliveStatus(
                    shouldRunService = true,
                    title = "$resolvedAppName · $nick",
                    subtitle = subtitle,
                    showReconnectAction = !isNetworkAvailable,
                )
            }
            BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> KeepAliveStatus(
                shouldRunService = true,
                title = resolvedAppName,
                subtitle = if (isNetworkAvailable) "正在连接 Bifröst…" else "网络已断开，等待恢复…",
                showReconnectAction = false,
            )
            is BridgeSessionState.NeedSetup -> KeepAliveStatus(
                shouldRunService = true,
                title = resolvedAppName,
                subtitle = "待登录 QQ",
                showReconnectAction = false,
            )
            BridgeSessionState.Disconnected, is BridgeSessionState.Error -> KeepAliveStatus(
                shouldRunService = true,
                title = resolvedAppName,
                subtitle = if (isNetworkAvailable) "连接已断开，正在自动重连…" else "网络已断开，等待恢复…",
                showReconnectAction = true,
            )
            is BridgeSessionState.AuthFailed -> KeepAliveStatus(
                shouldRunService = false,
                title = resolvedAppName,
                subtitle = "鉴权失败",
                showReconnectAction = false,
            )
        }
    }
}

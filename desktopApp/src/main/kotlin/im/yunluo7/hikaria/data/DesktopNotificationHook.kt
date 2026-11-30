// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SystemRequest

interface DesktopNotificationHook {
    fun onIncomingMessage(
        room: Room?,
        message: Message,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        messageMention: MentionType,
        effectivePriority: Int?,
        effectiveNotifyMode: RoomNotifyMode?,
        isAppForeground: Boolean,
        selfName: String,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) = Unit

    fun onBridgeNotifyEvent(
        event: BridgeNotifyEvent,
        room: Room?,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        isAppForeground: Boolean,
        selfName: String,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) = Unit

    fun onRecalledMessage(messageId: String) = Unit
    fun onCancelRoomNotification(roomId: Long, accountId: String = LEGACY_ACCOUNT_ID) = Unit
    fun onSystemRequest(request: SystemRequest, prefs: AppPreferencesState) = Unit
    fun onServerAlert(title: String, message: String, prefs: AppPreferencesState) = Unit
    fun onEvictAvatar(avatarUrl: String) = Unit
}

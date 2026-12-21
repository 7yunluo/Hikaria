// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.screens.AndroidAvatarMenuAction
import im.yunluo7.hikaria.ui.screens.buildClampedFingerAnchorRectInRoot
import im.yunluo7.hikaria.ui.screens.canShowAndroidMessageReactions
import im.yunluo7.hikaria.ui.screens.computeAndroidMessageMenuPlacement
import im.yunluo7.hikaria.ui.screens.resolveAndroidAvatarMenuActions
import im.yunluo7.hikaria.ui.screens.resolvePressPositionInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAvatarMenuTest {

    @Test
    fun avatarMenuActionsForRegularMemberExcludeManagementItems() {
        val actions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )

        assertEquals(
            listOf(
                AndroidAvatarMenuAction.MENTION,
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.PRIVATE_CHAT,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
            ),
            actions,
        )
    }

    @Test
    fun avatarMenuActionsRespectAdminHierarchyAndMuteState() {
        val unmutedMemberActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.MENTION,
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.PRIVATE_CHAT,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
                AndroidAvatarMenuAction.MANAGE_MEMBER,
                AndroidAvatarMenuAction.MUTE_SUBMENU,
                AndroidAvatarMenuAction.KICK,
            ),
            unmutedMemberActions,
        )

        val mutedMemberActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = true,
        )
        assertTrue(AndroidAvatarMenuAction.MUTE_SUBMENU in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.UNMUTE in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.MANAGE_MEMBER in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.KICK in mutedMemberActions)

        val adminOnAdminActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 30003L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertFalse(AndroidAvatarMenuAction.MANAGE_MEMBER in adminOnAdminActions)
        assertFalse(AndroidAvatarMenuAction.MUTE_SUBMENU in adminOnAdminActions)
        assertFalse(AndroidAvatarMenuAction.KICK in adminOnAdminActions)

        val adminOnOwnerActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 40004L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertFalse(AndroidAvatarMenuAction.MANAGE_MEMBER in adminOnOwnerActions)
    }

    @Test
    fun avatarMenuActionsSupportOwnerTargetAndSelfAvatarInGroup() {
        val ownerOnAdmin = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertTrue(AndroidAvatarMenuAction.MANAGE_MEMBER in ownerOnAdmin)
        assertTrue(AndroidAvatarMenuAction.MUTE_SUBMENU in ownerOnAdmin)
        assertTrue(AndroidAvatarMenuAction.KICK in ownerOnAdmin)

        val ownerOnSelf = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = true,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 10001L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
                AndroidAvatarMenuAction.MANAGE_MEMBER,
            ),
            ownerOnSelf,
        )
    }

    @Test
    fun avatarMenuActionsForPrivateChatAndBlockedStates() {
        val privateActions = resolveAndroidAvatarMenuActions(
            isGroup = false,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.COPY_UIN,
            ),
            privateActions,
        )

        assertTrue(
            resolveAndroidAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = true,
                multiSelectMode = false,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
        assertTrue(
            resolveAndroidAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = false,
                multiSelectMode = true,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
    }

    @Test
    fun canShowAndroidMessageReactionsRequiresGroupSupportedAndSentNormalMessage() {
        val baseMsg = Message(
            id = "m-react",
            roomId = -1101652058L,
            senderId = 10001L,
            username = "Alice",
            content = "hi",
            timestamp = "15:40",
            time = 1000L,
            sendStatus = SendStatus.SENT,
        )

        assertTrue(canShowAndroidMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = false, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = false))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(deleted = true), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(system = true), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.SENDING), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.FAILED), canSetMessageReaction = true))
    }

    @Test
    fun resolvePressPositionInRootUsesFingerPointWithinToleranceAndFallsBackToCenter() {
        val bounds = Rect(left = 100f, top = 400f, right = 500f, bottom = 600f)

        val inside = Offset(240f, 480f)
        assertEquals(inside, resolvePressPositionInRoot(inside, bounds, tolerancePx = 64f))

        val withinTolerance = Offset(550f, 500f)
        assertEquals(withinTolerance, resolvePressPositionInRoot(withinTolerance, bounds, tolerancePx = 64f))

        assertEquals(bounds.center, resolvePressPositionInRoot(null, bounds))
        assertEquals(bounds.center, resolvePressPositionInRoot(Offset.Unspecified, bounds))
        assertEquals(bounds.center, resolvePressPositionInRoot(Offset(Float.NaN, 500f), bounds))
        assertEquals(bounds.center, resolvePressPositionInRoot(Offset(900f, 500f), bounds, tolerancePx = 64f))
        assertEquals(bounds.center, resolvePressPositionInRoot(Offset.Zero, bounds, tolerancePx = 64f))

        val emptyBoundsPress = Offset(120f, 340f)
        assertEquals(emptyBoundsPress, resolvePressPositionInRoot(emptyBoundsPress, Rect.Zero))
    }

    @Test
    fun computeAndroidMessageMenuPlacementAnchorsAroundFingerInAllCases() {
        // 1. Middle press with reaction bar: reaction above finger, menu below finger
        val middle = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 2200,
            pressX = 520,
            pressY = 1000,
            reactionW = 300,
            reactionH = 80,
            menuW = 400,
            menuH = 600,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertTrue(middle.reactionAbove)
        assertFalse(middle.menuAbove)
        assertEquals(1000 - 16 - 80, middle.reactionY)
        assertEquals(1000 + 16, middle.menuY)
        assertEquals(520 - 200, middle.menuX)
        assertEquals(520 - 150, middle.reactionX)
        assertTrue(520 in middle.menuX..(middle.menuX + 400))
        assertEquals(0.5f, middle.menuPivotX, 0.01f)
        assertEquals(0.5f, middle.reactionPivotX, 0.01f)

        // 2. Bottom press with reaction bar: menu above finger, reaction stacked above menu
        val bottom = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 2200,
            pressX = 900,
            pressY = 2050,
            reactionW = 300,
            reactionH = 80,
            menuW = 400,
            menuH = 600,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertTrue(bottom.menuAbove)
        assertTrue(bottom.reactionAbove)
        assertEquals(2050 - 16 - 600, bottom.menuY)
        assertEquals(bottom.menuY - 16 - 80, bottom.reactionY)
        assertTrue(bottom.reactionY + 80 + 16 <= bottom.menuY)
        assertEquals(1080 - 400 - 24, bottom.menuX)
        assertEquals(((900 - bottom.menuX).toFloat() / 400f).coerceIn(0.06f, 0.94f), bottom.menuPivotX, 0.01f)

        // 3. Top press with reaction bar: reaction below finger, menu stacked below reaction
        val top = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 2200,
            pressX = 80,
            pressY = 60,
            reactionW = 300,
            reactionH = 80,
            menuW = 400,
            menuH = 600,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertFalse(top.reactionAbove)
        assertFalse(top.menuAbove)
        assertEquals(60 + 16, top.reactionY)
        assertEquals(top.reactionY + 80 + 16, top.menuY)
        assertEquals(24, top.menuX)
        assertEquals(((80 - top.menuX).toFloat() / 400f).coerceIn(0.06f, 0.94f), top.menuPivotX, 0.01f)

        // 4. Tight viewport fallback: reaction never overlaps menu
        val tight = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 760,
            pressX = 500,
            pressY = 400,
            reactionW = 300,
            reactionH = 80,
            menuW = 400,
            menuH = 600,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertTrue(tight.reactionY + 80 + 16 <= tight.menuY)
        assertTrue(tight.reactionY >= 20)
        assertTrue(tight.menuY + 600 <= 740)

        // 5. No reaction bar (AvatarContextMenu path)
        val noReactionBelow = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 2200,
            pressX = 120,
            pressY = 500,
            reactionW = 0,
            reactionH = 0,
            menuW = 420,
            menuH = 500,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertFalse(noReactionBelow.menuAbove)
        assertEquals(516, noReactionBelow.menuY)
        assertEquals(24, noReactionBelow.menuX)
        assertEquals(((120 - 24).toFloat() / 420f), noReactionBelow.menuPivotX, 0.01f)

        val noReactionAbove = computeAndroidMessageMenuPlacement(
            overlayWidth = 1080,
            overlayHeight = 2200,
            pressX = 1000,
            pressY = 2000,
            reactionW = 0,
            reactionH = 0,
            menuW = 420,
            menuH = 500,
            sidePadPx = 24,
            marginPx = 20,
            gapPx = 16,
        )
        assertTrue(noReactionAbove.menuAbove)
        assertEquals(2000 - 16 - 500, noReactionAbove.menuY)
        assertEquals(1080 - 420 - 24, noReactionAbove.menuX)
        assertEquals(((1000 - noReactionAbove.menuX).toFloat() / 420f).coerceIn(0.06f, 0.94f), noReactionAbove.menuPivotX, 0.01f)
    }

    @Test
    fun buildClampedFingerAnchorRectInRootCentersAdjacentAndClampsStacked() {
        val adjacent = buildClampedFingerAnchorRectInRoot(
            originLeft = 10f,
            originTop = 50f,
            pressX = 300,
            pressY = 800,
            panelY = 816,
            panelH = 400,
            radiusPx = 20f,
            maxVerticalOffsetPx = 30f,
        )
        assertEquals(Offset(310f, 850f), adjacent.center)
        assertEquals(40f, adjacent.width, 0.01f)
        assertEquals(40f, adjacent.height, 0.01f)

        val stackedFarAbove = buildClampedFingerAnchorRectInRoot(
            originLeft = 10f,
            originTop = 50f,
            pressX = 300,
            pressY = 1200,
            panelY = 200,
            panelH = 80,
            radiusPx = 20f,
            maxVerticalOffsetPx = 30f,
        )
        assertEquals(Offset(310f, 50f + 200f + 80f + 30f), stackedFarAbove.center)

        val stackedFarBelow = buildClampedFingerAnchorRectInRoot(
            originLeft = 10f,
            originTop = 50f,
            pressX = 300,
            pressY = 100,
            panelY = 900,
            panelH = 300,
            radiusPx = 20f,
            maxVerticalOffsetPx = 30f,
        )
        assertEquals(Offset(310f, 50f + 900f - 30f), stackedFarBelow.center)
    }
}

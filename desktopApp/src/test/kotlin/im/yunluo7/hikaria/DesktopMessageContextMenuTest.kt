// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.chat.DesktopAvatarMenuAction
import im.yunluo7.hikaria.ui.chat.DesktopGenericFileMenuAction
import im.yunluo7.hikaria.ui.chat.DesktopMessageMenuHitBounds
import im.yunluo7.hikaria.ui.chat.DesktopMessageMenuMode
import im.yunluo7.hikaria.ui.chat.DesktopPendingMessageMenuAction
import im.yunluo7.hikaria.ui.chat.computeDesktopReactionUsersMenuPlacement
import im.yunluo7.hikaria.ui.chat.canCopyFileDownloadLink
import im.yunluo7.hikaria.ui.chat.canDoubleClickReplyMessage
import im.yunluo7.hikaria.ui.chat.canMentionMessageSender
import im.yunluo7.hikaria.ui.chat.canShowDesktopMessageReactions
import im.yunluo7.hikaria.ui.chat.computeBubbleStretchedWidth
import im.yunluo7.hikaria.ui.chat.computeDesktopExpandedReactionBounds
import im.yunluo7.hikaria.ui.chat.computeDesktopMenuPlacement
import im.yunluo7.hikaria.ui.chat.extractSelectedText
import im.yunluo7.hikaria.ui.chat.isEntireSelectableTextSelected
import im.yunluo7.hikaria.ui.chat.isGenericFileAttachment
import im.yunluo7.hikaria.ui.chat.isPointerInSelectableText
import im.yunluo7.hikaria.ui.chat.isRedundantFileCopyText
import im.yunluo7.hikaria.ui.chat.resolveDesktopAvatarMenuActions
import im.yunluo7.hikaria.ui.chat.resolveDesktopGenericFileMenuActions
import im.yunluo7.hikaria.ui.chat.resolveDesktopMessageMenuMode
import im.yunluo7.hikaria.ui.chat.resolveDesktopPendingMessageMenuActions
import im.yunluo7.hikaria.ui.chat.resolveMentionTargetFromMessage
import im.yunluo7.hikaria.ui.chat.resolveTargetGenericFile
import im.yunluo7.hikaria.ui.chat.shouldDismissMenuOnBackdropPress
import im.yunluo7.hikaria.ui.components.buildGroupMuteMenuItems
import im.yunluo7.hikaria.ui.menu.MessageMenuPlacementRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopMessageContextMenuTest {

    @Test
    fun reactionAppearsAboveBubbleAndMenuAvoidsBubbleBelowFromCursorX() {
        val placement = computeDesktopMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 800,
            bubbleLeft = 100,
            bubbleTop = 260,
            bubbleRight = 360,
            bubbleBottom = 316,
            cursorX = 240,
            cursorY = 292,
            reactionW = 280,
            reactionH = 44,
            menuW = 204,
            menuH = 260,
            isSelf = false,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
        )

        // Reaction bar is above the bubble, left-aligned for incoming messages
        assertEquals(100, placement.reactionX)
        assertEquals(260 - 8 - 44, placement.reactionY)
        assertTrue(placement.reactionAbove)

        // Menu opens below the bubble aligned horizontally to cursorX — zero bubble overlap
        assertEquals(MessageMenuPlacementRegion.BELOW, placement.menuRegion)
        assertEquals(240, placement.menuX)
        assertEquals(316 + 8, placement.menuY)
        assertFalse(placement.menuAbove)
        assertTrue(placement.pushAbovePx > 0)
        assertTrue(placement.pushBelowPx > 0)
    }

    @Test
    fun selfBubbleNearBottomOpensSideMenuLeftOfBubbleWithoutOverlappingReaction() {
        val placement = computeDesktopMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 800,
            bubbleLeft = 650,
            bubbleTop = 640,
            bubbleRight = 920,
            bubbleBottom = 710,
            cursorX = 820,
            cursorY = 675,
            reactionW = 280,
            reactionH = 44,
            menuW = 204,
            menuH = 260,
            isSelf = true,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
        )

        assertEquals(MessageMenuPlacementRegion.LEFT, placement.menuRegion)
        assertEquals(640 - 8 - 44, placement.reactionY)
        assertEquals(650 - 8 - 204, placement.menuX)
        assertTrue(placement.menuAbove)
        // Menu stays cleanly left of bubble with zero overlap
        assertTrue(placement.menuX + 204 <= 650 - 8)
        // Reaction bar automatically shifts clear of the left-side menu while staying within safe bounds
        assertTrue(placement.reactionX >= placement.menuX + 204 + 8)
        assertTrue(placement.reactionX + 280 <= 1000 - 10)
    }

    @Test
    fun preventsOverlapWhenBubbleIsNearTopEdgeByNudgingBubbleDown() {
        val placement = computeDesktopMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 800,
            bubbleLeft = 120,
            bubbleTop = 24,
            bubbleRight = 400,
            bubbleBottom = 80,
            cursorX = 200,
            cursorY = 52,
            reactionW = 280,
            reactionH = 44,
            menuW = 204,
            menuH = 220,
            isSelf = false,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
        )

        assertTrue(placement.focusShiftY > 0)
        assertTrue(placement.reactionY >= 8)
        val effTop = 24 + placement.focusShiftY
        val effBottom = 80 + placement.focusShiftY
        assertTrue(placement.reactionY + 44 <= effTop - 8)
        assertTrue(placement.menuY >= effBottom + 8)
    }

    @Test
    fun selectedTextModePlacesMenuDirectlyAtCursorWithoutFocusPush() {
        val placement = computeDesktopMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 800,
            bubbleLeft = 120,
            bubbleTop = 200,
            bubbleRight = 320,
            bubbleBottom = 260,
            cursorX = 260,
            cursorY = 230,
            reactionW = 0,
            reactionH = 0,
            menuW = 204,
            menuH = 110,
            isSelf = false,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
            avoidBubble = false,
            enableFocusShift = false,
        )

        assertEquals(260, placement.menuX)
        assertEquals(230, placement.menuY)
        assertEquals(0, placement.focusShiftY)
        assertEquals(0, placement.pushAbovePx)
        assertEquals(0, placement.pushBelowPx)
    }

    @Test
    fun backdropPressDismissesOnlyWhenAnchorPresentAndPressUnconsumed() {
        assertTrue(shouldDismissMenuOnBackdropPress(hasAnchor = true, hasUnconsumedChange = true))
        assertFalse(shouldDismissMenuOnBackdropPress(hasAnchor = true, hasUnconsumedChange = false))
        assertFalse(shouldDismissMenuOnBackdropPress(hasAnchor = false, hasUnconsumedChange = true))
        assertFalse(shouldDismissMenuOnBackdropPress(hasAnchor = false, hasUnconsumedChange = false))
    }

    @Test
    fun expandedReactionPanelAlignsToBubbleSideAndClampsInsideSafeBounds() {
        val selfBounds = computeDesktopExpandedReactionBounds(
            overlayWidth = 1000,
            overlayHeight = 800,
            anchorReactionX = 640,
            anchorReactionY = 580,
            anchorReactionW = 280,
            anchorReactionH = 44,
            expandedW = 340,
            expandedH = 316,
            isSelf = true,
            sidePadPx = 10,
            marginPx = 8,
        )
        // Right edge aligns with anchorReactionX + anchorReactionW = 920 -> x = 580
        assertEquals(580, selfBounds.x)
        // Would overflow bottom (580 + 316 > 792), so flips upward to end at anchor bottom (624 - 316 = 308)
        assertEquals(308, selfBounds.y)
        assertEquals(340, selfBounds.width)
        assertEquals(316, selfBounds.height)

        val narrowBounds = computeDesktopExpandedReactionBounds(
            overlayWidth = 300,
            overlayHeight = 220,
            anchorReactionX = 2,
            anchorReactionY = 2,
            anchorReactionW = 260,
            anchorReactionH = 44,
            expandedW = 340,
            expandedH = 316,
            isSelf = false,
            sidePadPx = 10,
            marginPx = 8,
        )
        assertEquals(10, narrowBounds.x)
        assertEquals(8, narrowBounds.y)
        assertEquals(280, narrowBounds.width)
        assertEquals(204, narrowBounds.height)
    }

    @Test
    fun canMentionMessageSenderOnlyAllowsNonSelfNonSystemNonAnonymousGroupMessages() {
        val baseMsg = Message(
            id = "m1",
            roomId = -10001L,
            senderId = 123456L,
            username = "Alice",
            content = "hello",
            timestamp = "12:00",
            time = 1000L,
        )

        assertTrue(canMentionMessageSender(isGroup = true, message = baseMsg))
        assertTrue(canMentionMessageSender(isGroup = true, message = baseMsg.copy(deleted = true)))
        assertFalse(canMentionMessageSender(isGroup = false, message = baseMsg))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(isSelf = true)))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(system = true)))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(senderId = 0L)))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(senderId = -1L)))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(title = "匿名")))
        assertFalse(canMentionMessageSender(isGroup = true, message = baseMsg.copy(title = " 匿名 ")))
    }

    @Test
    fun resolveMentionTargetFromMessagePrefersGroupCardThenUsernameThenSenderId() {
        val msg = Message(
            id = "m2",
            roomId = -10001L,
            senderId = 987654L,
            username = "  RawNick  ",
            content = "hi",
            timestamp = "12:01",
            time = 1001L,
        )
        val groupMember = GroupMember(
            userId = 987654L,
            nickname = "RawNick",
            card = "GroupCardName",
        )

        val fromMemberMap = resolveMentionTargetFromMessage(msg, mapOf(987654L to groupMember))
        assertEquals(987654L, fromMemberMap.userId)
        assertEquals("GroupCardName", fromMemberMap.displayName)

        val fallbackUsername = resolveMentionTargetFromMessage(msg, emptyMap())
        assertEquals(987654L, fallbackUsername.userId)
        assertEquals("RawNick", fallbackUsername.displayName)

        val fallbackSenderId = resolveMentionTargetFromMessage(msg.copy(username = "   "), emptyMap())
        assertEquals(987654L, fallbackSenderId.userId)
        assertEquals("987654", fallbackSenderId.displayName)
    }

    @Test
    fun avatarMenuActionsForRegularMemberExcludeManagementItems() {
        val actions = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )

        assertEquals(
            listOf(
                DesktopAvatarMenuAction.VIEW_PROFILE,
                DesktopAvatarMenuAction.MENTION,
                DesktopAvatarMenuAction.PRIVATE_CHAT,
                DesktopAvatarMenuAction.POKE,
                DesktopAvatarMenuAction.FILTER_BY_SENDER,
                DesktopAvatarMenuAction.COPY_UIN,
            ),
            actions,
        )
    }

    @Test
    fun avatarMenuActionsRespectAdminHierarchyAndMuteState() {
        val unmutedMemberActions = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                DesktopAvatarMenuAction.VIEW_PROFILE,
                DesktopAvatarMenuAction.MENTION,
                DesktopAvatarMenuAction.PRIVATE_CHAT,
                DesktopAvatarMenuAction.POKE,
                DesktopAvatarMenuAction.FILTER_BY_SENDER,
                DesktopAvatarMenuAction.COPY_UIN,
                DesktopAvatarMenuAction.MANAGE_MEMBER,
                DesktopAvatarMenuAction.MUTE_SUBMENU,
                DesktopAvatarMenuAction.KICK,
            ),
            unmutedMemberActions,
        )

        val mutedMemberActions = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = true,
        )
        assertTrue(DesktopAvatarMenuAction.MUTE_SUBMENU in mutedMemberActions)
        assertTrue(DesktopAvatarMenuAction.UNMUTE in mutedMemberActions)
        assertTrue(DesktopAvatarMenuAction.MANAGE_MEMBER in mutedMemberActions)
        assertTrue(DesktopAvatarMenuAction.KICK in mutedMemberActions)

        val adminOnAdminActions = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 30003L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertFalse(DesktopAvatarMenuAction.MANAGE_MEMBER in adminOnAdminActions)
        assertFalse(DesktopAvatarMenuAction.MUTE_SUBMENU in adminOnAdminActions)
        assertFalse(DesktopAvatarMenuAction.KICK in adminOnAdminActions)

        val adminOnOwnerActions = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 40004L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertFalse(DesktopAvatarMenuAction.MANAGE_MEMBER in adminOnOwnerActions)
    }

    @Test
    fun avatarMenuActionsSupportOwnerTargetAndSelfAvatarInGroup() {
        val ownerOnAdmin = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertTrue(DesktopAvatarMenuAction.MANAGE_MEMBER in ownerOnAdmin)
        assertTrue(DesktopAvatarMenuAction.MUTE_SUBMENU in ownerOnAdmin)
        assertTrue(DesktopAvatarMenuAction.KICK in ownerOnAdmin)

        val ownerOnSelf = resolveDesktopAvatarMenuActions(
            isGroup = true,
            isSelf = true,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 10001L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                DesktopAvatarMenuAction.VIEW_PROFILE,
                DesktopAvatarMenuAction.POKE,
                DesktopAvatarMenuAction.FILTER_BY_SENDER,
                DesktopAvatarMenuAction.COPY_UIN,
                DesktopAvatarMenuAction.MANAGE_MEMBER,
            ),
            ownerOnSelf,
        )
    }

    @Test
    fun avatarMenuActionsForPrivateChatAndBlockedStates() {
        val privateActions = resolveDesktopAvatarMenuActions(
            isGroup = false,
            isSelf = false,
            isAnonymous = false,
            selectionMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                DesktopAvatarMenuAction.VIEW_PROFILE,
                DesktopAvatarMenuAction.POKE,
                DesktopAvatarMenuAction.COPY_UIN,
            ),
            privateActions,
        )

        assertTrue(
            resolveDesktopAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = true,
                selectionMode = false,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
        assertTrue(
            resolveDesktopAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = false,
                selectionMode = true,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
    }

    @Test
    fun buildGroupMuteMenuItemsExposesPresetsCustomDurationAndUnmute() {
        val recorded = mutableListOf<String>()

        val unmutedTopItems = buildGroupMuteMenuItems(
            isMuted = false,
            dividerBefore = true,
            onMuteDuration = { sec -> recorded += "mute:$sec" },
            onCustomMute = { recorded += "custom" },
            onUnmute = { recorded += "unmute" },
        )
        assertEquals(listOf("禁言…"), unmutedTopItems.map { it.label })
        assertTrue(unmutedTopItems.first().dividerBefore)

        val children = unmutedTopItems.first().children
        val expectedLabels = GroupManagementPolicy.MUTE_PRESETS.map { it.label } +
            listOf("自定义禁言时长…", "解除禁言")
        assertEquals(expectedLabels, children.map { it.label })

        children[1].onClick()
        children[children.size - 2].onClick()
        children[children.size - 1].onClick()
        assertEquals(
            listOf(
                "mute:${GroupManagementPolicy.MUTE_PRESETS[1].durationSec}",
                "custom",
                "unmute",
            ),
            recorded,
        )

        val mutedTopItems = buildGroupMuteMenuItems(
            isMuted = true,
            dividerBefore = false,
            onMuteDuration = { sec -> recorded += "mute:$sec" },
            onCustomMute = { recorded += "custom" },
            onUnmute = { recorded += "unmute" },
        )
        assertEquals(listOf("禁言…", "解除禁言"), mutedTopItems.map { it.label })
        assertEquals(expectedLabels, mutedTopItems.first().children.map { it.label })
    }

    @Test
    fun canShowDesktopMessageReactionsRequiresGroupSupportedAndSentNormalMessage() {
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

        assertTrue(canShowDesktopMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowDesktopMessageReactions(isGroup = false, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowDesktopMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = false))
        assertFalse(canShowDesktopMessageReactions(isGroup = true, message = baseMsg.copy(deleted = true), canSetMessageReaction = true))
        assertFalse(canShowDesktopMessageReactions(isGroup = true, message = baseMsg.copy(system = true), canSetMessageReaction = true))
        assertFalse(canShowDesktopMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.SENDING), canSetMessageReaction = true))
        assertFalse(canShowDesktopMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.FAILED), canSetMessageReaction = true))
    }

    @Test
    fun computeBubbleStretchedWidthFollowsWiderContentAndClampsToBounds() {
        assertEquals(220, computeBubbleStretchedWidth(baseWidth = 220, replyNaturalWidth = 96, minWidth = 0, maxWidth = 280))
        assertEquals(180, computeBubbleStretchedWidth(baseWidth = 110, replyNaturalWidth = 180, minWidth = 0, maxWidth = 280))
        assertEquals(280, computeBubbleStretchedWidth(baseWidth = 140, replyNaturalWidth = 420, minWidth = 0, maxWidth = 280))
        assertEquals(240, computeBubbleStretchedWidth(baseWidth = 120, replyNaturalWidth = 90, minWidth = 240, maxWidth = 280))
    }

    @Test
    fun selectedTextContextMenuHelpersDistinguishPartialFullAndHitBounds() {
        assertEquals(null, extractSelectedText(emptyList()))
        assertEquals(null, extractSelectedText(listOf("")))
        assertEquals("hello", extractSelectedText(listOf("hello")))
        assertEquals("line1\nline2", extractSelectedText(listOf("line1", "line2")))

        assertEquals(DesktopMessageMenuMode.MESSAGE, resolveDesktopMessageMenuMode(null))
        assertEquals(DesktopMessageMenuMode.MESSAGE, resolveDesktopMessageMenuMode(""))
        assertEquals(DesktopMessageMenuMode.SELECTED_TEXT, resolveDesktopMessageMenuMode("hello"))

        assertFalse(isEntireSelectableTextSelected("hel", listOf("hello world")))
        assertTrue(isEntireSelectableTextSelected("hello world", listOf("hello world")))
        assertTrue(isEntireSelectableTextSelected("a\nb", listOf("a", "b")))
        assertFalse(isEntireSelectableTextSelected("a", listOf("a", "b")))

        val textBounds = Rect(100f, 200f, 240f, 240f)
        val bubbleBounds = Rect(80f, 160f, 260f, 250f)
        assertTrue(isPointerInSelectableText(Offset(150f, 220f), textBounds, bubbleBounds, tolerancePx = 8f))
        assertTrue(isPointerInSelectableText(Offset(95f, 195f), textBounds, bubbleBounds, tolerancePx = 8f))
        assertFalse(isPointerInSelectableText(Offset(150f, 170f), textBounds, bubbleBounds, tolerancePx = 8f))
        assertTrue(isPointerInSelectableText(Offset(150f, 170f), null, bubbleBounds, tolerancePx = 8f))
    }

    @Test
    fun genericFileMenuHelpersCoverDetectionActionsAndRedundantCopySuppression() {
        val docFile = MessageFile(
            type = "application/pdf",
            url = "https://example.com/spec.pdf",
            name = "spec.pdf",
            fid = "fid-1",
        )
        val imgFile = MessageFile(type = "image/png", url = "https://example.com/a.png")
        val vidFile = MessageFile(type = "video/mp4", url = "https://example.com/v.mp4")
        val audioFile = MessageFile(type = "audio/ogg", url = "https://example.com/a.ogg")

        assertTrue(docFile.isGenericFileAttachment())
        assertFalse(imgFile.isGenericFileAttachment())
        assertFalse(vidFile.isGenericFileAttachment())
        assertFalse(audioFile.isGenericFileAttachment())

        val fileMsg = Message(
            id = "m-file",
            roomId = -10001L,
            senderId = 10001L,
            username = "Alice",
            content = "[File] spec.pdf",
            timestamp = "12:10",
            time = 2000L,
            files = listOf(imgFile, docFile),
        )
        assertEquals(docFile, resolveTargetGenericFile(fileMsg, hitAttachmentFile = null))
        assertEquals(docFile, resolveTargetGenericFile(fileMsg, hitAttachmentFile = docFile))
        assertEquals(null, resolveTargetGenericFile(fileMsg.copy(deleted = true), hitAttachmentFile = docFile))

        assertEquals(
            listOf(
                DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD,
                DesktopGenericFileMenuAction.SAVE_AS,
                DesktopGenericFileMenuAction.COPY_FILE_NAME,
                DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK,
            ),
            resolveDesktopGenericFileMenuActions(fileMsg, docFile, isCached = false),
        )
        assertEquals(
            listOf(
                DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD,
                DesktopGenericFileMenuAction.SAVE_AS,
                DesktopGenericFileMenuAction.REVEAL_IN_FOLDER,
                DesktopGenericFileMenuAction.COPY_FILE_NAME,
                DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK,
            ),
            resolveDesktopGenericFileMenuActions(fileMsg, docFile, isCached = true),
        )

        val namelessNoLinkFile = MessageFile(type = "application/octet-stream", url = "", name = null, fid = null)
        val pendingFileMsg = fileMsg.copy(id = "pending-1", files = listOf(namelessNoLinkFile))
        assertFalse(canCopyFileDownloadLink(pendingFileMsg, namelessNoLinkFile))
        assertEquals(
            listOf(
                DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD,
                DesktopGenericFileMenuAction.SAVE_AS,
            ),
            resolveDesktopGenericFileMenuActions(pendingFileMsg, namelessNoLinkFile, isCached = false),
        )

        assertTrue(isRedundantFileCopyText("[文件]", docFile))
        assertTrue(isRedundantFileCopyText("[File]", docFile))
        assertTrue(isRedundantFileCopyText("spec.pdf", docFile))
        assertTrue(isRedundantFileCopyText("[文件] spec.pdf", docFile))
        assertTrue(isRedundantFileCopyText("[File] spec.pdf", docFile))
        assertFalse(isRedundantFileCopyText("请查收附件", docFile))
    }

    @Test
    fun pendingMessageMenuActionsCoverSendingCancelAndFailedRetryDelete() {
        val basePending = Message(
            id = "pending-abc-1001",
            roomId = -10001L,
            senderId = 10001L,
            username = "我",
            content = "",
            timestamp = "12:15",
            time = 3000L,
            isSelf = true,
            files = listOf(MessageFile(type = "video/mp4", name = "clip.mp4")),
            sendStatus = SendStatus.SENDING,
        )

        assertEquals(
            listOf(DesktopPendingMessageMenuAction.CANCEL_SENDING),
            resolveDesktopPendingMessageMenuActions(basePending),
        )
        assertEquals(
            listOf(
                DesktopPendingMessageMenuAction.RETRY_FAILED,
                DesktopPendingMessageMenuAction.DELETE_FAILED,
            ),
            resolveDesktopPendingMessageMenuActions(basePending.copy(sendStatus = SendStatus.FAILED)),
        )
        assertEquals(
            emptyList<DesktopPendingMessageMenuAction>(),
            resolveDesktopPendingMessageMenuActions(basePending.copy(sendStatus = SendStatus.SENT)),
        )
        assertEquals(
            emptyList<DesktopPendingMessageMenuAction>(),
            resolveDesktopPendingMessageMenuActions(basePending.copy(id = "srv-msg-1")),
        )
        assertEquals(
            emptyList<DesktopPendingMessageMenuAction>(),
            resolveDesktopPendingMessageMenuActions(basePending, readOnlyMode = true),
        )
    }

    @Test
    fun hitBoundsTracksAndClearsReactionUsersRect() {
        val bounds = DesktopMessageMenuHitBounds()
        bounds.reactionUsersRect = Rect(100f, 200f, 300f, 400f)
        assertTrue(bounds.contains(Offset(150f, 250f)))
        assertFalse(bounds.contains(Offset(50f, 50f)))
        bounds.clear()
        assertFalse(bounds.contains(Offset(150f, 250f)))
    }

    @Test
    fun computeDesktopReactionUsersMenuPlacementFlipsUpNearBottomAndClampsInsideOverlay() {
        val normal = computeDesktopReactionUsersMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 700,
            pointerX = 200,
            pointerY = 120,
            menuW = 236,
            menuH = 220,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
        )
        assertFalse(normal.menuAbove)
        assertTrue(normal.menuX in 10..(1000 - 10 - 236))
        assertTrue(normal.menuY >= 8)

        val nearBottom = computeDesktopReactionUsersMenuPlacement(
            overlayWidth = 1000,
            overlayHeight = 700,
            pointerX = 950,
            pointerY = 660,
            menuW = 236,
            menuH = 220,
            sidePadPx = 10,
            marginPx = 8,
            gapPx = 8,
        )
        assertTrue(nearBottom.menuAbove)
        assertTrue(nearBottom.menuX <= 1000 - 10 - 236)
        assertTrue(nearBottom.menuY >= 8)
        assertTrue(nearBottom.menuY + 220 <= 700 - 8)
    }

    @Test
    fun aiAssistantRoomSuppressesReactionsDoubleClickReplyAndQqAvatarActions() {
        val aiMsg = Message(
            id = "ai_a_1",
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            senderId = AiAssistantIds.PRIMARY_ROOM_ID,
            username = "Hikaria 助手",
            content = "你好",
            timestamp = "12:00",
            time = 1000L,
            isSelf = false,
            isMarkdown = true,
        )

        assertFalse(
            canShowDesktopMessageReactions(
                isGroup = true,
                message = aiMsg,
                canSetMessageReaction = true,
                isAiAssistantRoom = true,
            ),
        )
        assertFalse(canDoubleClickReplyMessage(selectionMode = false, message = aiMsg))
        assertFalse(
            canDoubleClickReplyMessage(
                selectionMode = false,
                message = aiMsg.copy(roomId = 12345L),
                isAiAssistantRoom = true,
            ),
        )
        assertEquals(
            listOf(DesktopAvatarMenuAction.VIEW_PROFILE),
            resolveDesktopAvatarMenuActions(
                isGroup = false,
                isSelf = false,
                isAnonymous = false,
                selectionMode = false,
                avatarId = AiAssistantIds.PRIMARY_ROOM_ID,
                selfUin = 10001L,
                selfRole = GroupRoleRank.MEMBER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
                isAiAssistantRoom = true,
            ),
        )
        assertEquals(
            listOf(DesktopAvatarMenuAction.VIEW_PROFILE, DesktopAvatarMenuAction.COPY_UIN),
            resolveDesktopAvatarMenuActions(
                isGroup = false,
                isSelf = true,
                isAnonymous = false,
                selectionMode = false,
                avatarId = 10001L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.MEMBER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
                isAiAssistantRoom = true,
            ),
        )
    }
}

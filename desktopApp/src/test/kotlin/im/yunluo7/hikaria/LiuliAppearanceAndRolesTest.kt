// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.Color
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopNotificationPolicy
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.ui.chat.MessageVisualMode
import im.yunluo7.hikaria.ui.chat.classifyMessageVisualMode
import im.yunluo7.hikaria.ui.chat.shouldRenderAsRecalledBubble
import im.yunluo7.hikaria.ui.theme.AccentSlotChoice
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.OtherBubbleChoice
import im.yunluo7.hikaria.ui.theme.SelfBubbleChoice
import im.yunluo7.hikaria.ui.theme.SenderNameColorMode
import im.yunluo7.hikaria.ui.theme.WallpaperSeedExtractor
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import im.yunluo7.hikaria.ui.theme.resolveLiuliPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LiuliAppearanceAndRolesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun tonalSpotGeneratesDistinctTertiaryPaletteInLightAndDark() {
        val seed = 0xFF1D9BF0.toInt()
        val light = MaterialSchemes.tonalSpot(seed, dark = false)
        val dark = MaterialSchemes.tonalSpot(seed, dark = true)

        assertNotEquals(light.primary, light.tertiary)
        assertNotEquals(light.secondary, light.tertiary)
        assertNotEquals(light.primaryContainer, light.tertiaryContainer)

        assertNotEquals(dark.primary, dark.tertiary)
        assertNotEquals(dark.secondary, dark.tertiary)
        assertNotEquals(dark.primaryContainer, dark.tertiaryContainer)
        assertNotEquals(light.tertiary, dark.tertiary)
    }

    @Test
    fun resolveLiuliPaletteHonorsAllColorRolesAndWallpaperStates() {
        val seed = 0xFF26A69A.toInt()
        val light = MaterialSchemes.tonalSpot(seed, dark = false)
        val dark = MaterialSchemes.tonalSpot(seed, dark = true)
        val glass = LiuliGlassSettings()

        val paletteDefault = resolveLiuliPalette(
            scheme = light,
            oppositeScheme = dark,
            roles = LiuliColorRoles(),
            glass = glass,
            isDark = false,
            hasWallpaper = false,
        )
        assertEquals(Color(light.primaryContainer), paletteDefault.selfBubble)
        assertEquals(Color(light.primaryContainer), paletteDefault.selectedContainer)
        assertEquals(Color(light.primary), paletteDefault.brand)
        assertFalse(paletteDefault.hasWallpaper)
        assertTrue(paletteDefault.hoverOverlay.alpha > 0f)

        val paletteCustomRoles = resolveLiuliPalette(
            scheme = dark,
            oppositeScheme = light,
            roles = LiuliColorRoles(
                accent = AccentSlotChoice.TERTIARY,
                selected = AccentSlotChoice.SECONDARY,
                selfBubble = SelfBubbleChoice.INVERSE,
                otherBubble = OtherBubbleChoice.TERTIARY,
            ),
            glass = glass,
            isDark = true,
            hasWallpaper = true,
        )
        assertEquals(Color(dark.tertiary), paletteCustomRoles.brand)
        assertEquals(Color(dark.secondaryContainer), paletteCustomRoles.selectedContainer)
        assertEquals(Color(light.primaryContainer), paletteCustomRoles.selfBubble)
        assertEquals(Color(dark.tertiaryContainer), paletteCustomRoles.otherBubble)
        assertTrue(paletteCustomRoles.hasWallpaper)
        assertTrue(paletteCustomRoles.hoverOverlay.alpha > 0f)

        SelfBubbleChoice.entries.forEach { choice ->
            val p = resolveLiuliPalette(
                scheme = light,
                oppositeScheme = dark,
                roles = LiuliColorRoles(selfBubble = choice),
                glass = glass,
                isDark = false,
                hasWallpaper = false,
            )
            assertNotEquals(Color.Transparent, p.selfBubble)
        }
        OtherBubbleChoice.entries.forEach { choice ->
            val p = resolveLiuliPalette(
                scheme = dark,
                oppositeScheme = light,
                roles = LiuliColorRoles(otherBubble = choice),
                glass = glass,
                isDark = true,
                hasWallpaper = false,
            )
            assertNotEquals(Color.Transparent, p.otherBubble)
        }

        // 验证亮/暗模式卡片底色与弹窗底色明暗适配
        val lightLuminance = 0.299f * paletteDefault.dialogSurface.red +
            0.587f * paletteDefault.dialogSurface.green +
            0.114f * paletteDefault.dialogSurface.blue
        assertTrue("Expected bright light dialogSurface, got $lightLuminance", lightLuminance > 0.75f)

        val darkPalette = resolveLiuliPalette(
            scheme = dark,
            oppositeScheme = light,
            roles = LiuliColorRoles(),
            glass = glass.copy(bubbleClear = true, opacityDark = 0.45f, wallpaperFitCover = false),
            isDark = true,
            hasWallpaper = true,
        )
        val darkLuminance = 0.299f * darkPalette.dialogSurface.red +
            0.587f * darkPalette.dialogSurface.green +
            0.114f * darkPalette.dialogSurface.blue
        assertTrue("Expected dark dialogSurface, got $darkLuminance", darkLuminance < 0.35f)
        assertEquals(0.45f, darkPalette.selfBubble.alpha, 0.01f)
        assertFalse(darkPalette.wallpaperFitCover)
    }

    @Test
    fun wallpaperSeedExtractorAndMismatchDetectionWorkAccurately() {
        val vividOrangePixels = IntArray(48 * 48) { 0xFFFF6D00.toInt() }
        val brightAnalysis = WallpaperSeedExtractor.analyzeRawArgbPixels(vividOrangePixels)
        assertEquals(0xFFFF6D00.toInt(), brightAnalysis.seedArgb)
        assertTrue(brightAnalysis.averageLuminance in 0.50f..0.60f)
        assertFalse(WallpaperSeedExtractor.isWallpaperThemeMismatch(brightAnalysis.averageLuminance, isDark = false))

        val pureWhitePixels = IntArray(48 * 48) { 0xFFFFFFFF.toInt() }
        val whiteAnalysis = WallpaperSeedExtractor.analyzeRawArgbPixels(pureWhitePixels)
        assertTrue(whiteAnalysis.averageLuminance > 0.9f)
        assertTrue(WallpaperSeedExtractor.isWallpaperThemeMismatch(whiteAnalysis.averageLuminance, isDark = true))

        val darkPixels = IntArray(48 * 48) { 0xFF0A1018.toInt() }
        val darkAnalysis = WallpaperSeedExtractor.analyzeRawArgbPixels(darkPixels)
        assertTrue(darkAnalysis.averageLuminance < 0.2f)
        assertTrue(WallpaperSeedExtractor.isWallpaperThemeMismatch(darkAnalysis.averageLuminance, isDark = false))
        assertFalse(WallpaperSeedExtractor.isWallpaperThemeMismatch(darkAnalysis.averageLuminance, isDark = true))
    }

    @Test
    fun desktopPreferencesRoundTripsAllDesktopFields() {
        val prefsFile = tempFolder.newFile("prefs.json")
        val prefs = DesktopPreferences(prefsFile)
        val expected = AppPreferencesState(
            titleBarMode = WindowTitleBarMode.PINNED_BUTTONS,
            leftNavMode = LeftNavMode.PINNED,
            senderNameColorMode = SenderNameColorMode.LIULI_TERTIARY,
            colorRoles = LiuliColorRoles(
                accent = AccentSlotChoice.SECONDARY,
                selected = AccentSlotChoice.TERTIARY,
                selfBubble = SelfBubbleChoice.SOLID,
                otherBubble = OtherBubbleChoice.PRIMARY,
            ),
            glassSettings = LiuliGlassSettings(
                blurDp = 24f,
                opacityLight = 0.62f,
                opacityDark = 0.44f,
                glowStrength = 0.22f,
                shadowStrength = 0.35f,
                scrimLightAlpha = 0.18f,
                scrimLightDarkTint = true,
                scrimDarkAlpha = 0.32f,
                scrimDarkLightTint = true,
                bubbleClear = true,
                wallpaperFitCover = false,
                followWallpaperSeed = false,
                fontFamilyName = "Noto Sans CJK SC",
            ),
            roomsPaneWidthDp = 340f,
            rightSidePanelWidthDp = 288f,
            rightSidePanelExpanded = false,
            closeToTray = true,
            markdownEnabled = false,
            uiScale = 1.25f,
            chatFontSizeSp = 17f,
        )

        prefs.save(expected)
        val restored = prefs.load()

        assertEquals(WindowTitleBarMode.PINNED_BUTTONS, restored.titleBarMode)
        assertEquals(LeftNavMode.PINNED, restored.leftNavMode)
        assertEquals(SenderNameColorMode.LIULI_TERTIARY, restored.senderNameColorMode)
        assertEquals(expected.colorRoles, restored.colorRoles)
        assertEquals(expected.glassSettings, restored.glassSettings)
        assertEquals(340f, restored.roomsPaneWidthDp, 0.01f)
        assertEquals(288f, restored.rightSidePanelWidthDp, 0.01f)
        assertFalse(restored.rightSidePanelExpanded)
        assertTrue(restored.closeToTray)
        assertFalse(restored.markdownEnabled)
        assertEquals(1.25f, restored.uiScale, 0.01f)
        assertEquals(17f, restored.chatFontSizeSp, 0.01f)
    }

    @Test
    fun desktopNotificationPolicyRespectsFocusMentionsAndMuteModes() {
        val baseRoom = Room(roomId = -100L, roomName = "TestGroup", priority = 1, notifyMode = RoomNotifyMode.NOTIFY)
        val incoming = Message(
            id = "m1",
            roomId = -100L,
            senderId = 12345L,
            username = "Alice",
            content = "hello",
            timestamp = "12:00",
            time = 1000L,
            isSelf = false,
        )
        val basePrefs = AppPreferencesState(
            notificationsEnabled = true,
            notifyWhenAppForegroundOtherRoom = true,
            disableAtAll = false,
        )

        // RoomNotifyMode.NOTIFY notifies even when legacy priority = 1
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom,
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                isAppForeground = true,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom,
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = true,
                isAppForeground = true,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom,
                message = incoming,
                prefs = basePrefs.copy(notifyWhenAppForegroundOtherRoom = false),
                isForegroundViewingRoom = false,
                isAppForeground = true,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.BLOCK),
                message = incoming.copy(mention = MentionType.ME),
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.BLOCK),
                message = incoming.copy(mention = MentionType.ALL),
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ME),
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.NONE,
            ),
        )
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.GROUP_ASSISTANT),
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.NONE,
            ),
        )
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.GROUP_ASSISTANT),
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ALL,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = baseRoom.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                message = incoming.copy(mention = MentionType.ALL),
                prefs = basePrefs.copy(disableAtAll = true),
                isForegroundViewingRoom = false,
            ),
        )

        // Legacy fallback when both room and effectiveNotifyMode are null: priority <= 1 is muted, >= 2 notifies
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = null,
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                effectivePriority = 1,
                effectiveNotifyMode = null,
            ),
        )
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = null,
                message = incoming,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
                effectivePriority = 2,
                effectiveNotifyMode = null,
            ),
        )

        // BridgeNotifyEvent follows identical rules
        val notifyEvent = BridgeNotifyEvent(
            priority = 1,
            notifyMode = RoomNotifyMode.NOTIFY,
            roomId = -100L,
            mention = MentionType.NONE,
            isSelfMsg = false,
            title = "TestGroup",
            body = "Alice: hello",
        )
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = notifyEvent,
                room = baseRoom,
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = notifyEvent.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                room = baseRoom.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = notifyEvent.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ME),
                room = baseRoom.copy(notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = notifyEvent.copy(notifyMode = RoomNotifyMode.BLOCK, mention = MentionType.ME),
                room = baseRoom.copy(notifyMode = RoomNotifyMode.BLOCK),
                prefs = basePrefs,
                isForegroundViewingRoom = false,
            ),
        )
    }

    @Test
    fun classifyMessageVisualModeCoversFramelessStickerPhotoMediaCaptionAndBubble() {
        val stickerMsg = Message(
            id = "s1",
            roomId = -1L,
            senderId = 10L,
            username = "U",
            content = "",
            timestamp = "12:00",
            time = 100L,
            files = listOf(MessageFile(type = "image/gif", url = "https://example.com/a.gif", isFace = true)),
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_STICKER,
            classifyMessageVisualMode(stickerMsg, hasCard = false, standaloneFace = null),
        )

        val faceTextMsg = Message(
            id = "f1",
            roomId = -1L,
            senderId = 10L,
            username = "U",
            content = "[Face: 14]",
            timestamp = "12:00",
            time = 100L,
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_STICKER,
            classifyMessageVisualMode(
                faceTextMsg,
                hasCard = false,
                standaloneFace = StandaloneFaceContent.Faces(listOf(FormattedSegment.Face(14, "微笑"))),
            ),
        )

        val photoMsg = Message(
            id = "p1",
            roomId = -1L,
            senderId = 10L,
            username = "U",
            content = "",
            timestamp = "12:00",
            time = 100L,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/p.jpg", width = 1280, height = 960)),
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_PHOTO,
            classifyMessageVisualMode(photoMsg, hasCard = false, standaloneFace = null),
        )

        val mediaWithCaption = photoMsg.copy(id = "mc1", content = "看这张图")
        assertEquals(
            MessageVisualMode.MEDIA_WITH_CAPTION,
            classifyMessageVisualMode(mediaWithCaption, hasCard = false, standaloneFace = null),
        )

        val textMsg = Message(
            id = "t1",
            roomId = -1L,
            senderId = 10L,
            username = "U",
            content = "普通文本消息",
            timestamp = "12:00",
            time = 100L,
        )
        assertEquals(
            MessageVisualMode.STANDARD_BUBBLE,
            classifyMessageVisualMode(textMsg, hasCard = false, standaloneFace = null),
        )

        val multiStickersMsg = stickerMsg.copy(
            id = "s-multi",
            files = listOf(
                MessageFile(type = "image/gif", url = "https://example.com/a.gif", isFace = true),
                MessageFile(type = "image/gif", url = "https://example.com/b.gif", isFace = true),
            ),
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_STICKER,
            classifyMessageVisualMode(multiStickersMsg, hasCard = false, standaloneFace = null),
        )

        val unknownPhoto = MessageFile(type = "image/png", url = "https://example.com/dyn.png")
        val dynMsg = stickerMsg.copy(id = "dyn-1", files = listOf(unknownPhoto))
        assertEquals(
            MessageVisualMode.FRAMELESS_PHOTO,
            classifyMessageVisualMode(dynMsg, hasCard = false, standaloneFace = null),
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_STICKER,
            classifyMessageVisualMode(
                dynMsg,
                hasCard = false,
                standaloneFace = null,
                isEffectiveStickerFn = { _, _ -> true },
            ),
        )

        val recalledPreserved = textMsg.copy(deleted = true, recallInfo = "Alice 撤回了一条消息")
        assertFalse(shouldRenderAsRecalledBubble(recalledPreserved, antiRecallEnabled = false))
        assertTrue(shouldRenderAsRecalledBubble(recalledPreserved, antiRecallEnabled = true))

        val recalledEmpty = Message(
            id = "rec-empty",
            roomId = -1L,
            senderId = 10L,
            username = "U",
            content = "Alice 撤回了一条消息",
            timestamp = "12:00",
            time = 100L,
            deleted = true,
            recallInfo = "Alice 撤回了一条消息",
        )
        assertFalse(shouldRenderAsRecalledBubble(recalledEmpty, antiRecallEnabled = true))
    }
}

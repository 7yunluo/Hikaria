// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.content.SharedPreferences
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperStorage
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.ComposerDraftResult
import im.yunluo7.hikaria.data.DARK_MODE_WALLPAPER_DIM_ALPHA
import im.yunluo7.hikaria.data.DEFAULT_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MAX_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MIN_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MAX_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.data.WallpaperCropMath
import im.yunluo7.hikaria.data.argbLuminance
import im.yunluo7.hikaria.data.computeWallpaperPresetColumns
import im.yunluo7.hikaria.data.effectiveImageLuminance
import im.yunluo7.hikaria.data.effectiveWallpaperDimAlpha
import im.yunluo7.hikaria.data.handleComposerDraftChange
import im.yunluo7.hikaria.data.normalizeWallpaperRotation
import im.yunluo7.hikaria.data.resolveWallpaperIsDark
import im.yunluo7.hikaria.data.shouldShowServerNotice
import im.yunluo7.hikaria.ui.components.resolveWallpaperEdgeFadeColors
import im.yunluo7.hikaria.ui.screens.applyAndroidComposerCut
import im.yunluo7.hikaria.ui.screens.applyAndroidComposerPanelBackspace
import im.yunluo7.hikaria.ui.screens.extractAndroidInsertedSlice
import im.yunluo7.hikaria.ui.screens.tryHandleAndroidCollapsedBackspaceAtVisualStart
import im.yunluo7.hikaria.ui.screens.tryHandleAndroidComposerSmartNewline
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MAX_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MIN_CHAT_MEDIA_PREVIEW_SCALE
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SettingsAndWallpaperTest {

    @Test
    fun chatWallpaperJsonRoundTripPreservesAllFields() {
        val cases = listOf(
            ChatWallpaper(),
            ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                presetId = "tg_paper",
                primaryColor = 0xFFF6F1E7.toInt(),
            ),
            ChatWallpaper(
                type = ChatWallpaperType.GRADIENT,
                presetId = "tg_sky_blue",
                primaryColor = 0xFFD6EAF8.toInt(),
                secondaryColor = 0xFFAED6F1.toInt(),
            ),
            ChatWallpaper(
                type = ChatWallpaperType.IMAGE,
                imagePath = "/data/user/0/im.yunluo7.hikaria/files/wallpapers/wp_123.jpg",
                sourceImagePath = "/data/user/0/im.yunluo7.hikaria/files/wallpapers/wp_src_123.jpg",
                dimAlpha = 0.35f,
                blurDp = 8f,
                dimInDarkMode = false,
                imageScale = 2.25f,
                imageOffsetX = -0.4f,
                imageOffsetY = 0.65f,
                imageRotation = 270,
            ),
        )

        cases.forEach { original ->
            val decoded = ChatWallpaper.fromJson(original.toJson())
            assertEquals(original.type, decoded.type)
            assertEquals(original.presetId, decoded.presetId)
            assertEquals(original.primaryColor, decoded.primaryColor)
            assertEquals(original.secondaryColor, decoded.secondaryColor)
            assertEquals(original.imagePath, decoded.imagePath)
            assertEquals(original.sourceImagePath, decoded.sourceImagePath)
            assertEquals(original.dimAlpha, decoded.dimAlpha, 0.001f)
            assertEquals(original.blurDp, decoded.blurDp, 0.001f)
            assertEquals(original.dimInDarkMode, decoded.dimInDarkMode)
            assertEquals(original.imageScale, decoded.imageScale, 0.001f)
            assertEquals(original.imageOffsetX, decoded.imageOffsetX, 0.001f)
            assertEquals(original.imageOffsetY, decoded.imageOffsetY, 0.001f)
            assertEquals(original.imageRotation, decoded.imageRotation)
        }

        // Legacy JSON without newer fields should deserialize with safe defaults
        val legacyJson = JSONObject().apply {
            put("type", "image")
            put("imagePath", "/tmp/legacy.jpg")
            put("dimAlpha", 0.25)
            put("blurDp", 4.0)
        }
        val legacyDecoded = ChatWallpaper.fromJson(legacyJson)
        assertNull(legacyDecoded.sourceImagePath)
        assertTrue(legacyDecoded.dimInDarkMode)
        assertEquals(1f, legacyDecoded.imageScale, 0.001f)
        assertEquals(0f, legacyDecoded.imageOffsetX, 0.001f)
        assertEquals(0f, legacyDecoded.imageOffsetY, 0.001f)
        assertEquals(0, legacyDecoded.imageRotation)
    }

    @Test
    fun roomWallpaperMapRoundTripAndEffectiveLookupWork() {
        val globalWp = ChatWallpaperPresets.all.first { it.id == "tg_classic_green" }.wallpaper
        val roomWp = ChatWallpaperPresets.all.first { it.id == "tg_midnight" }.wallpaper
        val map = mapOf(
            10001L to roomWp,
            -98241021L to ChatWallpaper(type = ChatWallpaperType.IMAGE, imagePath = "/tmp/bg.jpg", dimAlpha = 0.2f, blurDp = 4f),
        )

        val encoded = ChatWallpaper.encodeRoomMap(map)
        val decoded = ChatWallpaper.decodeRoomMap(encoded)
        assertEquals(2, decoded.size)
        assertEquals(roomWp.presetId, decoded[10001L]?.presetId)
        assertEquals("/tmp/bg.jpg", decoded[-98241021L]?.imagePath)

        val prefs = AppPreferencesState(
            globalChatWallpaper = globalWp,
            roomChatWallpapers = decoded,
        )
        assertEquals(roomWp, prefs.effectiveWallpaperFor(10001L))
        assertEquals(globalWp, prefs.effectiveWallpaperFor(999999L))
    }

    @Test
    fun appStoreClampsFontSizeAndUiScaleAndManagesWallpapers() {
        val store = AppStore()

        store.setChatFontSizeSp(40f)
        assertEquals(MAX_CHAT_FONT_SIZE_SP, store.prefsState.chatFontSizeSp, 0.01f)
        store.setChatFontSizeSp(4f)
        assertEquals(MIN_CHAT_FONT_SIZE_SP, store.prefsState.chatFontSizeSp, 0.01f)
        store.setChatFontSizeSp(18f)
        assertEquals(18f, store.prefsState.chatFontSizeSp, 0.01f)

        assertEquals(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, store.prefsState.chatMediaPreviewScale, 0.001f)
        store.setChatMediaPreviewScale(2.4f)
        assertEquals(MAX_CHAT_MEDIA_PREVIEW_SCALE, store.prefsState.chatMediaPreviewScale, 0.001f)
        store.setChatMediaPreviewScale(0.1f)
        assertEquals(MIN_CHAT_MEDIA_PREVIEW_SCALE, store.prefsState.chatMediaPreviewScale, 0.001f)
        store.setChatMediaPreviewScale(Float.NaN)
        assertEquals(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, store.prefsState.chatMediaPreviewScale, 0.001f)
        store.setChatMediaPreviewScale(1.25f)
        assertEquals(1.25f, store.prefsState.chatMediaPreviewScale, 0.001f)

        store.setUiScale(2.5f)
        assertEquals(MAX_UI_SCALE, store.prefsState.uiScale, 0.01f)
        store.setUiScale(0.2f)
        assertEquals(MIN_UI_SCALE, store.prefsState.uiScale, 0.01f)
        store.setUiScale(1.1f)
        assertEquals(1.1f, store.prefsState.uiScale, 0.01f)

        store.setTwoPaneLeftRatio(0.99f)
        assertEquals(MAX_TWO_PANE_LEFT_RATIO, store.prefsState.twoPaneLeftRatio, 0.001f)
        store.setTwoPaneLeftRatio(0.01f)
        assertEquals(MIN_TWO_PANE_LEFT_RATIO, store.prefsState.twoPaneLeftRatio, 0.001f)
        store.setTwoPaneLeftRatio(Float.NaN)
        assertEquals(DEFAULT_TWO_PANE_LEFT_RATIO, store.prefsState.twoPaneLeftRatio, 0.001f)
        store.setTwoPaneLeftRatio(0.35f)
        assertEquals(0.35f, store.prefsState.twoPaneLeftRatio, 0.001f)

        assertFalse(store.prefsState.enterToSend)
        store.setEnterToSend(true)
        assertTrue(store.prefsState.enterToSend)

        assertTrue(AppPreferencesState().markdownEnabled)
        assertTrue(store.prefsState.markdownEnabled)
        store.setMarkdownEnabled(false)
        assertFalse(store.prefsState.markdownEnabled)
        store.setMarkdownEnabled(true)
        assertTrue(store.prefsState.markdownEnabled)

        assertTrue(AppPreferencesState().composerMarkdownEnabled)
        assertTrue(store.prefsState.composerMarkdownEnabled)
        store.setComposerMarkdownEnabled(false)
        assertFalse(store.prefsState.composerMarkdownEnabled)
        store.setComposerMarkdownEnabled(true)
        assertTrue(store.prefsState.composerMarkdownEnabled)

        assertTrue(AppPreferencesState().showMessageSeconds)
        assertTrue(store.prefsState.showMessageSeconds)
        store.setShowMessageSeconds(false)
        assertFalse(store.prefsState.showMessageSeconds)
        store.setShowMessageSeconds(true)
        assertTrue(store.prefsState.showMessageSeconds)

        assertFalse(AppPreferencesState().loadOriginalImagesByDefault)
        assertFalse(store.prefsState.loadOriginalImagesByDefault)
        store.setLoadOriginalImagesByDefault(true)
        assertTrue(store.prefsState.loadOriginalImagesByDefault)
        store.setLoadOriginalImagesByDefault(false)
        assertFalse(store.prefsState.loadOriginalImagesByDefault)

        val globalWp = ChatWallpaperPresets.all.first { it.id == "tg_sky_blue" }.wallpaper
        val roomWp = ChatWallpaperPresets.all.first { it.id == "tg_sunset" }.wallpaper
        store.setGlobalChatWallpaper(globalWp)
        store.setRoomChatWallpaper(101L, roomWp)
        assertEquals(roomWp, store.prefsState.effectiveWallpaperFor(101L))
        assertEquals(globalWp, store.prefsState.effectiveWallpaperFor(202L))

        store.setRoomChatWallpaper(101L, null)
        assertNull(store.prefsState.roomChatWallpapers[101L])
        assertEquals(globalWp, store.prefsState.effectiveWallpaperFor(101L))

        store.setRoomChatWallpaper(101L, roomWp)
        store.setGlobalChatWallpaper(globalWp, clearRoomOverrides = true)
        assertTrue(store.prefsState.roomChatWallpapers.isEmpty())

        assertTrue(AppPreferencesState().dimChatWallpaperInDarkMode)
        assertTrue(store.prefsState.dimChatWallpaperInDarkMode)
        store.setDimChatWallpaperInDarkMode(false)
        assertFalse(store.prefsState.dimChatWallpaperInDarkMode)
        store.setDimChatWallpaperInDarkMode(true)
        assertTrue(store.prefsState.dimChatWallpaperInDarkMode)

        assertFalse(store.prefsState.customMessageSummaryEnabled)
        assertEquals("", store.prefsState.customMessageSummary)
        assertNull(store.prefsState.effectiveCustomMessageSummary)
        store.setCustomMessageSummaryEnabled(true)
        store.setCustomMessageSummary("  [自定义]\r\n${"a".repeat(80)}  ")
        assertTrue(store.prefsState.customMessageSummaryEnabled)
        assertEquals(60, store.prefsState.customMessageSummary.length)
        assertEquals(store.prefsState.customMessageSummary.trim(), store.prefsState.effectiveCustomMessageSummary)
        store.setCustomMessageSummaryEnabled(false)
        assertNull(store.prefsState.effectiveCustomMessageSummary)

        assertTrue(AppPreferencesState().autoCheckUpdates)
        assertTrue(store.prefsState.autoCheckUpdates)
        store.setAutoCheckUpdates(false)
        assertFalse(store.prefsState.autoCheckUpdates)
        store.setAutoCheckUpdates(true)
        assertTrue(store.prefsState.autoCheckUpdates)
    }

    @Test
    fun handleComposerDraftChangeRespectsEnterToSend() {
        assertEquals(
            ComposerDraftResult.Update("hello\n"),
            handleComposerDraftChange("hello", "hello\n", enterToSend = false),
        )
        assertEquals(
            ComposerDraftResult.Send,
            handleComposerDraftChange("hello", "hello\n", enterToSend = true),
        )
        assertEquals(
            ComposerDraftResult.Send,
            handleComposerDraftChange("hello world", "hello\n world", enterToSend = true),
        )
        assertEquals(
            ComposerDraftResult.Ignore,
            handleComposerDraftChange("   ", "   \n", enterToSend = true),
        )
        assertEquals(
            ComposerDraftResult.Send,
            handleComposerDraftChange("", "\n", enterToSend = true, hasPendingAttachments = true),
        )
        assertEquals(
            ComposerDraftResult.Send,
            handleComposerDraftChange("   ", "   \n", enterToSend = true, hasPendingAttachments = true),
        )
        assertEquals(
            ComposerDraftResult.Update("line1\nline2"),
            handleComposerDraftChange("", "line1\nline2", enterToSend = true),
        )
        assertEquals(
            ComposerDraftResult.Update("hell"),
            handleComposerDraftChange("hello", "hell", enterToSend = true),
        )
    }

    @Test
    fun fetchMessageToastPreferenceDefaultsFalseAndGatesServerNotices() {
        val store = AppStore()
        assertFalse(store.prefsState.showFetchMessageToast)

        val startNotice = "开始拉取消息"
        val paddedStartNotice = " 开始拉取消息 "
        val groupNotice = "火窝音游交流群(1059364484) 已拉取 20 条消息"
        val plainNotice = "已拉取 20 条消息"
        val otherNotice = "操作成功"

        assertFalse(shouldShowServerNotice(startNotice, isError = false, showFetchMessageToast = false))
        assertFalse(shouldShowServerNotice(paddedStartNotice, isError = false, showFetchMessageToast = false))
        assertFalse(shouldShowServerNotice(groupNotice, isError = false, showFetchMessageToast = false))
        assertFalse(shouldShowServerNotice(plainNotice, isError = false, showFetchMessageToast = false))
        assertTrue(shouldShowServerNotice(startNotice, isError = true, showFetchMessageToast = false))
        assertTrue(shouldShowServerNotice(groupNotice, isError = true, showFetchMessageToast = false))
        assertTrue(shouldShowServerNotice(otherNotice, isError = false, showFetchMessageToast = false))

        store.setShowFetchMessageToast(true)
        assertTrue(store.prefsState.showFetchMessageToast)
        assertTrue(shouldShowServerNotice(startNotice, isError = false, showFetchMessageToast = true))
        assertTrue(shouldShowServerNotice(paddedStartNotice, isError = false, showFetchMessageToast = true))
        assertTrue(shouldShowServerNotice(groupNotice, isError = false, showFetchMessageToast = true))
        assertTrue(shouldShowServerNotice(plainNotice, isError = false, showFetchMessageToast = true))

        for (silentNotice in listOf("视频发送中", "视频发送成功", "文件上传中", "文件上传成功")) {
            assertFalse(shouldShowServerNotice(silentNotice, isError = false, showFetchMessageToast = false))
            assertFalse(shouldShowServerNotice(silentNotice, isError = false, showFetchMessageToast = true))
            assertTrue(shouldShowServerNotice(silentNotice, isError = true, showFetchMessageToast = false))
        }
    }

    @Test
    fun wallpaperLuminanceAndDarkResolutionAdaptToWallpaperTypes() {
        assertEquals(0f, argbLuminance(0xFF000000.toInt()), 0.001f)
        assertEquals(1f, argbLuminance(0xFFFFFFFF.toInt()), 0.001f)
        assertTrue(argbLuminance(0xFF0F172A.toInt()) < 0.2f)
        assertTrue(argbLuminance(0xFFF6F1E7.toInt()) > 0.9f)

        assertEquals(0.8f, effectiveImageLuminance(1.0f, 0.2f), 0.001f)
        assertEquals(0.3f, effectiveImageLuminance(1.0f, 0.9f), 0.001f)
        assertEquals(0f, effectiveImageLuminance(-0.5f, 0.2f), 0.001f)

        val defaultWp = ChatWallpaper(type = ChatWallpaperType.DEFAULT)
        assertFalse(resolveWallpaperIsDark(defaultWp, fallbackIsDark = false))
        assertTrue(resolveWallpaperIsDark(defaultWp, fallbackIsDark = true))

        val darkPresetIds = setOf("tg_midnight", "tg_forest_dark", "tg_obsidian")
        ChatWallpaperPresets.all
            .filter { it.wallpaper.type != ChatWallpaperType.DEFAULT }
            .forEach { preset ->
                val expectedDark = preset.id in darkPresetIds
                assertEquals(
                    "Preset ${preset.id} should resolve isDark=$expectedDark",
                    expectedDark,
                    resolveWallpaperIsDark(preset.wallpaper, fallbackIsDark = !expectedDark),
                )
            }

        val brightImageWp = ChatWallpaper(
            type = ChatWallpaperType.IMAGE,
            imagePath = "/tmp/bright.jpg",
            dimAlpha = 0.1f,
        )
        assertFalse(resolveWallpaperIsDark(brightImageWp, fallbackIsDark = true, rawImageLuminance = 0.9f))
        assertTrue(resolveWallpaperIsDark(brightImageWp.copy(dimAlpha = 0.5f), fallbackIsDark = false, rawImageLuminance = 0.9f))

        val darkImageWp = ChatWallpaper(
            type = ChatWallpaperType.IMAGE,
            imagePath = "/tmp/dark.jpg",
            dimAlpha = 0.1f,
        )
        assertTrue(resolveWallpaperIsDark(darkImageWp, fallbackIsDark = false, rawImageLuminance = 0.2f))
        assertTrue(resolveWallpaperIsDark(darkImageWp.copy(dimAlpha = 0.3f), fallbackIsDark = false, rawImageLuminance = null))
        assertFalse(resolveWallpaperIsDark(darkImageWp.copy(dimAlpha = 0.1f), fallbackIsDark = false, rawImageLuminance = null))
    }

    @Test
    fun resolveWallpaperEdgeFadeColorsMatchesWallpaperTypesAndDimming() {
        val fallback = Color(0xFFF4F6F9)

        assertEquals(
            fallback to fallback,
            resolveWallpaperEdgeFadeColors(
                wallpaper = ChatWallpaper(type = ChatWallpaperType.DEFAULT),
                fallbackColor = fallback,
            ),
        )

        val solidColor = 0xFF335577.toInt()
        assertEquals(
            Color(solidColor) to Color(solidColor),
            resolveWallpaperEdgeFadeColors(
                wallpaper = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = solidColor),
                fallbackColor = fallback,
            ),
        )

        val gradStart = 0xFFD6EAF8.toInt()
        val gradEnd = 0xFFAED6F1.toInt()
        assertEquals(
            Color(gradStart) to Color(gradEnd),
            resolveWallpaperEdgeFadeColors(
                wallpaper = ChatWallpaper(
                    type = ChatWallpaperType.GRADIENT,
                    primaryColor = gradStart,
                    secondaryColor = gradEnd,
                ),
                fallbackColor = fallback,
            ),
        )

        val (imgTop, imgBottom) = resolveWallpaperEdgeFadeColors(
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.IMAGE,
                imagePath = "/tmp/wp.jpg",
                dimAlpha = 0.2f,
            ),
            fallbackColor = fallback,
            sampledTopArgb = 0xFFC86432.toInt(),
            sampledBottomArgb = 0xFF3264C8.toInt(),
        )
        assertEquals((200f / 255f) * 0.8f, imgTop.red, 0.005f)
        assertEquals((100f / 255f) * 0.8f, imgTop.green, 0.005f)
        assertEquals((50f / 255f) * 0.8f, imgTop.blue, 0.005f)
        assertEquals((50f / 255f) * 0.8f, imgBottom.red, 0.005f)
        assertEquals((100f / 255f) * 0.8f, imgBottom.green, 0.005f)
        assertEquals((200f / 255f) * 0.8f, imgBottom.blue, 0.005f)
    }

    @Test
    fun darkModeAutoDimAppliesOnlyInDarkThemeAndRespectsToggle() {
        val defaultWp = ChatWallpaper(type = ChatWallpaperType.DEFAULT)
        assertEquals(0f, effectiveWallpaperDimAlpha(defaultWp, isDarkTheme = false), 0.001f)
        assertEquals(0f, effectiveWallpaperDimAlpha(defaultWp, isDarkTheme = true), 0.001f)

        val lightSolid = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFFF6F1E7.toInt(),
            dimInDarkMode = true,
        )
        assertEquals(0f, effectiveWallpaperDimAlpha(lightSolid, isDarkTheme = false), 0.001f)
        assertEquals(DARK_MODE_WALLPAPER_DIM_ALPHA, effectiveWallpaperDimAlpha(lightSolid, isDarkTheme = true), 0.001f)
        assertEquals(0f, effectiveWallpaperDimAlpha(lightSolid.copy(dimInDarkMode = false), isDarkTheme = true), 0.001f)
        assertEquals(
            0f,
            effectiveWallpaperDimAlpha(lightSolid, isDarkTheme = true, dimInDarkModeEnabled = false),
            0.001f,
        )
        assertEquals(
            DARK_MODE_WALLPAPER_DIM_ALPHA,
            effectiveWallpaperDimAlpha(lightSolid.copy(dimInDarkMode = false), isDarkTheme = true, dimInDarkModeEnabled = true),
            0.001f,
        )

        val imgWp = ChatWallpaper(
            type = ChatWallpaperType.IMAGE,
            imagePath = "/tmp/photo.jpg",
            dimAlpha = 0.2f,
            dimInDarkMode = true,
        )
        assertEquals(0.2f, effectiveWallpaperDimAlpha(imgWp, isDarkTheme = false), 0.001f)
        val expectedDarkImgDim = 1f - (1f - 0.2f) * (1f - DARK_MODE_WALLPAPER_DIM_ALPHA)
        assertEquals(expectedDarkImgDim, effectiveWallpaperDimAlpha(imgWp, isDarkTheme = true), 0.001f)
        assertEquals(0.2f, effectiveWallpaperDimAlpha(imgWp.copy(dimInDarkMode = false), isDarkTheme = true), 0.001f)

        // Bright photo stays light in light mode, dims to dark backdrop in dark mode
        val mediumBrightImg = ChatWallpaper(
            type = ChatWallpaperType.IMAGE,
            imagePath = "/tmp/day.jpg",
            dimAlpha = 0f,
            dimInDarkMode = true,
        )
        assertFalse(resolveWallpaperIsDark(mediumBrightImg, fallbackIsDark = false, rawImageLuminance = 0.72f, isDarkTheme = false))
        assertTrue(resolveWallpaperIsDark(mediumBrightImg, fallbackIsDark = false, rawImageLuminance = 0.72f, isDarkTheme = true))
        assertFalse(
            resolveWallpaperIsDark(
                mediumBrightImg.copy(dimInDarkMode = false),
                fallbackIsDark = false,
                rawImageLuminance = 0.72f,
                isDarkTheme = true,
            ),
        )

        // Edge fade colors also follow dark-mode dimming for solid/gradient/image
        val fallback = Color(0xFF121316)
        val (darkSolidTop, darkSolidBottom) = resolveWallpaperEdgeFadeColors(
            wallpaper = lightSolid,
            fallbackColor = fallback,
            isDarkTheme = true,
        )
        val factor = 1f - DARK_MODE_WALLPAPER_DIM_ALPHA
        assertEquals((0xF6 / 255f) * factor, darkSolidTop.red, 0.005f)
        assertEquals(darkSolidTop, darkSolidBottom)

        val (darkImgTop, _) = resolveWallpaperEdgeFadeColors(
            wallpaper = imgWp,
            fallbackColor = fallback,
            sampledTopArgb = 0xFFFFFFFF.toInt(),
            sampledBottomArgb = 0xFFFFFFFF.toInt(),
            isDarkTheme = true,
        )
        assertEquals(1f - expectedDarkImgDim, darkImgTop.red, 0.005f)
    }

    @Test
    fun computeWallpaperPresetColumnsAdaptsToScreenWidth() {
        assertEquals(2, computeWallpaperPresetColumns(availableWidthDp = 210f))
        assertEquals(3, computeWallpaperPresetColumns(availableWidthDp = 308f))
        assertEquals(4, computeWallpaperPresetColumns(availableWidthDp = 360f))
        assertEquals(4, computeWallpaperPresetColumns(availableWidthDp = 428f))
        assertEquals(6, computeWallpaperPresetColumns(availableWidthDp = 560f))
        assertEquals(ChatWallpaperPresets.all.size, computeWallpaperPresetColumns(availableWidthDp = 1200f))
        assertEquals(3, computeWallpaperPresetColumns(availableWidthDp = 0f))
        assertEquals(3, computeWallpaperPresetColumns(availableWidthDp = Float.NaN))
    }

    @Test
    fun wallpaperCropMathHandlesCoverScalePanClampZoomAndCropRect() {
        // 4000x3000 landscape photo in 1080x2400 portrait phone screen
        val base = WallpaperCropMath.baseCoverScale(4000f, 3000f, 1080f, 2400f)
        assertEquals(0.8f, base, 0.0001f)

        val (maxX, maxY) = WallpaperCropMath.maxPanOffsets(4000f, 3000f, 1080f, 2400f, userScale = 1f)
        assertEquals(1060f, maxX, 0.1f)
        assertEquals(0f, maxY, 0.1f)

        // Centered crop at 1x -> 1350x3000 centered horizontally at left = 1325
        val centerCrop = WallpaperCropMath.computeCropRect(4000, 3000, 1080f, 2400f, userScale = 1f, offsetX = 0f, offsetY = 0f)
        assertEquals(1325, centerCrop.left)
        assertEquals(0, centerCrop.top)
        assertEquals(1350, centerCrop.width)
        assertEquals(3000, centerCrop.height)

        // Pan maximally right (exposing left edge of photo)
        val leftEdgeCrop = WallpaperCropMath.computeCropRect(4000, 3000, 1080f, 2400f, userScale = 1f, offsetX = 5000f, offsetY = 0f)
        assertEquals(0, leftEdgeCrop.left)
        assertEquals(1350, leftEdgeCrop.width)

        // Pan maximally left (exposing right edge of photo)
        val rightEdgeCrop = WallpaperCropMath.computeCropRect(4000, 3000, 1080f, 2400f, userScale = 1f, offsetX = -5000f, offsetY = 0f)
        assertEquals(4000 - 1350, rightEdgeCrop.left)
        assertEquals(1350, rightEdgeCrop.width)

        // Zoom 2x centered -> 675x1500
        val zoomCrop = WallpaperCropMath.computeCropRect(4000, 3000, 1080f, 2400f, userScale = 2f, offsetX = 0f, offsetY = 0f)
        assertEquals(675, zoomCrop.width)
        assertEquals(1500, zoomCrop.height)
        assertEquals(1663, zoomCrop.left)
        assertEquals(750, zoomCrop.top)

        // Normalized offset round-trip
        val (normX, normY) = WallpaperCropMath.normalizeOffsets(530f, 0f, 4000f, 3000f, 1080f, 2400f, userScale = 1f)
        assertEquals(0.5f, normX, 0.001f)
        assertEquals(0f, normY, 0.001f)
        val (restoredX, restoredY) = WallpaperCropMath.denormalizeOffsets(normX, normY, 4000f, 3000f, 1080f, 2400f, userScale = 1f)
        assertEquals(530f, restoredX, 0.5f)
        assertEquals(0f, restoredY, 0.5f)

        // Zoom out clamps offset safely so no empty edge appears
        val (clampedOutX, clampedOutY) = WallpaperCropMath.zoomAroundViewportCenter(
            oldScale = 2f,
            newScale = 1f,
            offsetX = 2000f,
            offsetY = 900f,
            bmpW = 4000f,
            bmpH = 3000f,
            viewportW = 1080f,
            viewportH = 2400f,
        )
        assertTrue(clampedOutX in -1060.1f..1060.1f)
        assertEquals(0f, clampedOutY, 0.1f)

        // Gesture clamping respects max scale and pan limits
        val (gestureScale, gx, gy) = WallpaperCropMath.applyTransformGesture(
            oldScale = 4f,
            zoomChange = 3f,
            panX = 10000f,
            panY = -10000f,
            centroidX = 540f,
            centroidY = 1200f,
            offsetX = 0f,
            offsetY = 0f,
            bmpW = 4000f,
            bmpH = 3000f,
            viewportW = 1080f,
            viewportH = 2400f,
        )
        assertEquals(5f, gestureScale, 0.001f)
        val (max5X, max5Y) = WallpaperCropMath.maxPanOffsets(4000f, 3000f, 1080f, 2400f, userScale = 5f)
        assertEquals(max5X, gx, 0.5f)
        assertEquals(-max5Y, gy, 0.5f)

        // Rotation normalization
        assertEquals(0, normalizeWallpaperRotation(0))
        assertEquals(90, normalizeWallpaperRotation(90))
        assertEquals(270, normalizeWallpaperRotation(-90))
        assertEquals(90, normalizeWallpaperRotation(450))
    }

    @Test
    fun pruneUnusedWallpapersPreservesBothCroppedAndSourceFiles() {
        val tempDir = createTempDirectory("wp_prune_test").toFile()
        try {
            val activeCrop = File(tempDir, "wp_global_1.jpg").apply { writeText("crop") }
            val activeSrc = File(tempDir, "wp_src_global_1.jpg").apply { writeText("src") }
            val staleFile = File(tempDir, "wp_old_0.jpg").apply { writeText("old") }

            ChatWallpaperStorage.pruneUnused(tempDir, setOf(activeCrop.absolutePath, activeSrc.absolutePath))

            assertTrue(activeCrop.exists())
            assertTrue(activeSrc.exists())
            assertFalse(staleFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun markdownPreferencesDefaultTrueAndPersistAcrossReload() {
        val backingPrefs = InMemorySharedPreferences()
        val initialLoader = AppPreferences(globalPrefs = backingPrefs, accountPrefs = backingPrefs)
        val initial = initialLoader.load()
        assertTrue(initial.markdownEnabled)
        assertTrue(initial.composerMarkdownEnabled)

        initialLoader.save(
            initial.copy(
                markdownEnabled = false,
                composerMarkdownEnabled = false,
            ),
        )
        val reloadedDisabled = AppPreferences(globalPrefs = backingPrefs, accountPrefs = backingPrefs).load()
        assertFalse(reloadedDisabled.markdownEnabled)
        assertFalse(reloadedDisabled.composerMarkdownEnabled)

        val secondWriter = AppPreferences(globalPrefs = backingPrefs, accountPrefs = backingPrefs)
        secondWriter.load()
        secondWriter.save(
            reloadedDisabled.copy(
                markdownEnabled = true,
                composerMarkdownEnabled = true,
            ),
        )
        val reloadedEnabled = AppPreferences(globalPrefs = backingPrefs, accountPrefs = backingPrefs).load()
        assertTrue(reloadedEnabled.markdownEnabled)
        assertTrue(reloadedEnabled.composerMarkdownEnabled)
    }

    @Test
    fun androidComposerPanelBackspaceAndCutHandleLiveMarkdownAtomically() {
        // Atomic peeling when live composer Markdown is enabled
        assertEquals("Markdown", applyAndroidComposerPanelBackspace("==Markdown==", composerMarkdownEnabled = true))
        assertEquals("Markdow", applyAndroidComposerPanelBackspace("Markdown", composerMarkdownEnabled = true))
        assertEquals("==Markdown==", applyAndroidComposerPanelBackspace("**==Markdown==**", composerMarkdownEnabled = true))
        assertEquals("==Markdown==", applyAndroidComposerPanelBackspace("==Markdown==[Face: 12]", composerMarkdownEnabled = true))

        // Raw mode preserves single-character deletion
        assertEquals("==Markdown=", applyAndroidComposerPanelBackspace("==Markdown==", composerMarkdownEnabled = false))

        // Partial cut across hidden boundary preserves untouched delimiter and copies clean content
        val partialEndCut = applyAndroidComposerCut(
            fullText = "==Markdown==",
            selectionStart = 7,
            selectionEnd = 12,
            composerMarkdownEnabled = true,
        )
        assertEquals("own", partialEndCut.copiedText)
        assertEquals("==Markd==", partialEndCut.nextText)

        val partialStartCut = applyAndroidComposerCut(
            fullText = "==Markdown==",
            selectionStart = 0,
            selectionEnd = 5,
            composerMarkdownEnabled = true,
        )
        assertEquals("Mar", partialStartCut.copiedText)
        assertEquals("==kdown==", partialStartCut.nextText)

        // Full visible selection cut clears wrapper cleanly and copies full formatted span
        val fullVisibleCut = applyAndroidComposerCut(
            fullText = "==Markdown==",
            selectionStart = 2,
            selectionEnd = 10,
            composerMarkdownEnabled = true,
        )
        assertEquals("==Markdown==", fullVisibleCut.copiedText)
        assertEquals("", fullVisibleCut.nextText)

        // Raw mode cut performs exact literal range cut
        val rawCut = applyAndroidComposerCut(
            fullText = "==Markdown==",
            selectionStart = 7,
            selectionEnd = 12,
            composerMarkdownEnabled = false,
        )
        assertEquals("own==", rawCut.copiedText)
        assertEquals("==Markd", rawCut.nextText)

        // Visual-offset-0 keyboard Backspace removes hidden prefix / opening format atomically
        val headingState = TextFieldState(initialText = "# Title", initialSelection = TextRange(2))
        assertTrue(tryHandleAndroidCollapsedBackspaceAtVisualStart(headingState, composerMarkdownEnabled = true))
        assertEquals("Title", headingState.text.toString())
        assertEquals(TextRange(0), headingState.selection)

        val highlightState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2))
        assertTrue(tryHandleAndroidCollapsedBackspaceAtVisualStart(highlightState, composerMarkdownEnabled = true))
        assertEquals("Markdown", highlightState.text.toString())
        assertEquals(TextRange(0), highlightState.selection)

        // Disabled mode, non-visual-start caret, and non-collapsed selection pass through untouched
        val disabledState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2))
        assertFalse(tryHandleAndroidCollapsedBackspaceAtVisualStart(disabledState, composerMarkdownEnabled = false))
        assertEquals("==Markdown==", disabledState.text.toString())

        val midState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(4))
        assertFalse(tryHandleAndroidCollapsedBackspaceAtVisualStart(midState, composerMarkdownEnabled = true))
        assertEquals("==Markdown==", midState.text.toString())

        val rangeState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2, 4))
        assertFalse(tryHandleAndroidCollapsedBackspaceAtVisualStart(rangeState, composerMarkdownEnabled = true))
        assertEquals("==Markdown==", rangeState.text.toString())
    }

    @Test
    fun androidComposerSmartNewlineAndInsertedSliceExtractionWork() {
        // Smart continuation inside Alert / Quote / Task list
        val alertState = TextFieldState(initialText = "> [!CAUTION]\n> Danger", initialSelection = TextRange(21))
        assertTrue(tryHandleAndroidComposerSmartNewline(alertState, composerMarkdownEnabled = true))
        assertEquals("> [!CAUTION]\n> Danger\n> ", alertState.text.toString())
        assertEquals(TextRange(24), alertState.selection)

        // Pressing newline again on empty quote prefix exits the block cleanly
        assertTrue(tryHandleAndroidComposerSmartNewline(alertState, composerMarkdownEnabled = true))
        assertEquals("> [!CAUTION]\n> Danger\n", alertState.text.toString())
        assertEquals(TextRange(22), alertState.selection)

        // Disabled mode or non-collapsed selection does not intercept newline
        val disabledQuote = TextFieldState(initialText = "> item", initialSelection = TextRange(6))
        assertFalse(tryHandleAndroidComposerSmartNewline(disabledQuote, composerMarkdownEnabled = false))
        assertEquals("> item", disabledQuote.text.toString())

        val selectedQuote = TextFieldState(initialText = "> item", initialSelection = TextRange(2, 6))
        assertFalse(tryHandleAndroidComposerSmartNewline(selectedQuote, composerMarkdownEnabled = true))
        assertEquals("> item", selectedQuote.text.toString())

        // Plain-mode paste slice extraction
        assertEquals("> [!CAUTION]\nDanger", extractAndroidInsertedSlice("", "> [!CAUTION]\nDanger"))
        assertEquals("**bold**", extractAndroidInsertedSlice("hello !", "hello **bold**!"))
        assertEquals("a", extractAndroidInsertedSlice("", "a"))
        assertNull(extractAndroidInsertedSlice("abc", "ab"))
        assertNull(extractAndroidInsertedSlice("abc", "abc"))
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = LinkedHashSet<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply {
                if (key != null) {
                    if (value == null) removals.add(key) else pending[key] = value
                }
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) {
                    if (values == null) removals.add(key) else pending[key] = LinkedHashSet(values)
                }
            }
            override fun putInt(key: String?, value: Int) = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long) = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float) = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean) = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?) = apply {
                if (key != null) removals.add(key)
            }
            override fun clear() = apply {
                clearAll = true
                pending.clear()
                removals.clear()
            }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(pending)
            }
        }
    }
}

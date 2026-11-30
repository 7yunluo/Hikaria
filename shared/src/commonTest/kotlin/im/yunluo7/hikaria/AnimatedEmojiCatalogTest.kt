// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.AnimatedEmojiLayoutPolicy
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnimatedEmojiCatalogTest {

    @Test
    fun catalogHasBundledEntriesAndNormalizesCodepoints() {
        assertEquals(881, AnimatedEmojiCatalog.allCodepoints.size)
        assertEquals("2764_fe0f", AnimatedEmojiCatalog.resolveCodepoint("❤"))
        assertEquals("2764_fe0f", AnimatedEmojiCatalog.resolveCodepoint("❤️"))
        assertEquals("2764_fe0f_200d_1f525", AnimatedEmojiCatalog.resolveCodepoint("❤️‍🔥"))
        assertEquals("1f44d_1f3fd", AnimatedEmojiCatalog.resolveCodepoint("👍🏽"))
        assertEquals("00a9_fe0f", AnimatedEmojiCatalog.resolveCodepoint("©️"))
        assertNull(AnimatedEmojiCatalog.resolveCodepoint("❤\uFE0E"))
    }

    @Test
    fun standaloneEmojiParsingEnforcesLimitsAndFiltersNonEmojis() {
        val single = MessageFormatter.parseStandaloneFaceContent("❤️", allowUnicodeEmoji = true)
        assertIs<StandaloneFaceContent.UnicodeEmojis>(single)
        assertEquals(1, single.items.size)
        assertEquals("2764_fe0f", single.items[0].codepoint)

        val nine = MessageFormatter.parseStandaloneFaceContent(
            "😀 😂 ❤️\n🔥 👍🏽 🎉 ✨ 🥳 😍",
            allowUnicodeEmoji = true,
        )
        assertIs<StandaloneFaceContent.UnicodeEmojis>(nine)
        assertEquals(9, nine.items.size)

        assertNull(
            MessageFormatter.parseStandaloneFaceContent(
                "😀 😂 ❤️ 🔥 👍 🎉 ✨ 🥳 😍 🚀",
                allowUnicodeEmoji = true,
            ),
        )
        assertNull(MessageFormatter.parseStandaloneFaceContent("hi ❤️", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("123", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("#", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("*", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("© 2026", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("❤\uFE0E", allowUnicodeEmoji = true))
        assertNull(MessageFormatter.parseStandaloneFaceContent("❤️", allowUnicodeEmoji = false))

        // Unsupported ZWJ family sequence stays a single static item instead of splitting into 4 people
        val family = MessageFormatter.parseStandaloneFaceContent("👨\u200D👩\u200D👧\u200D👦", allowUnicodeEmoji = true)
        assertIs<StandaloneFaceContent.UnicodeEmojis>(family)
        assertEquals(1, family.items.size)
        assertNull(family.items[0].codepoint)
    }

    @Test
    fun inlineTokenizationPreservesUrlsMentionsFacesAndCapsCount() {
        val urlText = "看看 https://example.com/😂 和 😂 [Face: 14] <IcaAt qq=123>@Alice</IcaAt>"
        val enabled = MessageFormatter.tokenizeRichText(urlText, tokenizeUnicodeEmoji = true)
        assertTrue(enabled.any { it is FormattedSegment.Link && it.url == "https://example.com/😂" })
        assertTrue(enabled.any { it is FormattedSegment.Face && it.id == 14 })
        assertTrue(enabled.any { it is FormattedSegment.Mention && it.qq == 123L })
        assertEquals(1, enabled.count { it is FormattedSegment.UnicodeEmoji && it.codepoint == "1f602" })

        val disabled = MessageFormatter.tokenizeRichText(urlText, tokenizeUnicodeEmoji = false)
        assertFalse(disabled.any { it is FormattedSegment.UnicodeEmoji })

        val copyrightText = MessageFormatter.tokenizeRichText("© 2026 Hikaria ©️", tokenizeUnicodeEmoji = true)
        assertEquals(1, copyrightText.count { it is FormattedSegment.UnicodeEmoji && it.codepoint == "00a9_fe0f" })

        val sixtyEmojis = "😂".repeat(60)
        val capped = MessageFormatter.tokenizeRichText(sixtyEmojis, tokenizeUnicodeEmoji = true)
        assertEquals(
            AnimatedEmojiLayoutPolicy.MAX_INLINE_ANIMATED_EMOJIS_PER_MESSAGE,
            capped.count { it is FormattedSegment.UnicodeEmoji },
        )
        assertTrue(capped.last() is FormattedSegment.Plain)

        // Unsupported ZWJ sequence must never be partially matched as individual animated emojis
        val familySegments = MessageFormatter.tokenizeRichText("hi 👨\u200D👩\u200D👧\u200D👦!", tokenizeUnicodeEmoji = true)
        assertEquals(listOf(FormattedSegment.Plain("hi 👨\u200D👩\u200D👧\u200D👦!")), familySegments)
    }

    @Test
    fun standaloneSizingTiersAndReactionResolutionWork() {
        assertEquals(132f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(1, isSingleAnimated = true))
        assertEquals(64f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(1, isSingleAnimated = false))
        assertEquals(56f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(2, isSingleAnimated = false))
        assertEquals(46f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(3, isSingleAnimated = false))
        assertEquals(38f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(4, isSingleAnimated = false))
        assertEquals(32f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(5, isSingleAnimated = false))
        assertEquals(32f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(6, isSingleAnimated = false))
        assertEquals(28f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(7, isSingleAnimated = false))
        assertEquals(28f, AnimatedEmojiLayoutPolicy.standaloneEmojiSizeDp(9, isSingleAnimated = false))

        assertNull(AnimatedEmojiCatalog.resolveReactionCodepoint("76", type = 1))
        assertEquals("1f602", AnimatedEmojiCatalog.resolveReactionCodepoint("128514", type = 2))
        assertEquals("1f525", AnimatedEmojiCatalog.resolveReactionCodepoint("128293", type = 2))
        assertNotNull(AnimatedEmojiCatalog.resolveReactionCodepoint("invalid", type = 2, fallbackEmoji = "❤️"))
    }
}

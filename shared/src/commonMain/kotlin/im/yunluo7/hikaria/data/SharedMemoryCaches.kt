// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.PanguFormatter
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.SharedHttpClients
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.ui.theme.MaterialSchemes

/**
 * Unified memory-pressure trim entrypoint for all `:shared` KMP module global caches and
 * shared HTTP connection pools.
 *
 * Call [trim] from Android `onTrimMemory`/`onLowMemory` and Desktop minimize/tray/idle trimmers,
 * [clearAll] on account switches or severe memory pressure, and [evictIdleHttpConnections] on a
 * background / IO thread (`Dispatchers.IO` or cleanup executor).
 */
object SharedMemoryCaches {

    /**
     * Trims global in-memory caches owned by `:shared`. Safe to invoke on the UI thread (purely
     * in-memory; does NOT touch network sockets — call [evictIdleHttpConnections] off-main).
     *
     * - When [aggressive] is `false`: drops cold generations / excess entries while retaining
     *   actively used hot entries so foreground responsiveness stays intact.
     * - When [aggressive] is `true`: aggressively reclaims derived formatting/parsing/search/
     *   metadata caches while retaining a small hot window of compact voice waveforms
     *   (~15–25 KiB) so visible voice bubbles never flash fallback waveforms on resume.
     */
    @JvmOverloads
    fun trim(aggressive: Boolean = false) {
        MessageMarkdownParser.trimCaches(aggressive)
        MessageFormatter.trimCaches(aggressive)
        ReplyPreviewFormatter.trimCaches(aggressive)
        RecallInfoFormatter.trimCaches(aggressive)
        PanguFormatter.trimCaches(aggressive)
        MessageTextPostProcessor.trimCaches(aggressive)
        MessageIdMatcher.trimCaches(aggressive)
        ContactAlphabetIndex.trimCaches(aggressive)
        MediaCacheKey.trimCaches(aggressive)
        MediaVisualMetaCache.trim(aggressive)
        MediaContentHashCache.trim(aggressive)
        VoiceMetadataCache.trim(aggressive)
        ChatDateFormatter.trimCaches(aggressive)
        MaterialSchemes.trimCaches(aggressive)
    }

    /**
     * Clears 100% of every global in-memory cache in `:shared` (including all retained voice
     * waveforms) for account switches or full resets. Purely in-memory; call
     * [evictIdleHttpConnections] separately on a background / IO thread to close idle sockets.
     */
    fun clearAll() {
        trim(aggressive = true)
        VoiceMetadataCache.clear()
    }

    /**
     * Evicts idle HTTP connections from `:shared`'s consolidated OkHttp connection pool.
     *
     * Must be invoked on a background / IO thread (`Dispatchers.IO` or a dedicated cleanup
     * executor), never on the Android Main Thread or Swing EDT, because closing sockets can
     * block on kernel I/O.
     */
    fun evictIdleHttpConnections() {
        SharedHttpClients.evictIdleConnections()
    }
}

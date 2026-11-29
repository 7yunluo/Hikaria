// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Toolkit
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class DisplayMonitorHint(
    val deviceId: String = "",
    val widthPx: Int,
    val heightPx: Int,
    val awtScaleX: Float = 1.0f,
)

data class DetectedDisplayScale(
    val additionalUiScale: Float,
    val effectiveSystemScale: Float,
    val source: String,
) {
    companion object {
        val DEFAULT = DetectedDisplayScale(
            additionalUiScale = 1.0f,
            effectiveSystemScale = 1.0f,
            source = "默认",
        )
    }
}

fun snapUiScale(raw: Float): Float =
    ((raw * 20f).roundToInt() / 20f).coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)

internal fun normalizeAutoDetectedScale(raw: Float): Float {
    if (!raw.isFinite()) return 1.0f
    val clamped = raw.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    val snapped = snapUiScale(clamped)
    return if (abs(clamped - snapped) <= 0.015f) {
        snapped
    } else {
        (clamped * 100f).roundToInt() / 100f
    }
}

object DesktopDisplayScale {

    private const val PROCESS_TIMEOUT_MS = 1500L
    private const val NATIVE_DPI_THRESHOLD = 1.02f
    private const val STANDARD_DPI = 96f

    private val XRDB_DPI_REGEX = Regex("""(?im)^\s*Xft\.dpi\s*:\s*([0-9]+(?:\.[0-9]+)?)\s*$""")
    private val GSETTINGS_UINT_REGEX = Regex("""\b(\d+)\b""")
    private val GSETTINGS_DOUBLE_REGEX = Regex("""([0-9]+(?:\.[0-9]+)?)""")
    private val KDE_FONT_DPI_REGEX = Regex("""(?im)^\s*forceFontDPI\s*=\s*([0-9]+(?:\.[0-9]+)?)\s*$""")
    private val KDE_SCALE_FACTOR_REGEX = Regex("""(?im)^\s*ScaleFactor\s*=\s*([0-9]+(?:\.[0-9]+)?)\s*$""")

    private data class OutputCandidate(
        val name: String,
        val physW: Int,
        val physH: Int,
        val logicalW: Int,
        val logicalH: Int,
        val logicalX: Int,
        val logicalY: Int,
        val scale: Float,
        val focused: Boolean,
    )

    fun detect(
        baseDensity: Float,
        monitorHint: DisplayMonitorHint? = null,
        osName: String = System.getProperty("os.name").orEmpty(),
        env: Map<String, String> = System.getenv(),
    ): DetectedDisplayScale {
        val safeBaseDensity = if (baseDensity.isFinite() && baseDensity > 0f) baseDensity else 1.0f
        val safeAwtScale = monitorHint?.awtScaleX?.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val nativeScale = maxOf(safeBaseDensity, safeAwtScale)

        if (!isLinuxOs(osName) || nativeScale > NATIVE_DPI_THRESHOLD) {
            return DetectedDisplayScale(
                additionalUiScale = 1.0f,
                effectiveSystemScale = (nativeScale * 100f).roundToInt() / 100f,
                source = "系统原生 DPI",
            )
        }

        resolveScaleFromEnv(env)?.let { return it }

        if (isWaylandSession(env)) {
            detectWaylandCompositorScale(monitorHint, env)?.let { return it }
        }

        runCommandStdout(listOf("xrdb", "-query"))?.let { xrdbOut ->
            parseXrdbScale(xrdbOut)?.let { return it }
        }

        val gsettingsScaling = runCommandStdout(listOf("gsettings", "get", "org.gnome.desktop.interface", "scaling-factor"))
        val gsettingsTextScaling = runCommandStdout(listOf("gsettings", "get", "org.gnome.desktop.interface", "text-scaling-factor"))
        if (gsettingsScaling != null || gsettingsTextScaling != null) {
            parseGSettingsScale(gsettingsScaling.orEmpty(), gsettingsTextScaling.orEmpty())?.let { return it }
        }

        val userHome = System.getProperty("user.home").orEmpty()
        if (userHome.isNotBlank()) {
            val kcmFontsText = runCatching { File(userHome, ".config/kcmfonts").takeIf { it.isFile }?.readText() }.getOrNull()
            val kdeGlobalsText = runCatching { File(userHome, ".config/kdeglobals").takeIf { it.isFile }?.readText() }.getOrNull()
            parseKdeConfigScale(kcmFontsText, kdeGlobalsText)?.let { return it }
        }

        val awtDpi = runCatching { Toolkit.getDefaultToolkit().screenResolution }.getOrDefault(0)
        if (awtDpi in 72..384) {
            val rawScale = awtDpi / STANDARD_DPI
            if (abs(rawScale - 1.0f) > 0.02f) {
                return DetectedDisplayScale(
                    additionalUiScale = normalizeAutoDetectedScale(rawScale),
                    effectiveSystemScale = (rawScale * 100f).roundToInt() / 100f,
                    source = "AWT DPI ($awtDpi)",
                )
            }
        }

        return DetectedDisplayScale(
            additionalUiScale = 1.0f,
            effectiveSystemScale = 1.0f,
            source = "默认 (100%)",
        )
    }

    internal fun resolveScaleFromEnv(env: Map<String, String>): DetectedDisplayScale? {
        val qtScale = env["QT_SCALE_FACTOR"]?.trim()?.toFloatOrNull()
        if (qtScale != null && qtScale.isFinite() && qtScale in 0.5f..4.0f && abs(qtScale - 1.0f) > 0.02f) {
            return DetectedDisplayScale(
                additionalUiScale = normalizeAutoDetectedScale(qtScale),
                effectiveSystemScale = (qtScale * 100f).roundToInt() / 100f,
                source = "环境变量 QT_SCALE_FACTOR",
            )
        }

        val gdkScale = env["GDK_SCALE"]?.trim()?.toFloatOrNull()
        val gdkDpiScale = env["GDK_DPI_SCALE"]?.trim()?.toFloatOrNull()
        if (gdkScale != null || gdkDpiScale != null) {
            val combined = (gdkScale ?: 1.0f) * (gdkDpiScale ?: 1.0f)
            if (combined.isFinite() && combined in 0.5f..4.0f && abs(combined - 1.0f) > 0.02f) {
                return DetectedDisplayScale(
                    additionalUiScale = normalizeAutoDetectedScale(combined),
                    effectiveSystemScale = (combined * 100f).roundToInt() / 100f,
                    source = "环境变量 GDK_SCALE",
                )
            }
        }

        return null
    }

    private fun detectWaylandCompositorScale(
        monitorHint: DisplayMonitorHint?,
        env: Map<String, String>,
    ): DetectedDisplayScale? {
        val desktop = env["XDG_CURRENT_DESKTOP"].orEmpty().lowercase(Locale.US)
        val sessionDesktop = env["XDG_SESSION_DESKTOP"].orEmpty().lowercase(Locale.US)
        val isNiri = !env["NIRI_SOCKET"].isNullOrBlank() || desktop.contains("niri") || sessionDesktop.contains("niri")
        val isHyprland = !env["HYPRLAND_INSTANCE_SIGNATURE"].isNullOrBlank() ||
            desktop.contains("hyprland") || sessionDesktop.contains("hyprland")
        val isSway = !env["SWAYSOCK"].isNullOrBlank() || desktop.contains("sway") || sessionDesktop.contains("sway")
        val isKde = desktop.contains("kde") || desktop.contains("plasma") ||
            sessionDesktop.contains("kde") || sessionDesktop.contains("plasma")

        if (isNiri) {
            val outputsJson = runCommandStdout(listOf("niri", "msg", "-j", "outputs"))
            if (!outputsJson.isNullOrBlank()) {
                val focusedJson = runCommandStdout(listOf("niri", "msg", "-j", "focused-output"))
                parseNiriOutputsScale(outputsJson, focusedJson, monitorHint)?.let { return it }
            }
        }
        if (isHyprland) {
            val monitorsJson = runCommandStdout(listOf("hyprctl", "monitors", "-j"))
            if (!monitorsJson.isNullOrBlank()) {
                parseHyprlandMonitorsScale(monitorsJson, monitorHint)?.let { return it }
            }
        }
        if (isSway) {
            val outputsJson = runCommandStdout(listOf("swaymsg", "-t", "get_outputs"))
            if (!outputsJson.isNullOrBlank()) {
                parseSwayOutputsScale(outputsJson, monitorHint)?.let { return it }
            }
        }
        if (isKde) {
            val kscreenJson = runCommandStdout(listOf("kscreen-doctor", "-j"))
            if (!kscreenJson.isNullOrBlank()) {
                parseKScreenDoctorScale(kscreenJson, monitorHint)?.let { return it }
            }
        }
        return null
    }

    internal fun parseNiriOutputsScale(
        outputsJson: String,
        focusedOutputJson: String?,
        monitorHint: DisplayMonitorHint?,
    ): DetectedDisplayScale? = runCatching {
        val root = JSONObject(outputsJson)
        val focusedName = focusedOutputJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { JSONObject(raw).optString("name", "").trim() }.getOrNull()
        }?.takeIf { it.isNotEmpty() }

        val candidates = mutableListOf<OutputCandidate>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            val name = obj.optString("name", key).ifBlank { key }
            val logical = obj.optJSONObject("logical") ?: continue
            val scale = logical.optDouble("scale", Double.NaN).toFloat()
            if (!scale.isFinite() || scale !in 0.5f..4.0f) continue

            val logicalW = logical.optInt("width", 0)
            val logicalH = logical.optInt("height", 0)
            val logicalX = logical.optInt("x", 0)
            val logicalY = logical.optInt("y", 0)
            val transform = logical.optString("transform", "")

            val modes = obj.optJSONArray("modes")
            val currentModeIdx = obj.optInt("current_mode", -1)
            val modeObj = if (modes != null && currentModeIdx in 0 until modes.length()) {
                modes.optJSONObject(currentModeIdx)
            } else {
                null
            }
            var physW = modeObj?.optInt("width", 0) ?: 0
            var physH = modeObj?.optInt("height", 0) ?: 0
            if (physW <= 0 || physH <= 0) {
                physW = (logicalW * scale).roundToInt()
                physH = (logicalH * scale).roundToInt()
            } else if (transform.contains("90") || transform.contains("270")) {
                val tmp = physW
                physW = physH
                physH = tmp
            }

            candidates.add(
                OutputCandidate(
                    name = name,
                    physW = physW,
                    physH = physH,
                    logicalW = logicalW,
                    logicalH = logicalH,
                    logicalX = logicalX,
                    logicalY = logicalY,
                    scale = scale,
                    focused = focusedName != null && name == focusedName,
                ),
            )
        }

        selectOutputCandidate(candidates, monitorHint, compositorLabel = "Niri")
    }.getOrNull()

    internal fun parseHyprlandMonitorsScale(
        monitorsJson: String,
        monitorHint: DisplayMonitorHint?,
    ): DetectedDisplayScale? = runCatching {
        val arr = JSONArray(monitorsJson)
        val candidates = mutableListOf<OutputCandidate>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").ifBlank { "Monitor-$i" }
            val scale = obj.optDouble("scale", Double.NaN).toFloat()
            if (!scale.isFinite() || scale !in 0.5f..4.0f) continue

            var physW = obj.optInt("width", 0)
            var physH = obj.optInt("height", 0)
            val transform = obj.optInt("transform", 0)
            if (transform % 2 == 1 && physW > 0 && physH > 0) {
                val tmp = physW
                physW = physH
                physH = tmp
            }
            val logicalW = if (physW > 0) (physW / scale).roundToInt() else 0
            val logicalH = if (physH > 0) (physH / scale).roundToInt() else 0
            val logicalX = obj.optInt("x", 0)
            val logicalY = obj.optInt("y", 0)
            val focused = obj.optBoolean("focused", false)

            candidates.add(
                OutputCandidate(
                    name = name,
                    physW = physW,
                    physH = physH,
                    logicalW = logicalW,
                    logicalH = logicalH,
                    logicalX = logicalX,
                    logicalY = logicalY,
                    scale = scale,
                    focused = focused,
                ),
            )
        }
        selectOutputCandidate(candidates, monitorHint, compositorLabel = "Hyprland")
    }.getOrNull()

    internal fun parseSwayOutputsScale(
        outputsJson: String,
        monitorHint: DisplayMonitorHint?,
    ): DetectedDisplayScale? = runCatching {
        val arr = JSONArray(outputsJson)
        val candidates = mutableListOf<OutputCandidate>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.optBoolean("active", true)) continue
            val name = obj.optString("name", "").ifBlank { "Output-$i" }
            val scale = obj.optDouble("scale", Double.NaN).toFloat()
            if (!scale.isFinite() || scale !in 0.5f..4.0f) continue

            val rect = obj.optJSONObject("rect")
            val logicalW = rect?.optInt("width", 0) ?: 0
            val logicalH = rect?.optInt("height", 0) ?: 0
            val logicalX = rect?.optInt("x", 0) ?: 0
            val logicalY = rect?.optInt("y", 0) ?: 0

            val modeObj = obj.optJSONObject("current_mode")
            var physW = modeObj?.optInt("width", 0) ?: 0
            var physH = modeObj?.optInt("height", 0) ?: 0
            val transform = obj.optString("transform", "")
            if (physW <= 0 || physH <= 0) {
                physW = (logicalW * scale).roundToInt()
                physH = (logicalH * scale).roundToInt()
            } else if (transform.contains("90") || transform.contains("270")) {
                val tmp = physW
                physW = physH
                physH = tmp
            }

            candidates.add(
                OutputCandidate(
                    name = name,
                    physW = physW,
                    physH = physH,
                    logicalW = logicalW,
                    logicalH = logicalH,
                    logicalX = logicalX,
                    logicalY = logicalY,
                    scale = scale,
                    focused = obj.optBoolean("focused", false),
                ),
            )
        }
        selectOutputCandidate(candidates, monitorHint, compositorLabel = "Sway")
    }.getOrNull()

    internal fun parseKScreenDoctorScale(
        json: String,
        monitorHint: DisplayMonitorHint?,
    ): DetectedDisplayScale? = runCatching {
        val root = JSONObject(json)
        val arr = root.optJSONArray("outputs") ?: return null
        val candidates = mutableListOf<OutputCandidate>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.optBoolean("enabled", true)) continue
            val name = obj.optString("name", "").ifBlank { "Output-$i" }
            val scale = obj.optDouble("scale", Double.NaN).toFloat()
            if (!scale.isFinite() || scale !in 0.5f..4.0f) continue

            val sizeObj = obj.optJSONObject("size")
            val posObj = obj.optJSONObject("pos")
            var physW = sizeObj?.optInt("width", 0) ?: 0
            var physH = sizeObj?.optInt("height", 0) ?: 0
            val rotation = obj.optInt("rotation", 1)
            if ((rotation == 2 || rotation == 8) && physW > 0 && physH > 0) {
                val tmp = physW
                physW = physH
                physH = tmp
            }
            val logicalW = if (physW > 0) (physW / scale).roundToInt() else 0
            val logicalH = if (physH > 0) (physH / scale).roundToInt() else 0
            val logicalX = posObj?.optInt("x", 0) ?: 0
            val logicalY = posObj?.optInt("y", 0) ?: 0

            candidates.add(
                OutputCandidate(
                    name = name,
                    physW = physW,
                    physH = physH,
                    logicalW = logicalW,
                    logicalH = logicalH,
                    logicalX = logicalX,
                    logicalY = logicalY,
                    scale = scale,
                    focused = obj.optBoolean("primary", false),
                ),
            )
        }
        selectOutputCandidate(candidates, monitorHint, compositorLabel = "KDE")
    }.getOrNull()

    private fun selectOutputCandidate(
        candidates: List<OutputCandidate>,
        monitorHint: DisplayMonitorHint?,
        compositorLabel: String,
    ): DetectedDisplayScale? {
        if (candidates.isEmpty()) return null

        if (monitorHint != null && monitorHint.widthPx > 0 && monitorHint.heightPx > 0) {
            val logicalMatches = candidates.filter {
                it.scale > 1.05f && dimensionsMatch(monitorHint.widthPx, monitorHint.heightPx, it.logicalW, it.logicalH)
            }
            val physMatches = candidates.filter {
                dimensionsMatch(monitorHint.widthPx, monitorHint.heightPx, it.physW, it.physH)
            }

            if (logicalMatches.size == 1 && physMatches.isEmpty()) {
                val matched = logicalMatches.first()
                return DetectedDisplayScale(
                    additionalUiScale = 1.0f,
                    effectiveSystemScale = (matched.scale * 100f).roundToInt() / 100f,
                    source = "$compositorLabel (${matched.name} · 合成器已缩放)",
                )
            }
            if (physMatches.size == 1 && logicalMatches.isEmpty()) {
                val matched = physMatches.first()
                return DetectedDisplayScale(
                    additionalUiScale = normalizeAutoDetectedScale(matched.scale),
                    effectiveSystemScale = (matched.scale * 100f).roundToInt() / 100f,
                    source = "$compositorLabel (${matched.name})",
                )
            }
            val combinedMatches = (physMatches + logicalMatches).distinctBy { it.name }
            if (combinedMatches.isNotEmpty()) {
                val picked = combinedMatches.firstOrNull { it.focused }
                    ?: combinedMatches.firstOrNull { it.logicalX == 0 && it.logicalY == 0 }
                    ?: combinedMatches.first()
                return buildCandidateResult(picked, monitorHint, compositorLabel)
            }
        }

        val picked = candidates.firstOrNull { it.focused }
            ?: candidates.firstOrNull { it.logicalX == 0 && it.logicalY == 0 }
            ?: candidates.first()
        return buildCandidateResult(picked, monitorHint, compositorLabel)
    }

    private fun buildCandidateResult(
        candidate: OutputCandidate,
        monitorHint: DisplayMonitorHint?,
        compositorLabel: String,
    ): DetectedDisplayScale {
        val compositorScaled = monitorHint != null &&
            candidate.scale > 1.05f &&
            dimensionsMatch(monitorHint.widthPx, monitorHint.heightPx, candidate.logicalW, candidate.logicalH) &&
            !dimensionsMatch(monitorHint.widthPx, monitorHint.heightPx, candidate.physW, candidate.physH)

        return if (compositorScaled) {
            DetectedDisplayScale(
                additionalUiScale = 1.0f,
                effectiveSystemScale = (candidate.scale * 100f).roundToInt() / 100f,
                source = "$compositorLabel (${candidate.name} · 合成器已缩放)",
            )
        } else {
            DetectedDisplayScale(
                additionalUiScale = normalizeAutoDetectedScale(candidate.scale),
                effectiveSystemScale = (candidate.scale * 100f).roundToInt() / 100f,
                source = "$compositorLabel (${candidate.name})",
            )
        }
    }

    private fun dimensionsMatch(w1: Int, h1: Int, w2: Int, h2: Int): Boolean {
        if (w1 <= 0 || h1 <= 0 || w2 <= 0 || h2 <= 0) return false
        return abs(w1 - w2) <= maxOf(16, (w2 * 0.08f).roundToInt()) &&
            abs(h1 - h2) <= maxOf(16, (h2 * 0.08f).roundToInt())
    }

    internal fun parseXrdbScale(xrdbOutput: String): DetectedDisplayScale? {
        val match = XRDB_DPI_REGEX.find(xrdbOutput) ?: return null
        val dpi = match.groupValues.getOrNull(1)?.toFloatOrNull() ?: return null
        if (!dpi.isFinite() || dpi !in 72f..384f) return null
        val rawScale = dpi / STANDARD_DPI
        if (abs(rawScale - 1.0f) <= 0.02f) return null
        return DetectedDisplayScale(
            additionalUiScale = normalizeAutoDetectedScale(rawScale),
            effectiveSystemScale = (rawScale * 100f).roundToInt() / 100f,
            source = "Xft.dpi (${dpi.roundToInt()})",
        )
    }

    internal fun parseGSettingsScale(
        scalingFactorOut: String,
        textScalingOut: String,
    ): DetectedDisplayScale? {
        val intScale = GSETTINGS_UINT_REGEX.find(scalingFactorOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 1..4 } ?: 1
        val textScale = GSETTINGS_DOUBLE_REGEX.find(textScalingOut)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?.takeIf { it.isFinite() && it in 0.5f..3.0f } ?: 1.0f

        val combined = intScale * textScale
        if (abs(combined - 1.0f) <= 0.02f) return null
        return DetectedDisplayScale(
            additionalUiScale = normalizeAutoDetectedScale(combined),
            effectiveSystemScale = (combined * 100f).roundToInt() / 100f,
            source = "GNOME gsettings",
        )
    }

    internal fun parseKdeConfigScale(
        kcmFontsText: String?,
        kdeGlobalsText: String?,
    ): DetectedDisplayScale? {
        val scaleFactor = kdeGlobalsText?.let { text ->
            KDE_SCALE_FACTOR_REGEX.find(text)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        }?.takeIf { it.isFinite() && it in 0.5f..4.0f && abs(it - 1.0f) > 0.02f }
        if (scaleFactor != null) {
            return DetectedDisplayScale(
                additionalUiScale = normalizeAutoDetectedScale(scaleFactor),
                effectiveSystemScale = (scaleFactor * 100f).roundToInt() / 100f,
                source = "KDE ScaleFactor",
            )
        }

        val fontDpi = kcmFontsText?.let { text ->
            KDE_FONT_DPI_REGEX.find(text)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        }?.takeIf { it.isFinite() && it in 72f..384f }
        if (fontDpi != null) {
            val rawScale = fontDpi / STANDARD_DPI
            if (abs(rawScale - 1.0f) > 0.02f) {
                return DetectedDisplayScale(
                    additionalUiScale = normalizeAutoDetectedScale(rawScale),
                    effectiveSystemScale = (rawScale * 100f).roundToInt() / 100f,
                    source = "KDE DPI (${fontDpi.roundToInt()})",
                )
            }
        }
        return null
    }

    private fun isLinuxOs(osName: String): Boolean {
        val lower = osName.lowercase(Locale.US)
        return lower.contains("linux") || lower.contains("nix")
    }

    private fun isWaylandSession(env: Map<String, String>): Boolean {
        val waylandDisplay = env["WAYLAND_DISPLAY"]?.trim().orEmpty()
        val sessionType = env["XDG_SESSION_TYPE"]?.trim().orEmpty()
        return waylandDisplay.isNotEmpty() || sessionType.equals("wayland", ignoreCase = true)
    }

    private fun runCommandStdout(cmd: List<String>): String? = runCatching {
        val proc = ProcessBuilder(cmd)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val stdoutFuture = CompletableFuture.supplyAsync {
            proc.inputStream.use { String(it.readBytes(), StandardCharsets.UTF_8) }
        }
        val finished = proc.waitFor(PROCESS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        if (!finished) {
            proc.destroyForcibly()
            stdoutFuture.cancel(true)
            return null
        }
        if (proc.exitValue() != 0) {
            stdoutFuture.cancel(true)
            return null
        }
        stdoutFuture.get(500L, TimeUnit.MILLISECONDS)
    }.getOrNull()
}

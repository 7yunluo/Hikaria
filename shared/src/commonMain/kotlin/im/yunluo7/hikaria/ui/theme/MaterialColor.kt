// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import im.yunluo7.hikaria.protocol.BoundedLruCache
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** 一条 M3 色调调色板：按 tone（0..100，等于 CIE L*）取色。 */
@Stable
fun interface TonalPalette {
    fun tone(tone: Int): Int
}

/**
 * 由色相与彩度生成的调色板。
 *
 * tone 就是明度（CIE L*），彩度超出 sRGB 色域时自动降低，保证每个 tone 都能落到实色。
 */
@Stable
class GeneratedPalette(private val hue: Float, private val chroma: Float) : TonalPalette {

    // All valid opaque ARGB values have alpha 0xFF (non-zero), so 0 is a lock-free uncached sentinel.
    private val cache = IntArray(101)

    override fun tone(tone: Int): Int {
        val key = tone.coerceIn(0, 100)
        val cached = cache[key]
        if (cached != 0) return cached
        val computed = ColorMath.argb(key.toDouble(), chroma.toDouble(), hue.toDouble())
        cache[key] = computed
        return computed
    }
}

/**
 * M3 配色方案。
 *
 * @param dark 这份方案是深色还是浅色
 */
@Immutable
data class MaterialScheme(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val onTertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val surface: Int,
    val surfaceContainerLowest: Int,
    val surfaceContainerLow: Int,
    val surfaceContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val onSurface: Int,
    val surfaceVariant: Int,
    val onSurfaceVariant: Int,
    val outline: Int,
    val outlineVariant: Int,
    val inverseSurface: Int,
    val inverseOnSurface: Int,
    val dark: Boolean,
)

/** 从种子色生成 M3 配色。 */
object MaterialSchemes {

    private const val MAX_SCHEME_CACHE_SIZE = 64
    private val tonalSpotCache = BoundedLruCache<Long, MaterialScheme>(MAX_SCHEME_CACHE_SIZE)

    internal fun trimCaches(aggressive: Boolean) {
        tonalSpotCache.trim(aggressive)
    }

    /**
     * Material You 默认的 tonal spot 方案：主色沿用种子色的色相、彩度封顶 [PRIMARY_CHROMA]，
     * 次色降彩度，第三色旋转 +60°，中性色带一点点主色倾向。彩度极低的种子（灰）直接给无彩配色。
     */
    fun tonalSpot(seed: Int, dark: Boolean): MaterialScheme {
        val cacheKey = (seed.toLong() shl 1) or (if (dark) 1L else 0L)
        return tonalSpotCache.getOrPut(cacheKey) {
            val seedLch = ColorMath.lch(seed)
            val hue = seedLch[2].toFloat()
            val chroma = seedLch[1].toFloat()
            val primaryChroma = if (chroma < NEUTRAL_SEED_CHROMA) chroma else PRIMARY_CHROMA
            val tertiaryChroma = if (chroma < NEUTRAL_SEED_CHROMA) chroma else TERTIARY_CHROMA
            fromPalettes(
                primary = GeneratedPalette(hue, primaryChroma),
                secondary = GeneratedPalette(hue, SECONDARY_CHROMA),
                tertiary = GeneratedPalette((hue + 60f) % 360f, tertiaryChroma),
                neutral = GeneratedPalette(hue, NEUTRAL_CHROMA),
                neutralVariant = GeneratedPalette(hue, NEUTRAL_VARIANT_CHROMA),
                dark = dark,
            )
        }
    }

    /** 用五条调色板拼出配色，系统主题色这类现成调色板从这条进来。 */
    fun fromPalettes(
        primary: TonalPalette,
        secondary: TonalPalette,
        neutral: TonalPalette,
        neutralVariant: TonalPalette,
        dark: Boolean,
        tertiary: TonalPalette = secondary,
    ): MaterialScheme {
        val p = primary
        val s = secondary
        val t = tertiary
        val n = neutral
        val v = neutralVariant
        return if (dark) {
            MaterialScheme(
                primary = p.tone(80),
                onPrimary = p.tone(20),
                primaryContainer = p.tone(30),
                onPrimaryContainer = p.tone(90),
                secondary = s.tone(80),
                onSecondary = s.tone(20),
                secondaryContainer = s.tone(30),
                onSecondaryContainer = s.tone(90),
                tertiary = t.tone(80),
                onTertiary = t.tone(20),
                tertiaryContainer = t.tone(30),
                onTertiaryContainer = t.tone(90),
                surface = n.tone(10),
                surfaceContainerLowest = n.tone(4),
                surfaceContainerLow = n.tone(10),
                surfaceContainer = n.tone(12),
                surfaceContainerHigh = n.tone(17),
                surfaceContainerHighest = n.tone(22),
                onSurface = n.tone(90),
                surfaceVariant = v.tone(30),
                onSurfaceVariant = v.tone(80),
                outline = v.tone(60),
                outlineVariant = v.tone(30),
                inverseSurface = n.tone(90),
                inverseOnSurface = n.tone(20),
                dark = true,
            )
        } else {
            MaterialScheme(
                primary = p.tone(40),
                onPrimary = p.tone(100),
                primaryContainer = p.tone(90),
                onPrimaryContainer = p.tone(10),
                secondary = s.tone(40),
                onSecondary = s.tone(100),
                secondaryContainer = s.tone(90),
                onSecondaryContainer = s.tone(10),
                tertiary = t.tone(40),
                onTertiary = t.tone(100),
                tertiaryContainer = t.tone(90),
                onTertiaryContainer = t.tone(10),
                surface = n.tone(99),
                surfaceContainerLowest = n.tone(100),
                surfaceContainerLow = n.tone(96),
                surfaceContainer = n.tone(94),
                surfaceContainerHigh = n.tone(92),
                surfaceContainerHighest = n.tone(90),
                onSurface = n.tone(10),
                surfaceVariant = v.tone(90),
                onSurfaceVariant = v.tone(30),
                outline = v.tone(50),
                outlineVariant = v.tone(80),
                inverseSurface = n.tone(20),
                inverseOnSurface = n.tone(95),
                dark = false,
            )
        }
    }

    /** 取一组颜色里彩度最高的那个，用来当生成配色的种子。 */
    fun seedOf(colors: List<Int>): Int {
        if (colors.isEmpty()) return PaletteSeeds.DEFAULT
        var bestColor = colors[0]
        var bestChroma = ColorMath.chromaOf(bestColor)
        for (i in 1 until colors.size) {
            val candidate = colors[i]
            val chroma = ColorMath.chromaOf(candidate)
            if (chroma > bestChroma) {
                bestChroma = chroma
                bestColor = candidate
            }
        }
        return bestColor
    }

    private const val PRIMARY_CHROMA = 36f
    private const val SECONDARY_CHROMA = 16f
    private const val TERTIARY_CHROMA = 24f
    private const val NEUTRAL_CHROMA = 6f
    private const val NEUTRAL_VARIANT_CHROMA = 8f

    /** 低于这个彩度的种子色当灰色处理，直接给无彩配色。 */
    private const val NEUTRAL_SEED_CHROMA = 8f
}

/** 自选配色的预设种子色。 */
object PaletteSeeds {

    /** 默认种子色（Material 蓝）。 */
    const val DEFAULT = 0xFF4285F4.toInt()

    /** 色板里给的种子色，按色相从蓝到中性排。 */
    val presets: List<Int> = listOf(
        0xFF4285F4.toInt(),
        0xFF26A69A.toInt(),
        0xFF66BB6A.toInt(),
        0xFFC0CA33.toInt(),
        0xFFF9AB00.toInt(),
        0xFFEF6C00.toInt(),
        0xFFE53935.toInt(),
        0xFFEC407A.toInt(),
        0xFFAB47BC.toInt(),
        0xFF7E57C2.toInt(),
        0xFF8D6E63.toInt(),
        0xFF546E7A.toInt(),
    )
}

/** 颜色换算：sRGB ↔ CIE Lab ↔ LCh。 */
object ColorMath {

    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883
    private const val EPSILON = 216.0 / 24389.0
    private const val KAPPA = 24389.0 / 27.0
    private const val MAX_CHROMA = 150.0
    private const val GAMUT_STEPS = 20
    private val SRGB_TO_LINEAR_LUT: DoubleArray = DoubleArray(256) { i ->
        val v = i / 255.0
        if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** 颜色转 LCh：返回 [L*, C, h]。 */
    fun lch(argb: Int): DoubleArray {
        val r = SRGB_TO_LINEAR_LUT[(argb ushr 16) and 0xFF]
        val g = SRGB_TO_LINEAR_LUT[(argb ushr 8) and 0xFF]
        val b = SRGB_TO_LINEAR_LUT[argb and 0xFF]
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val fx = labF(x)
        val fy = labF(y)
        val fz = labF(z)
        val lightness = 116.0 * fy - 16.0
        val a = 500.0 * (fx - fy)
        val bb = 200.0 * (fy - fz)
        val chroma = sqrt(a * a + bb * bb)
        val hue = if (chroma < 0.01) 0.0 else Math.toDegrees(atan2(bb, a)).let { if (it < 0) it + 360.0 else it }
        return doubleArrayOf(lightness, chroma, hue)
    }

    internal fun chromaOf(argb: Int): Double {
        val r = SRGB_TO_LINEAR_LUT[(argb ushr 16) and 0xFF]
        val g = SRGB_TO_LINEAR_LUT[(argb ushr 8) and 0xFF]
        val b = SRGB_TO_LINEAR_LUT[argb and 0xFF]
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val fx = labF(x)
        val fy = labF(y)
        val fz = labF(z)
        val a = 500.0 * (fx - fy)
        val bb = 200.0 * (fy - fz)
        return sqrt(a * a + bb * bb)
    }

    /** LCh 转颜色，彩度放不下时逐级降到色域内。 */
    fun argb(lightness: Double, chroma: Double, hue: Double): Int {
        if (lightness <= 0.0) return 0xFF000000.toInt()
        if (lightness >= 100.0) return 0xFFFFFFFF.toInt()
        val rad = Math.toRadians(hue)
        val cosH = cos(rad)
        val sinH = sin(rad)
        val fy = (lightness + 16.0) / 116.0
        val y = YN * labFInverse(fy)
        val yR = -1.5371385 * y
        val yG = 1.8760108 * y
        val yB = -0.2040259 * y

        var c = chroma.coerceIn(0.0, MAX_CHROMA)
        if (!isChromaInGamut(c, cosH, sinH, fy, yR, yG, yB)) {
            var low = 0.0
            var high = c
            repeat(GAMUT_STEPS) {
                val mid = (low + high) * 0.5
                if (isChromaInGamut(mid, cosH, sinH, fy, yR, yG, yB)) low = mid else high = mid
            }
            c = low
        }
        val a = c * cosH
        val b = c * sinH
        val x = XN * labFInverse(fy + a / 500.0)
        val z = ZN * labFInverse(fy - b / 200.0)
        val rLin = 3.2404542 * x + yR - 0.4985314 * z
        val gLin = -0.9692660 * x + yG + 0.0415560 * z
        val bLin = 0.0556434 * x + yB + 1.0572252 * z
        return packScalar(rLin, gLin, bLin)
    }

    private fun isChromaInGamut(
        chroma: Double,
        cosH: Double,
        sinH: Double,
        fy: Double,
        yR: Double,
        yG: Double,
        yB: Double,
    ): Boolean {
        val x = XN * labFInverse(fy + (chroma * cosH) / 500.0)
        val z = ZN * labFInverse(fy - (chroma * sinH) / 200.0)
        val r = 3.2404542 * x + yR - 0.4985314 * z
        if (r < -0.0005 || r > 1.0005) return false
        val g = -0.9692660 * x + yG + 0.0415560 * z
        if (g < -0.0005 || g > 1.0005) return false
        val b = 0.0556434 * x + yB + 1.0572252 * z
        return b >= -0.0005 && b <= 1.0005
    }

    private fun packScalar(rLin: Double, gLin: Double, bLin: Double): Int {
        val r = Math.round(toSrgb(rLin.coerceIn(0.0, 1.0)) * 255.0).toInt().coerceIn(0, 255)
        val g = Math.round(toSrgb(gLin.coerceIn(0.0, 1.0)) * 255.0).toInt().coerceIn(0, 255)
        val b = Math.round(toSrgb(bLin.coerceIn(0.0, 1.0)) * 255.0).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun labF(value: Double): Double =
        if (value > EPSILON) cbrt(value) else (KAPPA * value + 16.0) / 116.0

    private fun labFInverse(value: Double): Double {
        val cube = value * value * value
        return if (cube > EPSILON) cube else (116.0 * value - 16.0) / KAPPA
    }

    private fun toSrgb(value: Double): Double =
        if (value <= 0.0031308) value * 12.92 else 1.055 * value.pow(1.0 / 2.4) - 0.055
}

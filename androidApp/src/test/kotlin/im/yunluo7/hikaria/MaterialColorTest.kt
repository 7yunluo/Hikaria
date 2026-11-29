// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.luminance
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import im.yunluo7.hikaria.ui.theme.miuixColorsFromMaterial
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialColorTest {

    @Test
    fun tonalSpotGeneratesDistinctLightAndDarkSchemes() {
        val light = MaterialSchemes.tonalSpot(PaletteSeeds.DEFAULT, dark = false)
        val dark = MaterialSchemes.tonalSpot(PaletteSeeds.DEFAULT, dark = true)

        assertNotEquals(light.surface, dark.surface)
        assertNotEquals(light.primary, dark.primary)
        assertTrue(!light.dark)
        assertTrue(dark.dark)
        assertTrue((light.primary ushr 24) == 0xFF)
        assertTrue((dark.surface ushr 24) == 0xFF)
    }

    @Test
    fun neutralSeedProducesOpaqueScheme() {
        val neutral = MaterialSchemes.tonalSpot(0xFF808080.toInt(), dark = false)
        assertTrue((neutral.primary ushr 24) == 0xFF)
        assertTrue((neutral.surfaceContainer ushr 24) == 0xFF)
    }

    @Test
    fun miuixColorsFromMaterialProvidesReadableDarkAndLightTokens() {
        val darkColors = miuixColorsFromMaterial(MaterialSchemes.tonalSpot(PaletteSeeds.DEFAULT, dark = true))
        val lightColors = miuixColorsFromMaterial(MaterialSchemes.tonalSpot(PaletteSeeds.DEFAULT, dark = false))

        assertTrue(darkColors.background.luminance() < 0.2f)
        assertTrue(darkColors.onBackground.luminance() > 0.5f)
        assertTrue(darkColors.onSurface.luminance() > 0.5f)
        assertTrue(darkColors.secondary.luminance() < 0.2f)
        assertTrue(darkColors.onSecondary.luminance() > 0.5f)
        assertTrue(darkColors.primary.luminance() > darkColors.onPrimary.luminance())

        assertTrue(lightColors.background.luminance() > 0.8f)
        assertTrue(lightColors.onBackground.luminance() < 0.2f)
        assertTrue(lightColors.secondary.luminance() > 0.5f)
        assertTrue(lightColors.onSecondary.luminance() > lightColors.secondary.luminance())
    }
}

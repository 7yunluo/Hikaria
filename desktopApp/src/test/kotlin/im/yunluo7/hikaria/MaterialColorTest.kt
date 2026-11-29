// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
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
}

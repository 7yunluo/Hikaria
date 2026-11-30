// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.animation.DissolveParticleBatch
import im.yunluo7.hikaria.ui.animation.MessageDissolveSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageDissolveTransitionTest {
    @Test
    fun `fromPixels filters transparent pixels and normalizes uvX to content bounds`() {
        // 10x2 画布，仅 x in 2..7 范围不透明
        val width = 10
        val height = 2
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 2..7) {
                pixels[y * width + x] = 0xFF336699.toInt()
            }
        }

        val batch = DissolveParticleBatch.fromPixels(
            pixels = pixels,
            width = width,
            height = height,
            originX = 100f,
            originY = 200f,
            density = 1f,
            maxParticles = 100,
            seed = 0.5f,
        )
        assertNotNull(batch)
        assertEquals(12, batch.particleCount)
        assertEquals(0f, batch.uvX.min())
        assertEquals(1f, batch.uvX.max())
        assertEquals(102f, batch.posX.min())
        assertEquals(107f, batch.posX.max())
        assertEquals(200f, batch.posY.min())
        assertEquals(201f, batch.posY.max())
    }

    @Test
    fun `fromPixels returns null for fully transparent bitmap`() {
        val pixels = IntArray(16) { 0x05FFFFFF }
        val batch = DissolveParticleBatch.fromPixels(
            pixels = pixels,
            width = 4,
            height = 4,
            originX = 0f,
            originY = 0f,
            density = 1f,
        )
        assertNull(batch)
    }

    @Test
    fun `step activates left particles before right particles and drifts upward`() {
        val width = 20
        val height = 1
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        val batch = DissolveParticleBatch.fromPixels(
            pixels = pixels,
            width = width,
            height = height,
            originX = 0f,
            originY = 0f,
            density = 1f,
            maxParticles = 100,
            seed = 0.25f,
        )
        assertNotNull(batch)
        assertTrue(batch.particleCount >= 2)
        val leftLifeBefore = batch.life[0]
        val rightLifeBefore = batch.life[batch.particleCount - 1]

        // 仅推进 0.05s（乘以 TIME_SCALE=1.15 后 simTime=0.0575）：
        // 左侧 uvX=0 已进入激活窗口 (0.1 + 0.0575 > 0)，右侧 uvX=1 尚未激活 (0.1 + 0.0575 - 0.6 < 0)
        batch.step(0.05f)
        assertTrue(batch.life[0] < leftLifeBefore)
        assertEquals(rightLifeBefore, batch.life[batch.particleCount - 1])

        // 持续步进直到全部粒子自然耗尽与死亡
        var totalElapsed = 0.05f
        while (!batch.isFinished && totalElapsed < 5f) {
            batch.step(0.03f)
            totalElapsed += 0.03f
        }
        assertTrue(batch.isFinished)
        assertEquals(0, batch.aliveParticleCount)
        assertTrue(batch.simTime <= MessageDissolveSpec.LONGEVITY + MessageDissolveSpec.DEAD_EXTRA_TIME + 0.2f)
    }
}

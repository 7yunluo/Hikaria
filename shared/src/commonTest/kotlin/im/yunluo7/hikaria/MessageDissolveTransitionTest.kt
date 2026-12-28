// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.animation.DissolveParticleBatch
import im.yunluo7.hikaria.ui.animation.MessageDissolveController
import im.yunluo7.hikaria.ui.animation.MessageDissolveSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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

    @Test
    fun `controller reports unregistered host invisible and tracks dissolvingKeys through completion and cancel`() = runBlocking {
        val controller = MessageDissolveController()
        assertFalse(controller.hasVisibleHost("missing-key"))
        assertFalse(controller.isDissolving("missing-key"))

        var wasDissolvingDuringBeforeCapture = false
        var committed = 0
        controller.dissolveAndCommit(
            stableKeys = listOf("msg-1"),
            density = 1f,
            beforeCapture = {
                wasDissolvingDuringBeforeCapture = controller.isDissolving("msg-1")
            },
            onCommitDelete = { committed++ },
        )
        assertTrue(wasDissolvingDuringBeforeCapture)
        assertFalse(controller.isDissolving("msg-1"))
        assertEquals(1, committed)

        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var cancelledCommit = 0
        val job = launch {
            controller.dissolveAndCommit(
                stableKeys = listOf("msg-2"),
                density = 1f,
                beforeCapture = {
                    started.complete(Unit)
                    gate.await()
                },
                onCommitDelete = { cancelledCommit++ },
            )
        }
        started.await()
        assertTrue(controller.isDissolving("msg-2"))
        job.cancel(CancellationException("room disposed"))
        job.join()
        assertFalse(controller.isDissolving("msg-2"))
        assertEquals(1, cancelledCommit)
    }

    @Test
    fun `translate shifts positions and active vertices while skipping cleared particles`() {
        val pixels = IntArray(4) { 0xFFFFFFFF.toInt() }
        val batch = DissolveParticleBatch.fromPixels(
            pixels = pixels,
            width = 4,
            height = 1,
            originX = 10f,
            originY = 20f,
            density = 1f,
            maxParticles = 16,
            seed = 0.5f,
        )
        assertNotNull(batch)
        assertEquals(4, batch.particleCount)

        // 标记第 0 个粒子为已清理以验证 translate 跳过其顶点缓冲
        batch.cleared[0] = true
        val clearedBeforeX = batch.vertexPositions[0]
        val clearedBeforeY = batch.vertexPositions[1]
        val activeIdx = 1
        val posXBefore = batch.posX[activeIdx]
        val posYBefore = batch.posY[activeIdx]
        val vtxBase = activeIdx * 12
        val vtxXBefore = batch.vertexPositions[vtxBase]
        val vtxYBefore = batch.vertexPositions[vtxBase + 1]

        batch.translate(15f, -7f)

        assertEquals(posXBefore + 15f, batch.posX[activeIdx])
        assertEquals(posYBefore - 7f, batch.posY[activeIdx])
        assertEquals(vtxXBefore + 15f, batch.vertexPositions[vtxBase])
        assertEquals(vtxYBefore - 7f, batch.vertexPositions[vtxBase + 1])
        assertEquals(clearedBeforeX, batch.vertexPositions[0])
        assertEquals(clearedBeforeY, batch.vertexPositions[1])
    }

    @Test
    fun `replacement reveal honors token checks and skips offscreen dissolves`() = runBlocking {
        val controller = MessageDissolveController()
        controller.registerReplacementReveal("notice-1")
        assertTrue(controller.isRevealingReplacement("notice-1"))
        val firstToken = controller.revealingNoticeKeys["notice-1"]
        assertNotNull(firstToken)

        controller.registerReplacementReveal("notice-1")
        val secondToken = controller.revealingNoticeKeys["notice-1"]
        assertNotNull(secondToken)
        assertTrue(secondToken != firstToken)

        // 过期 token 不应误清除最新登记的 reveal
        controller.clearReplacementReveal("notice-1", firstToken)
        assertTrue(controller.isRevealingReplacement("notice-1"))

        controller.clearReplacementReveal("notice-1", secondToken)
        assertFalse(controller.isRevealingReplacement("notice-1"))

        // 不可见宿主（无截图批次）不应登记 replacementRevealKey，避免提示条延迟出现
        var committed = false
        controller.dissolveAndCommit(
            stableKeys = listOf("missing-host"),
            density = 1f,
            replacementRevealKey = "notice-offscreen",
            onCommitDelete = { committed = true },
        )
        assertTrue(committed)
        assertFalse(controller.isRevealingReplacement("notice-offscreen"))
    }
}

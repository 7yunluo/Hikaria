// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.VertexMode

private val desktopDissolvePaint: Paint by lazy(LazyThreadSafetyMode.NONE) {
    Paint().apply {
        color = 0xFFFFFFFF.toInt()
        isAntiAlias = false
    }
}

actual fun DrawScope.drawDissolveParticleBatch(batch: DissolveParticleBatch) {
    if (batch.vertexCount <= 0 || batch.aliveParticleCount <= 0) return
    drawContext.canvas.skiaCanvas.drawVertices(
        VertexMode.TRIANGLES,
        batch.vertexPositions,
        batch.vertexColors,
        null,
        null,
        BlendMode.MODULATE,
        desktopDissolvePaint,
    )
}

internal actual fun releaseCapturedDissolveBitmap(bitmap: ImageBitmap) {
    runCatching {
        val skiaBitmap = bitmap.asSkiaBitmap()
        if (!skiaBitmap.isClosed) {
            skiaBitmap.close()
        }
    }
}

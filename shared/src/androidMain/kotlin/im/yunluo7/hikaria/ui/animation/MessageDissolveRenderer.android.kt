// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

private val androidDissolvePaint: AndroidPaint by lazy(LazyThreadSafetyMode.NONE) {
    AndroidPaint().apply {
        color = 0xFFFFFFFF.toInt()
        isAntiAlias = false
    }
}

actual fun DrawScope.drawDissolveParticleBatch(batch: DissolveParticleBatch) {
    if (batch.vertexCount <= 0 || batch.aliveParticleCount <= 0) return
    drawContext.canvas.nativeCanvas.drawVertices(
        AndroidCanvas.VertexMode.TRIANGLES,
        batch.vertexCount * 2,
        batch.vertexPositions,
        0,
        null,
        0,
        batch.vertexColors,
        0,
        null,
        0,
        0,
        androidDissolvePaint,
    )
}

internal actual fun releaseCapturedDissolveBitmap(bitmap: ImageBitmap) {
    runCatching {
        val androidBitmap = bitmap.asAndroidBitmap()
        if (!androidBitmap.isRecycled) {
            androidBitmap.recycle()
        }
    }
}

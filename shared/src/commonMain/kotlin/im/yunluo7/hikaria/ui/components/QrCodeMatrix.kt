// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.floor

class QrCodeMatrix(
    val size: Int,
    private val modules: BooleanArray,
) {
    init {
        require(size > 0 && modules.size == size * size) {
            "Invalid QR matrix dimensions: size=$size, modules=${modules.size}"
        }
    }

    operator fun get(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) return false
        return modules[y * size + x]
    }
}

object QrCodeEncoder {
    fun encode(content: String): QrCodeMatrix? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 0,
            )
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            if (width <= 0 || width != height) return null
            val modules = BooleanArray(width * height)
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    modules[rowOffset + x] = bitMatrix.get(x, y)
                }
            }
            QrCodeMatrix(size = width, modules = modules)
        }.getOrNull()
    }
}

@Composable
fun QrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    quietZoneModules: Int = 4,
    darkColor: Color = Color.Black,
    lightColor: Color = Color.White,
) {
    val matrix = remember(content) { QrCodeEncoder.encode(content) }
    Canvas(modifier = modifier.background(lightColor)) {
        drawRect(color = lightColor)
        if (matrix == null) return@Canvas
        val totalModules = matrix.size + quietZoneModules * 2
        val sidePx = minOf(size.width, size.height)
        val modulePx = floor(sidePx / totalModules.toFloat()).coerceAtLeast(1f)
        val renderedSide = modulePx * totalModules
        val originX = (size.width - renderedSide) / 2f
        val originY = (size.height - renderedSide) / 2f
        val cellSize = Size(modulePx, modulePx)
        for (y in 0 until matrix.size) {
            val top = originY + (y + quietZoneModules) * modulePx
            for (x in 0 until matrix.size) {
                if (matrix[x, y]) {
                    drawRect(
                        color = darkColor,
                        topLeft = Offset(originX + (x + quietZoneModules) * modulePx, top),
                        size = cellSize,
                    )
                }
            }
        }
    }
}

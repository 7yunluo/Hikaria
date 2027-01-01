// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.protocol.ComposerFormatAction

object ComposerFormatIcons {

    fun iconFor(action: ComposerFormatAction): ImageVector = when (action) {
        ComposerFormatAction.BOLD -> Bold
        ComposerFormatAction.ITALIC -> Italic
        ComposerFormatAction.UNDERLINE -> Underline
        ComposerFormatAction.STRIKETHROUGH -> Strikethrough
        ComposerFormatAction.QUOTE -> QuoteIcon
        ComposerFormatAction.MONOSPACE -> Monospace
        ComposerFormatAction.SPOILER -> Spoiler
        ComposerFormatAction.HIGHLIGHT -> Highlight
        ComposerFormatAction.MATH -> MathFormula
        ComposerFormatAction.LINK -> Link
        ComposerFormatAction.CLEAR_FORMATTING -> ClearFormatting
    }

    val FormatMenu: ImageVector by lazy {
        ImageVector.Builder("FormatMenu", 24.dp, 24.dp, 24f, 24f).apply {
            // Clean "Aa" text formatting icon
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 18.5f)
                lineTo(8.5f, 5.5f)
                lineTo(13.5f, 18.5f)
                moveTo(5.3f, 14.2f)
                lineTo(11.7f, 14.2f)
                // Lowercase 'a'
                moveTo(15.2f, 12.2f)
                curveTo(16.0f, 11.2f, 17.6f, 10.9f, 18.8f, 11.5f)
                curveTo(19.6f, 11.9f, 20.0f, 12.7f, 20.0f, 13.8f)
                lineTo(20.0f, 18.5f)
                moveTo(20.0f, 15.2f)
                curveTo(18.6f, 14.7f, 15.4f, 14.8f, 15.2f, 16.8f)
                curveTo(15.1f, 18.1f, 16.4f, 18.8f, 17.8f, 18.5f)
                curveTo(18.8f, 18.3f, 19.6f, 17.6f, 20.0f, 16.8f)
            }
        }.build()
    }

    val Bold: ImageVector by lazy {
        ImageVector.Builder("FormatBold", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 5f)
                horizontalLineTo(13.2f)
                curveTo(15.3f, 5f, 16.8f, 6.4f, 16.8f, 8.3f)
                curveTo(16.8f, 10.1f, 15.4f, 11.5f, 13.3f, 11.6f)
                horizontalLineTo(7f)
                close()
                moveTo(7f, 11.6f)
                horizontalLineTo(14.2f)
                curveTo(16.5f, 11.6f, 18f, 13.1f, 18f, 15.3f)
                curveTo(18f, 17.5f, 16.4f, 19f, 14.0f, 19f)
                horizontalLineTo(7f)
                close()
            }
        }.build()
    }

    val Italic: ImageVector by lazy {
        ImageVector.Builder("FormatItalic", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.5f, 5f)
                horizontalLineTo(17.5f)
                moveTo(6.5f, 19f)
                horizontalLineTo(13.5f)
                moveTo(14.2f, 5f)
                lineTo(9.8f, 19f)
            }
        }.build()
    }

    val Underline: ImageVector by lazy {
        ImageVector.Builder("FormatUnderline", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 4.8f)
                verticalLineTo(10.8f)
                curveTo(7f, 13.7f, 9.2f, 15.8f, 12f, 15.8f)
                curveTo(14.8f, 15.8f, 17f, 13.7f, 17f, 10.8f)
                verticalLineTo(4.8f)
                moveTo(5.5f, 19.5f)
                horizontalLineTo(18.5f)
            }
        }.build()
    }

    val Strikethrough: ImageVector by lazy {
        ImageVector.Builder("FormatStrikethrough", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.5f, 7.6f)
                curveTo(16.0f, 5.8f, 14.2f, 4.8f, 11.8f, 4.8f)
                curveTo(9.2f, 4.8f, 7.4f, 6.1f, 7.4f, 8.0f)
                curveTo(7.4f, 9.6f, 8.5f, 10.5f, 10.6f, 11.1f)
                moveTo(13.8f, 12.6f)
                curveTo(15.7f, 13.3f, 16.8f, 14.3f, 16.8f, 16.0f)
                curveTo(16.8f, 18.0f, 14.9f, 19.2f, 12.0f, 19.2f)
                curveTo(9.4f, 19.2f, 7.6f, 18.1f, 7.1f, 16.3f)
                moveTo(4.5f, 12f)
                horizontalLineTo(19.5f)
            }
        }.build()
    }

    val Monospace: ImageVector by lazy {
        ImageVector.Builder("FormatMonospace", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 7.5f)
                lineTo(4.0f, 12f)
                lineTo(8.5f, 16.5f)
                moveTo(15.5f, 7.5f)
                lineTo(20.0f, 12f)
                lineTo(15.5f, 16.5f)
                moveTo(13.5f, 5.5f)
                lineTo(10.5f, 18.5f)
            }
        }.build()
    }

    val Spoiler: ImageVector by lazy {
        ImageVector.Builder("FormatSpoiler", 24.dp, 24.dp, 24f, 24f).apply {
            // Eye with slash (hidden / masked spoiler)
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 12f)
                curveTo(5.6f, 8.2f, 8.6f, 6.5f, 12f, 6.5f)
                curveTo(15.4f, 6.5f, 18.4f, 8.2f, 20.5f, 12f)
                curveTo(18.4f, 15.8f, 15.4f, 17.5f, 12f, 17.5f)
                curveTo(8.6f, 17.5f, 5.6f, 15.8f, 3.5f, 12f)
                close()
                moveTo(4.5f, 4.5f)
                lineTo(19.5f, 19.5f)
            }
        }.build()
    }

    val Highlight: ImageVector by lazy {
        ImageVector.Builder("FormatHighlight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.5f, 4.5f)
                lineTo(19.5f, 9.5f)
                lineTo(10.2f, 18.8f)
                lineTo(5.2f, 18.8f)
                lineTo(5.2f, 13.8f)
                close()
                moveTo(4.0f, 20.5f)
                horizontalLineTo(20.0f)
            }
        }.build()
    }

    val MathFormula: ImageVector by lazy {
        ImageVector.Builder("FormatMathFormula", 24.dp, 24.dp, 24f, 24f).apply {
            // Sigma symbol Σ
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18.0f, 5.2f)
                horizontalLineTo(6.2f)
                lineTo(12.6f, 12.0f)
                lineTo(6.2f, 18.8f)
                horizontalLineTo(18.0f)
            }
        }.build()
    }

    val Link: ImageVector by lazy {
        ImageVector.Builder("FormatLink", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.2f, 13.8f)
                lineTo(13.8f, 10.2f)
                moveTo(8.5f, 15.5f)
                lineTo(6.8f, 17.2f)
                curveTo(5.4f, 18.6f, 3.2f, 16.4f, 4.6f, 15.0f)
                lineTo(7.4f, 12.2f)
                curveTo(8.6f, 11.0f, 10.5f, 11.1f, 11.6f, 12.2f)
                moveTo(15.5f, 8.5f)
                lineTo(17.2f, 6.8f)
                curveTo(18.6f, 5.4f, 20.8f, 7.6f, 19.4f, 9.0f)
                lineTo(16.6f, 11.8f)
                curveTo(15.4f, 13.0f, 13.5f, 12.9f, 12.4f, 11.8f)
            }
        }.build()
    }

    val ClearFormatting: ImageVector by lazy {
        ImageVector.Builder("FormatClear", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 5.5f)
                horizontalLineTo(18.5f)
                moveTo(12.8f, 5.5f)
                lineTo(10.2f, 18.5f)
                moveTo(4.5f, 4.5f)
                lineTo(19.5f, 19.5f)
            }
        }.build()
    }

    val Undo: ImageVector by lazy {
        ImageVector.Builder("ComposerUndo", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.0f, 7.0f)
                lineTo(4.5f, 11.0f)
                lineTo(9.0f, 15.0f)
                moveTo(5.2f, 11.0f)
                horizontalLineTo(14.5f)
                curveTo(17.5f, 11.0f, 19.5f, 13.0f, 19.5f, 15.5f)
                curveTo(19.5f, 17.5f, 18.0f, 19.0f, 15.8f, 19.0f)
                horizontalLineTo(12.0f)
            }
        }.build()
    }

    val Redo: ImageVector by lazy {
        ImageVector.Builder("ComposerRedo", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15.0f, 7.0f)
                lineTo(19.5f, 11.0f)
                lineTo(15.0f, 15.0f)
                moveTo(18.8f, 11.0f)
                horizontalLineTo(9.5f)
                curveTo(6.5f, 11.0f, 4.5f, 13.0f, 4.5f, 15.5f)
                curveTo(4.5f, 17.5f, 6.0f, 19.0f, 8.2f, 19.0f)
                horizontalLineTo(12.0f)
            }
        }.build()
    }

    val DeleteText: ImageVector by lazy {
        ImageVector.Builder("ComposerDeleteText", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 7.0f)
                horizontalLineTo(18.5f)
                moveTo(9.0f, 7.0f)
                verticalLineTo(5.2f)
                horizontalLineTo(15.0f)
                verticalLineTo(7.0f)
                moveTo(7.2f, 7.0f)
                lineTo(8.0f, 18.8f)
                horizontalLineTo(16.0f)
                lineTo(16.8f, 7.0f)
            }
        }.build()
    }
}

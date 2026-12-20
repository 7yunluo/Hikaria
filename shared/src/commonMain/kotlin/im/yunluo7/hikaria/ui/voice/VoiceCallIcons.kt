// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object VoiceCallIcons {
    val Phone: ImageVector by lazy {
        ImageVector.Builder("VoicePhone", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(6.62f, 10.79f)
                curveTo(8.06f, 13.62f, 10.38f, 15.94f, 13.21f, 17.38f)
                lineTo(15.41f, 15.18f)
                curveTo(15.69f, 14.90f, 16.08f, 14.82f, 16.43f, 14.93f)
                curveTo(17.55f, 15.30f, 18.75f, 15.50f, 20.00f, 15.50f)
                curveTo(20.55f, 15.50f, 21.00f, 15.95f, 21.00f, 16.50f)
                verticalLineTo(20.00f)
                curveTo(21.00f, 20.55f, 20.55f, 21.00f, 20.00f, 21.00f)
                curveTo(10.61f, 21.00f, 3.00f, 13.39f, 3.00f, 4.00f)
                curveTo(3.00f, 3.45f, 3.45f, 3.00f, 4.00f, 3.00f)
                horizontalLineTo(7.50f)
                curveTo(8.05f, 3.00f, 8.50f, 3.45f, 8.50f, 4.00f)
                curveTo(8.50f, 5.25f, 8.70f, 6.45f, 9.07f, 7.57f)
                curveTo(9.18f, 7.92f, 9.10f, 8.31f, 8.82f, 8.59f)
                lineTo(6.62f, 10.79f)
                close()
            }
        }.build()
    }

    val Hangup: ImageVector by lazy {
        ImageVector.Builder("VoiceHangup", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12.0f, 9.0f)
                curveTo(10.4f, 9.0f, 8.85f, 9.25f, 7.4f, 9.72f)
                verticalLineTo(12.82f)
                curveTo(7.4f, 13.21f, 7.17f, 13.56f, 6.84f, 13.72f)
                curveTo(5.86f, 14.21f, 4.97f, 14.84f, 4.17f, 15.57f)
                curveTo(3.99f, 15.75f, 3.74f, 15.85f, 3.47f, 15.85f)
                curveTo(3.2f, 15.85f, 2.95f, 15.74f, 2.77f, 15.56f)
                lineTo(0.29f, 13.08f)
                curveTo(0.11f, 12.90f, 0.0f, 12.65f, 0.0f, 12.38f)
                curveTo(0.0f, 12.11f, 0.11f, 11.86f, 0.29f, 11.68f)
                curveTo(3.34f, 8.77f, 7.46f, 7.0f, 12.0f, 7.0f)
                curveTo(16.54f, 7.0f, 20.66f, 8.77f, 23.71f, 11.68f)
                curveTo(23.89f, 11.86f, 24.0f, 12.11f, 24.0f, 12.38f)
                curveTo(24.0f, 12.65f, 23.89f, 12.90f, 23.71f, 13.08f)
                lineTo(21.23f, 15.56f)
                curveTo(21.05f, 15.74f, 20.80f, 15.85f, 20.53f, 15.85f)
                curveTo(20.26f, 15.85f, 20.01f, 15.75f, 19.83f, 15.57f)
                curveTo(19.03f, 14.83f, 18.13f, 14.21f, 17.15f, 13.72f)
                curveTo(16.82f, 13.56f, 16.59f, 13.21f, 16.59f, 12.82f)
                verticalLineTo(9.72f)
                curveTo(15.15f, 9.25f, 13.6f, 9.0f, 12.0f, 9.0f)
                close()
            }
        }.build()
    }

    val MicOn: ImageVector by lazy {
        ImageVector.Builder("VoiceMicOn", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 14f)
                curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
                verticalLineTo(11f)
                curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19f, 11f)
                curveTo(19f, 14.87f, 15.87f, 18f, 12f, 18f)
                curveTo(8.13f, 18f, 5f, 14.87f, 5f, 11f)
                moveTo(12f, 18f)
                verticalLineTo(21.5f)
                moveTo(8.5f, 21.5f)
                horizontalLineTo(15.5f)
            }
        }.build()
    }

    val MicOff: ImageVector by lazy {
        ImageVector.Builder("VoiceMicOff", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 2f)
                curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
                verticalLineTo(8.3f)
                lineTo(14.8f, 14.1f)
                curveTo(14.93f, 13.76f, 15f, 13.39f, 15f, 13f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
                moveTo(5f, 11f)
                curveTo(5f, 14.87f, 8.13f, 18f, 12f, 18f)
                curveTo(13.2f, 18f, 14.33f, 17.7f, 15.32f, 17.16f)
                moveTo(12f, 18f)
                verticalLineTo(21.5f)
                moveTo(8.5f, 21.5f)
                horizontalLineTo(15.5f)
            }
        }.build()
    }

    val SpeakerOn: ImageVector by lazy {
        ImageVector.Builder("VoiceSpeakerOn", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(3f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(4f)
                lineTo(7f, 9f)
                horizontalLineTo(3f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15.8f, 8.8f)
                curveTo(17.1f, 10.1f, 17.1f, 13.9f, 15.8f, 15.2f)
                moveTo(18.6f, 6.2f)
                curveTo(21.4f, 9.2f, 21.4f, 14.8f, 18.6f, 17.8f)
            }
        }.build()
    }

    val SpeakerOff: ImageVector by lazy {
        ImageVector.Builder("VoiceSpeakerOff", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(3f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(4f)
                lineTo(7f, 9f)
                horizontalLineTo(3f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(16f, 9.5f)
                curveTo(17f, 10.8f, 17f, 13.2f, 16f, 14.5f)
            }
        }.build()
    }

    val Bluetooth: ImageVector by lazy {
        ImageVector.Builder("VoiceBluetooth", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 7f)
                lineTo(17f, 17f)
                lineTo(12f, 21.5f)
                verticalLineTo(2.5f)
                lineTo(17f, 7f)
                lineTo(7f, 17f)
            }
        }.build()
    }

    val MinimizeFloating: ImageVector by lazy {
        ImageVector.Builder("VoiceMinimizeFloating", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14f, 10f)
                lineTo(20f, 4f)
                moveTo(14f, 10f)
                horizontalLineTo(18.5f)
                moveTo(14f, 10f)
                verticalLineTo(5.5f)
                moveTo(10f, 14f)
                lineTo(4f, 20f)
                moveTo(10f, 14f)
                horizontalLineTo(5.5f)
                moveTo(10f, 14f)
                verticalLineTo(18.5f)
            }
        }.build()
    }

    val ExpandFull: ImageVector by lazy {
        ImageVector.Builder("VoiceExpandFull", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(9f)
                moveTo(20f, 4f)
                lineTo(14f, 10f)
                moveTo(9f, 20f)
                horizontalLineTo(4f)
                verticalLineTo(15f)
                moveTo(4f, 20f)
                lineTo(10f, 14f)
            }
        }.build()
    }

    val Devices: ImageVector by lazy {
        ImageVector.Builder("VoiceDevices", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 7f)
                horizontalLineTo(20f)
                moveTo(4f, 12f)
                horizontalLineTo(20f)
                moveTo(4f, 17f)
                horizontalLineTo(13f)
                moveTo(17f, 16f)
                lineTo(19f, 18f)
                lineTo(21f, 16f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder("VoiceClose", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val GroupVoice: ImageVector by lazy {
        ImageVector.Builder("VoiceGroupWaves", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5.5f, 9f)
                verticalLineTo(15f)
                moveTo(9.8f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(14.2f, 7.5f)
                verticalLineTo(16.5f)
                moveTo(18.5f, 9.5f)
                verticalLineTo(14.5f)
            }
        }.build()
    }

    val Leave: ImageVector by lazy {
        ImageVector.Builder("VoiceLeave", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 5f)
                horizontalLineTo(5.5f)
                curveTo(4.7f, 5f, 4f, 5.7f, 4f, 6.5f)
                verticalLineTo(17.5f)
                curveTo(4f, 18.3f, 4.7f, 19f, 5.5f, 19f)
                horizontalLineTo(9f)
                moveTo(14f, 8f)
                lineTo(19f, 12f)
                lineTo(14f, 16f)
                moveTo(19f, 12f)
                horizontalLineTo(9.5f)
            }
        }.build()
    }
}

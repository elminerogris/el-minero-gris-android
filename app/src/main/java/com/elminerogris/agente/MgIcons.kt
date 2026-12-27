package com.elminerogris.agente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class MgIconType {
    DASHBOARD,
    MINERS,
    FARMS,
    ALERTS,
    AGENT,
    SETTINGS,
    REFRESH,
    SUN,
    MOON,
    SEARCH,
    ZAP,
    THERMO,
    BITCOIN,
    CALC,
    RESTART,
    LED,
    PLAY,
    PAUSE,
    TERMINAL,
    WIFI,
    SHIELD,
    RADAR,
    SLIDERS,
    EDIT,
    CHECK,
    BACK,
    CLOSE,
    TRASH,
    LOCK,
    EYE,
    EYE_OFF,
    EXTERNAL,
    CHIP,
    GLOBE,
    ROUTER,
    CHEVRON_RIGHT,
    WATER_DROP,
    FAN,
    USER,
    LOCATION,
    LINE_CHART,
    SAVE,
    ACTIVITY,
    CLOUD_SUN,
    ALERT_TRIANGLE,
    PLUG,
    COPY,
    CLOCK,
    POOLS_DB,
    CHIP_SPEC,
    LAN_GLOBE,
    REFRESH_SYNC,
    SHIELD_CHECK,
    SERVER_RACKS,
    BOX_CUBE,
    AGENT_NODES,
    CAMERA,
    SHARE,
    CHEVRON_LEFT,
    CHEVRON_DOWN,
    CHEVRON_UP,
    LAN_BULK,
    LAN_SINGLE
}

@Composable
fun MgVectorIcon(
    icon: MgIconType,
    tint: Color,
    size: Dp = 18.dp,
    strokeWidth: Float = 1.9f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w / 24f
        val st = Stroke(width = strokeWidth * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)

        when (icon) {
            MgIconType.DASHBOARD -> {
                drawRoundRect(tint, topLeft = p(3f, 3f), size = Size(7.5f * s, 8.5f * s), cornerRadius = CornerRadius(1.8f * s), style = st)
                drawRoundRect(tint, topLeft = p(13.5f, 3f), size = Size(7.5f * s, 5.5f * s), cornerRadius = CornerRadius(1.8f * s), style = st)
                drawRoundRect(tint, topLeft = p(13.5f, 11.5f), size = Size(7.5f * s, 9.5f * s), cornerRadius = CornerRadius(1.8f * s), style = st)
                drawRoundRect(tint, topLeft = p(3f, 14.5f), size = Size(7.5f * s, 6.5f * s), cornerRadius = CornerRadius(1.8f * s), style = st)
            }
            MgIconType.MINERS -> {
                drawRoundRect(tint, topLeft = p(2.5f, 3.5f), size = Size(19f * s, 7f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawRoundRect(tint, topLeft = p(2.5f, 13.5f), size = Size(19f * s, 7f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawCircle(tint, radius = 1.1f * s, center = p(6.5f, 7f))
                drawCircle(tint, radius = 1.1f * s, center = p(6.5f, 17f))
                drawLine(tint, p(10.5f, 7f), p(18f, 7f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(10.5f, 17f), p(18f, 17f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.FARMS -> {
                val path = Path().apply {
                    moveTo(3f * s, 21f * s)
                    lineTo(21f * s, 21f * s)
                    moveTo(4f * s, 21f * s)
                    lineTo(4f * s, 7f * s)
                    lineTo(13f * s, 3f * s)
                    lineTo(13f * s, 21f * s)
                    moveTo(20f * s, 21f * s)
                    lineTo(20f * s, 11f * s)
                    lineTo(13f * s, 7.5f * s)
                }
                drawPath(path, tint, style = st)
                drawLine(tint, p(7.5f, 10f), p(9.5f, 10f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(7.5f, 14f), p(9.5f, 14f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(16f, 14f), p(17.5f, 14f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.ALERTS -> {
                val path = Path().apply {
                    moveTo(18f * s, 8.5f * s)
                    cubicTo(18f * s, 5.2f * s, 15.3f * s, 3f * s, 12f * s, 3f * s)
                    cubicTo(8.7f * s, 3f * s, 6f * s, 5.2f * s, 6f * s, 8.5f * s)
                    cubicTo(6f * s, 14f * s, 3.5f * s, 16.5f * s, 3.5f * s, 16.5f * s)
                    lineTo(20.5f * s, 16.5f * s)
                    cubicTo(20.5f * s, 16.5f * s, 18f * s, 14f * s, 18f * s, 8.5f * s)
                }
                drawPath(path, tint, style = st)
                drawLine(tint, p(10f, 19.5f), p(14f, 19.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.AGENT -> {
                drawRoundRect(tint, topLeft = p(6f, 2.5f), size = Size(12f * s, 19f * s), cornerRadius = CornerRadius(2.4f * s), style = st)
                drawCircle(tint, radius = 1.1f * s, center = p(12f, 18f))
                drawLine(tint, p(10f, 5.5f), p(14f, 5.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.SETTINGS -> {
                val path = Path()
                val teeth = 8
                val step = (2.0 * kotlin.math.PI) / teeth
                for (i in 0 until teeth) {
                    val base = i * step - (kotlin.math.PI / 2.0)
                    val pts = listOf(
                        base - 0.28 to 7.4f,
                        base - 0.16 to 9.9f,
                        base + 0.16 to 9.9f,
                        base + 0.28 to 7.4f
                    )
                    pts.forEachIndexed { idx, (ang, r) ->
                        val px = (12.0 + r * kotlin.math.cos(ang)).toFloat() * s
                        val py = (12.0 + r * kotlin.math.sin(ang)).toFloat() * s
                        if (i == 0 && idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                }
                path.close()
                drawPath(path, tint, style = st)
                drawCircle(tint, radius = 3.1f * s, center = p(12f, 12f), style = st)
            }
            MgIconType.REFRESH -> {
                val path = Path().apply {
                    moveTo(20.5f * s, 4.5f * s)
                    lineTo(20.5f * s, 9.5f * s)
                    lineTo(15.5f * s, 9.5f * s)
                    moveTo(3.5f * s, 19.5f * s)
                    lineTo(3.5f * s, 14.5f * s)
                    lineTo(8.5f * s, 14.5f * s)
                }
                drawPath(path, tint, style = st)
                drawArc(tint, startAngle = -35f, sweepAngle = -270f, useCenter = false, topLeft = p(4.5f, 4.5f), size = Size(15f * s, 15f * s), style = st)
            }
            MgIconType.SUN -> {
                drawCircle(tint, radius = 4.2f * s, center = p(12f, 12f), style = st)
                for (ang in listOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)) {
                    val rad = Math.toRadians(ang.toDouble())
                    val x1 = (12.0 + 7.2 * kotlin.math.cos(rad)).toFloat()
                    val y1 = (12.0 + 7.2 * kotlin.math.sin(rad)).toFloat()
                    val x2 = (12.0 + 9.4 * kotlin.math.cos(rad)).toFloat()
                    val y2 = (12.0 + 9.4 * kotlin.math.sin(rad)).toFloat()
                    drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                }
            }
            MgIconType.MOON -> {
                val path = Path().apply {
                    moveTo(20.5f * s, 13.2f * s)
                    cubicTo(19.4f * s, 17.6f * s, 15.2f * s, 20.6f * s, 10.6f * s, 20f * s)
                    cubicTo(6f * s, 19.3f * s, 2.8f * s, 15.1f * s, 3.5f * s, 10.5f * s)
                    cubicTo(4f * s, 6.7f * s, 7f * s, 3.8f * s, 10.8f * s, 3.3f * s)
                    cubicTo(9.3f * s, 7.6f * s, 12.6f * s, 14.5f * s, 20.5f * s, 13.2f * s)
                    close()
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.SEARCH -> {
                drawCircle(tint, radius = 6.8f * s, center = p(10.5f, 10.5f), style = st)
                drawLine(tint, p(15.6f, 15.6f), p(20.5f, 20.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.ZAP -> {
                val path = Path().apply {
                    moveTo(13f * s, 2.5f * s)
                    lineTo(4.5f * s, 13.5f * s)
                    lineTo(11.5f * s, 13.5f * s)
                    lineTo(10.5f * s, 21.5f * s)
                    lineTo(19.5f * s, 10.5f * s)
                    lineTo(12.5f * s, 10.5f * s)
                    close()
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.THERMO -> {
                drawRoundRect(tint, topLeft = p(9.5f, 3f), size = Size(5f * s, 11.5f * s), cornerRadius = CornerRadius(2.5f * s), style = st)
                drawCircle(tint, radius = 4f * s, center = p(12f, 17.2f), style = st)
                drawCircle(tint, radius = 1.6f * s, center = p(12f, 17.2f))
                drawLine(tint, p(12f, 10f), p(12f, 16f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.BITCOIN -> {
                drawCircle(tint, radius = 9f * s, center = p(12f, 12f), style = st)
                val path = Path().apply {
                    moveTo(9.5f * s, 7.8f * s)
                    lineTo(13.2f * s, 7.8f * s)
                    cubicTo(15f * s, 7.8f * s, 15.5f * s, 11.6f * s, 13.2f * s, 11.6f * s)
                    lineTo(9.5f * s, 11.6f * s)
                    lineTo(13.8f * s, 11.6f * s)
                    cubicTo(15.8f * s, 11.6f * s, 16f * s, 16f * s, 13.6f * s, 16f * s)
                    lineTo(9.5f * s, 16f * s)
                    close()
                }
                drawPath(path, tint, style = st)
                drawLine(tint, p(11f, 6f), p(11f, 7.8f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(13f, 6f), p(13f, 7.8f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(11f, 16f), p(11f, 18f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(13f, 16f), p(13f, 18f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.CALC -> {
                drawRoundRect(tint, topLeft = p(4.5f, 2.5f), size = Size(15f * s, 19f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawLine(tint, p(8f, 6.5f), p(16f, 6.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawCircle(tint, radius = 1f * s, center = p(8.5f, 11.5f))
                drawCircle(tint, radius = 1f * s, center = p(12f, 11.5f))
                drawCircle(tint, radius = 1f * s, center = p(15.5f, 11.5f))
                drawCircle(tint, radius = 1f * s, center = p(8.5f, 16f))
                drawCircle(tint, radius = 1f * s, center = p(12f, 16f))
                drawCircle(tint, radius = 1f * s, center = p(15.5f, 16f))
            }
            MgIconType.RESTART -> {
                val path = Path().apply {
                    moveTo(20f * s, 4.5f * s)
                    lineTo(20f * s, 9.5f * s)
                    lineTo(15f * s, 9.5f * s)
                }
                drawPath(path, tint, style = st)
                drawArc(tint, startAngle = -20f, sweepAngle = 290f, useCenter = false, topLeft = p(4f, 4f), size = Size(16f * s, 16f * s), style = st)
            }
            MgIconType.LED -> {
                val path = Path().apply {
                    moveTo(9f * s, 18f * s)
                    lineTo(15f * s, 18f * s)
                    moveTo(10f * s, 21f * s)
                    lineTo(14f * s, 21f * s)
                    moveTo(9.2f * s, 14.2f * s)
                    cubicTo(7.2f * s, 12.6f * s, 6.2f * s, 10.6f * s, 6.2f * s, 8.6f * s)
                    cubicTo(6.2f * s, 5.4f * s, 8.8f * s, 2.8f * s, 12f * s, 2.8f * s)
                    cubicTo(15.2f * s, 2.8f * s, 17.8f * s, 5.4f * s, 17.8f * s, 8.6f * s)
                    cubicTo(17.8f * s, 10.6f * s, 16.8f * s, 12.6f * s, 14.8f * s, 14.2f * s)
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.PLAY -> {
                val path = Path().apply {
                    moveTo(6.5f * s, 4.5f * s)
                    lineTo(19f * s, 12f * s)
                    lineTo(6.5f * s, 19.5f * s)
                    close()
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.PAUSE -> {
                drawRoundRect(tint, topLeft = p(6f, 4.5f), size = Size(4f * s, 15f * s), cornerRadius = CornerRadius(1f * s), style = st)
                drawRoundRect(tint, topLeft = p(14f, 4.5f), size = Size(4f * s, 15f * s), cornerRadius = CornerRadius(1f * s), style = st)
            }
            MgIconType.TERMINAL -> {
                drawRoundRect(tint, topLeft = p(2.5f, 4f), size = Size(19f * s, 16f * s), cornerRadius = CornerRadius(2.2f * s), style = st)
                val path = Path().apply {
                    moveTo(6.5f * s, 9.5f * s)
                    lineTo(10f * s, 12.5f * s)
                    lineTo(6.5f * s, 15.5f * s)
                }
                drawPath(path, tint, style = st)
                drawLine(tint, p(12f, 15.5f), p(17.5f, 15.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.WIFI -> {
                drawCircle(tint, radius = 1.4f * s, center = p(12f, 18.5f))
                drawArc(tint, startAngle = -135f, sweepAngle = 90f, useCenter = false, topLeft = p(7.5f, 11.5f), size = Size(9f * s, 9f * s), style = st)
                drawArc(tint, startAngle = -135f, sweepAngle = 90f, useCenter = false, topLeft = p(4f, 7.5f), size = Size(16f * s, 16f * s), style = st)
            }
            MgIconType.ROUTER -> {
                // Antenas duales + arcos de señal + chasis horizontal profesional con 2 LEDs
                drawArc(tint.copy(alpha = 0.72f), startAngle = -135f, sweepAngle = 90f, useCenter = false, topLeft = p(6.5f, 2.2f), size = Size(11f * s, 7.2f * s), style = Stroke(width = 1.5f * s, cap = StrokeCap.Round))
                drawArc(tint, startAngle = -130f, sweepAngle = 80f, useCenter = false, topLeft = p(8.8f, 4.6f), size = Size(6.4f * s, 4.6f * s), style = Stroke(width = 1.5f * s, cap = StrokeCap.Round))
                drawLine(tint, p(6f, 6f), p(6f, 11.5f), strokeWidth = 1.7f * s, cap = StrokeCap.Round)
                drawLine(tint, p(18f, 6f), p(18f, 11.5f), strokeWidth = 1.7f * s, cap = StrokeCap.Round)
                drawRoundRect(tint, topLeft = p(2.5f, 11.5f), size = Size(19f * s, 8.2f * s), cornerRadius = CornerRadius(2.4f * s), style = st)
                drawCircle(Color(0xFF00E676), radius = 1.25f * s, center = p(6.6f, 15.6f))
                drawCircle(tint, radius = 1.25f * s, center = p(10.6f, 15.6f))
                drawLine(tint.copy(alpha = 0.75f), p(14.5f, 15.6f), p(18.8f, 15.6f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            }
            MgIconType.SHIELD -> {
                val path = Path().apply {
                    moveTo(12f * s, 2.8f * s)
                    lineTo(19.5f * s, 5.8f * s)
                    lineTo(19.5f * s, 11.8f * s)
                    cubicTo(19.5f * s, 16.5f * s, 16f * s, 19.8f * s, 12f * s, 21.2f * s)
                    cubicTo(8f * s, 19.8f * s, 4.5f * s, 16.5f * s, 4.5f * s, 11.8f * s)
                    lineTo(4.5f * s, 5.8f * s)
                    close()
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.RADAR -> {
                drawCircle(tint, radius = 8.5f * s, center = p(12f, 12f), style = st)
                drawCircle(tint, radius = 4.2f * s, center = p(12f, 12f), style = st)
                drawLine(tint, p(12f, 12f), p(17.8f, 6.2f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawCircle(tint, radius = 1.3f * s, center = p(12f, 12f))
            }
            MgIconType.SLIDERS -> {
                drawLine(tint, p(4f, 7f), p(20f, 7f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(4f, 12f), p(20f, 12f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(4f, 17f), p(20f, 17f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawCircle(tint, radius = 2f * s, center = p(9f, 7f))
                drawCircle(tint, radius = 2f * s, center = p(15f, 12f))
                drawCircle(tint, radius = 2f * s, center = p(10f, 17f))
            }
            MgIconType.EDIT -> {
                val path = Path().apply {
                    moveTo(15.5f * s, 4.5f * s)
                    lineTo(19.5f * s, 8.5f * s)
                    lineTo(8.5f * s, 19.5f * s)
                    lineTo(4.5f * s, 19.5f * s)
                    lineTo(4.5f * s, 15.5f * s)
                    close()
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.CHECK -> {
                val path = Path().apply {
                    moveTo(5f * s, 12.5f * s)
                    lineTo(9.8f * s, 17.2f * s)
                    lineTo(19f * s, 7f * s)
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.BACK -> {
                val path = Path().apply {
                    moveTo(15f * s, 6f * s)
                    lineTo(9f * s, 12f * s)
                    lineTo(15f * s, 18f * s)
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.CLOSE -> {
                drawLine(tint, p(6f, 6f), p(18f, 18f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(18f, 6f), p(6f, 18f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.TRASH -> {
                drawLine(tint, p(4.5f, 6.5f), p(19.5f, 6.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawRoundRect(tint, topLeft = p(6.5f, 6.5f), size = Size(11f * s, 13.5f * s), cornerRadius = CornerRadius(1.5f * s), style = st)
                drawLine(tint, p(9.5f, 4f), p(14.5f, 4f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.LOCK -> {
                drawRoundRect(tint, topLeft = p(5f, 11f), size = Size(14f * s, 9.5f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawArc(tint, startAngle = 180f, sweepAngle = 180f, useCenter = false, topLeft = p(8f, 4f), size = Size(8f * s, 11f * s), style = st)
            }
            MgIconType.EYE -> {
                val path = Path().apply {
                    moveTo(2.5f * s, 12f * s)
                    cubicTo(5.5f * s, 6.8f * s, 18.5f * s, 6.8f * s, 21.5f * s, 12f * s)
                    cubicTo(18.5f * s, 17.2f * s, 5.5f * s, 17.2f * s, 2.5f * s, 12f * s)
                    close()
                }
                drawPath(path, tint, style = st)
                drawCircle(tint, radius = 2.6f * s, center = p(12f, 12f), style = st)
            }
            MgIconType.EYE_OFF -> {
                val path = Path().apply {
                    moveTo(2.5f * s, 12f * s)
                    cubicTo(5.5f * s, 6.8f * s, 18.5f * s, 6.8f * s, 21.5f * s, 12f * s)
                    cubicTo(18.5f * s, 17.2f * s, 5.5f * s, 17.2f * s, 2.5f * s, 12f * s)
                    close()
                }
                drawPath(path, tint.copy(alpha = 0.72f), style = st)
                drawLine(tint, p(4f, 4f), p(20f, 20f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.EXTERNAL -> {
                drawRoundRect(tint, topLeft = p(4f, 7f), size = Size(13f * s, 13f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawLine(tint, p(13f, 4f), p(20f, 4f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(20f, 4f), p(20f, 11f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(11f, 13f), p(20f, 4f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.CHIP -> {
                drawRoundRect(tint, topLeft = p(6f, 6f), size = Size(12f * s, 12f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawRoundRect(tint, topLeft = p(9.5f, 9.5f), size = Size(5f * s, 5f * s), cornerRadius = CornerRadius(1f * s), style = st)
                for (pos in listOf(9f, 15f)) {
                    drawLine(tint, p(pos, 2.5f), p(pos, 6f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                    drawLine(tint, p(pos, 18f), p(pos, 21.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                    drawLine(tint, p(2.5f, pos), p(6f, pos), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                    drawLine(tint, p(18f, pos), p(21.5f, pos), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                }
            }
            MgIconType.GLOBE -> {
                drawCircle(tint, radius = 9f * s, center = p(12f, 12f), style = st)
                drawLine(tint, p(3f, 12f), p(21f, 12f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawOval(tint, topLeft = p(8f, 3f), size = Size(8f * s, 18f * s), style = st)
            }
            MgIconType.CHEVRON_RIGHT -> {
                val path = Path().apply {
                    moveTo(9.5f * s, 6f * s)
                    lineTo(15.5f * s, 12f * s)
                    lineTo(9.5f * s, 18f * s)
                }
                drawPath(path, tint, style = st)
            }
            MgIconType.WATER_DROP -> {
                val path = Path().apply {
                    moveTo(12f * s, 2.5f * s)
                    cubicTo(12f * s, 2.5f * s, 5.5f * s, 10.0f * s, 5.5f * s, 14.8f * s)
                    cubicTo(5.5f * s, 18.6f * s, 8.4f * s, 21.5f * s, 12f * s, 21.5f * s)
                    cubicTo(15.6f * s, 21.5f * s, 18.5f * s, 18.6f * s, 18.5f * s, 14.8f * s)
                    cubicTo(18.5f * s, 10.0f * s, 12f * s, 2.5f * s, 12f * s, 2.5f * s)
                    close()
                }
                drawPath(path, tint.copy(alpha = 0.24f))
                drawPath(path, tint, style = st)
                drawArc(
                    tint.copy(alpha = 0.75f),
                    startAngle = 115f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = p(8.2f, 11.8f),
                    size = Size(7.6f * s, 7.6f * s),
                    style = Stroke(width = 1.4f * s, cap = StrokeCap.Round)
                )
            }
            MgIconType.FAN -> {
                drawCircle(tint, radius = 2.1f * s, center = p(12f, 12f), style = st)
                val blades = Path().apply {
                    // Aspa superior
                    moveTo(12f * s, 9.8f * s)
                    cubicTo(9.2f * s, 7.5f * s, 9.5f * s, 3f * s, 12.6f * s, 3f * s)
                    cubicTo(15.2f * s, 3f * s, 15.2f * s, 7.6f * s, 13.4f * s, 10.2f * s)
                    // Aspa derecha
                    moveTo(14.2f * s, 12f * s)
                    cubicTo(16.5f * s, 9.2f * s, 21f * s, 9.5f * s, 21f * s, 12.6f * s)
                    cubicTo(21f * s, 15.2f * s, 16.4f * s, 15.2f * s, 13.8f * s, 13.4f * s)
                    // Aspa inferior
                    moveTo(12f * s, 14.2f * s)
                    cubicTo(14.8f * s, 16.5f * s, 14.5f * s, 21f * s, 11.4f * s, 21f * s)
                    cubicTo(8.8f * s, 21f * s, 8.8f * s, 16.4f * s, 10.6f * s, 13.8f * s)
                    // Aspa izquierda
                    moveTo(9.8f * s, 12f * s)
                    cubicTo(7.5f * s, 14.8f * s, 3f * s, 14.5f * s, 3f * s, 11.4f * s)
                    cubicTo(3f * s, 8.8f * s, 7.6f * s, 8.8f * s, 10.2f * s, 10.6f * s)
                }
                drawPath(blades, tint, style = st)
            }
            MgIconType.USER -> {
                drawCircle(tint, radius = 3.8f * s, center = p(12f, 7.8f), style = st)
                val body = Path().apply {
                    moveTo(4.8f * s, 20.2f * s)
                    cubicTo(4.8f * s, 15.8f * s, 7.8f * s, 14f * s, 12f * s, 14f * s)
                    cubicTo(16.2f * s, 14f * s, 19.2f * s, 15.8f * s, 19.2f * s, 20.2f * s)
                }
                drawPath(body, tint, style = st)
            }
            MgIconType.LOCATION -> {
                val pin = Path().apply {
                    moveTo(12f * s, 21.2f * s)
                    cubicTo(12f * s, 21.2f * s, 5.5f * s, 14.6f * s, 5.5f * s, 9.6f * s)
                    cubicTo(5.5f * s, 5.8f * s, 8.4f * s, 2.8f * s, 12f * s, 2.8f * s)
                    cubicTo(15.6f * s, 2.8f * s, 18.5f * s, 5.8f * s, 18.5f * s, 9.6f * s)
                    cubicTo(18.5f * s, 14.6f * s, 12f * s, 21.2f * s, 12f * s, 21.2f * s)
                    close()
                }
                drawPath(pin, tint, style = st)
                drawCircle(tint, radius = 2.3f * s, center = p(12f, 9.5f), style = st)
            }
            MgIconType.LINE_CHART -> {
                val axes = Path().apply {
                    moveTo(3.2f * s, 3.5f * s)
                    lineTo(3.2f * s, 20.5f * s)
                    lineTo(20.8f * s, 20.5f * s)
                }
                drawPath(axes, tint, style = st)
                val curve = Path().apply {
                    moveTo(6.5f * s, 14.8f * s)
                    lineTo(10.5f * s, 10.2f * s)
                    lineTo(14.2f * s, 13.0f * s)
                    lineTo(19.5f * s, 6.8f * s)
                }
                drawPath(curve, tint, style = st)
            }
            MgIconType.SAVE -> {
                val outer = Path().apply {
                    moveTo(19f * s, 21f * s)
                    lineTo(5f * s, 21f * s)
                    cubicTo(3.9f * s, 21f * s, 3f * s, 20.1f * s, 3f * s, 19f * s)
                    lineTo(3f * s, 5f * s)
                    cubicTo(3f * s, 3.9f * s, 3.9f * s, 3f * s, 5f * s, 3f * s)
                    lineTo(16f * s, 3f * s)
                    lineTo(21f * s, 8f * s)
                    lineTo(21f * s, 19f * s)
                    cubicTo(21f * s, 20.1f * s, 20.1f * s, 21f * s, 19f * s, 21f * s)
                    close()
                }
                drawPath(outer, tint, style = st)
                drawRoundRect(tint, topLeft = p(7f, 13f), size = Size(10f * s, 8f * s), cornerRadius = CornerRadius(1f * s), style = st)
                drawRoundRect(tint, topLeft = p(7f, 3f), size = Size(8f * s, 5f * s), cornerRadius = CornerRadius(0.8f * s), style = st)
            }
            MgIconType.ACTIVITY -> {
                val pulse = Path().apply {
                    moveTo(2.5f * s, 12f * s)
                    lineTo(6.5f * s, 12f * s)
                    lineTo(9.5f * s, 4.8f * s)
                    lineTo(14.5f * s, 19.2f * s)
                    lineTo(17.5f * s, 12f * s)
                    lineTo(21.5f * s, 12f * s)
                }
                drawPath(pulse, tint, style = st)
            }
            MgIconType.CLOUD_SUN -> {
                drawCircle(tint, radius = 3.0f * s, center = p(9f, 8.2f), style = st)
                drawLine(tint, p(9f, 3f), p(9f, 4.2f), strokeWidth = strokeWidth * s)
                drawLine(tint, p(4.4f, 5f), p(5.3f, 5.9f), strokeWidth = strokeWidth * s)
                drawLine(tint, p(3f, 8.2f), p(4.2f, 8.2f), strokeWidth = strokeWidth * s)
                val cloud = Path().apply {
                    moveTo(7.5f * s, 19.2f * s)
                    lineTo(16.2f * s, 19.2f * s)
                    cubicTo(18.5f * s, 19.2f * s, 20f * s, 17.5f * s, 20f * s, 15.6f * s)
                    cubicTo(20f * s, 13.7f * s, 18.4f * s, 12.2f * s, 16.5f * s, 12.2f * s)
                    cubicTo(15.8f * s, 9.8f * s, 13.4f * s, 8.8f * s, 11.2f * s, 9.8f * s)
                    cubicTo(9.4f * s, 10.6f * s, 8.5f * s, 12.2f * s, 8.4f * s, 13.6f * s)
                    cubicTo(6.6f * s, 13.8f * s, 5.5f * s, 15.2f * s, 5.5f * s, 16.8f * s)
                    cubicTo(5.5f * s, 18.2f * s, 6.4f * s, 19.2f * s, 7.5f * s, 19.2f * s)
                    close()
                }
                drawPath(cloud, tint, style = st)
            }
            MgIconType.ALERT_TRIANGLE -> {
                val tri = Path().apply {
                    moveTo(12f * s, 3.2f * s)
                    lineTo(2.4f * s, 19.8f * s)
                    lineTo(21.6f * s, 19.8f * s)
                    close()
                }
                drawPath(tri, tint, style = st)
                drawLine(tint, p(12f, 9.2f), p(12f, 13.8f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawCircle(tint, radius = 1.0f * s, center = p(12f, 16.9f))
            }
            MgIconType.PLUG -> {
                drawLine(tint, p(9f, 3.5f), p(9f, 7.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(15f, 3.5f), p(15f, 7.5f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                val body = Path().apply {
                    moveTo(7f * s, 7.5f * s)
                    lineTo(17f * s, 7.5f * s)
                    lineTo(17f * s, 11.5f * s)
                    cubicTo(17f * s, 14.3f * s, 14.8f * s, 16.5f * s, 12f * s, 16.5f * s)
                    cubicTo(9.2f * s, 16.5f * s, 7f * s, 14.3f * s, 7f * s, 11.5f * s)
                    close()
                }
                drawPath(body, tint, style = st)
                drawLine(tint, p(12f, 16.5f), p(12f, 21f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.COPY -> {
                drawRoundRect(tint, topLeft = p(9f, 9f), size = Size(11.5f * s, 11.5f * s), cornerRadius = CornerRadius(2f * s), style = st)
                val back = Path().apply {
                    moveTo(5.5f * s, 15f * s)
                    lineTo(4.5f * s, 15f * s)
                    cubicTo(3.7f * s, 15f * s, 3f * s, 14.3f * s, 3f * s, 13.5f * s)
                    lineTo(3f * s, 4.5f * s)
                    cubicTo(3f * s, 3.7f * s, 3.7f * s, 3f * s, 4.5f * s, 3f * s)
                    lineTo(13.5f * s, 3f * s)
                    cubicTo(14.3f * s, 3f * s, 15f * s, 3.7f * s, 15f * s, 4.5f * s)
                    lineTo(15f * s, 5.5f * s)
                }
                drawPath(back, tint, style = st)
            }
            MgIconType.CLOCK -> {
                drawCircle(tint, radius = 8.5f * s, center = p(12f, 12f), style = st)
                val hands = Path().apply {
                    moveTo(12f * s, 7.2f * s)
                    lineTo(12f * s, 12f * s)
                    lineTo(15.4f * s, 14.2f * s)
                }
                drawPath(hands, tint, style = st)
            }
            MgIconType.POOLS_DB -> {
                drawOval(tint, topLeft = p(4f, 3.2f), size = Size(16f * s, 5.2f * s), style = st)
                val sides = Path().apply {
                    moveTo(4f * s, 5.8f * s)
                    lineTo(4f * s, 18.2f * s)
                    cubicTo(4f * s, 19.9f * s, 7.6f * s, 21f * s, 12f * s, 21f * s)
                    cubicTo(16.4f * s, 21f * s, 20f * s, 19.9f * s, 20f * s, 18.2f * s)
                    lineTo(20f * s, 5.8f * s)
                    moveTo(4f * s, 12f * s)
                    cubicTo(4f * s, 13.7f * s, 7.6f * s, 14.8f * s, 12f * s, 14.8f * s)
                    cubicTo(16.4f * s, 14.8f * s, 20f * s, 13.7f * s, 20f * s, 12f * s)
                }
                drawPath(sides, tint, style = st)
            }
            MgIconType.CHIP_SPEC -> {
                // Frame del chip + núcleo interno + 3 pines por lado (_red_info.html)
                drawRoundRect(tint.copy(alpha = 0.14f), topLeft = p(6f, 6f), size = Size(12f * s, 12f * s), cornerRadius = CornerRadius(2.4f * s))
                drawRoundRect(tint, topLeft = p(6f, 6f), size = Size(12f * s, 12f * s), cornerRadius = CornerRadius(2.4f * s), style = st)
                drawRoundRect(tint.copy(alpha = 0.35f), topLeft = p(9.5f, 9.5f), size = Size(5f * s, 5f * s), cornerRadius = CornerRadius(1f * s))
                drawRoundRect(tint, topLeft = p(9.5f, 9.5f), size = Size(5f * s, 5f * s), cornerRadius = CornerRadius(1f * s), style = Stroke(width = 1.2f * s))
                listOf(9f, 12f, 15f).forEach { coord ->
                    drawLine(tint, p(coord, 2.5f), p(coord, 5.5f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
                    drawLine(tint, p(coord, 18.5f), p(coord, 21.5f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
                    drawLine(tint, p(2.5f, coord), p(5.5f, coord), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
                    drawLine(tint, p(18.5f, coord), p(21.5f, coord), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
                }
            }
            MgIconType.LAN_GLOBE -> {
                // Globo LAN profesional (_red_info.html emgLanGlobGrad)
                drawCircle(tint.copy(alpha = 0.12f), radius = 9f * s, center = p(12f, 12f))
                drawCircle(tint, radius = 9f * s, center = p(12f, 12f), style = st)
                drawOval(tint, topLeft = p(7.8f, 3f), size = Size(8.4f * s, 18f * s), style = Stroke(width = 1.4f * s))
                drawLine(tint, p(3.4f, 9.2f), p(20.6f, 9.2f), strokeWidth = 1.35f * s)
                drawLine(tint, p(3.4f, 14.8f), p(20.6f, 14.8f), strokeWidth = 1.35f * s)
            }
            MgIconType.REFRESH_SYNC -> {
                // Doble flecha circular (DHCP)
                val arc1 = Path().apply {
                    moveTo(20.5f * s, 11.5f * s)
                    cubicTo(20.2f * s, 6.8f * s, 16.4f * s, 3.5f * s, 11.8f * s, 3.5f * s)
                    cubicTo(8.5f * s, 3.5f * s, 5.6f * s, 5.4f * s, 4.1f * s, 8.2f * s)
                    moveTo(3.5f * s, 4.2f * s)
                    lineTo(4.0f * s, 8.4f * s)
                    lineTo(8.2f * s, 7.9f * s)
                }
                drawPath(arc1, tint, style = st)
                val arc2 = Path().apply {
                    moveTo(3.5f * s, 12.5f * s)
                    cubicTo(3.8f * s, 17.2f * s, 7.6f * s, 20.5f * s, 12.2f * s, 20.5f * s)
                    cubicTo(15.5f * s, 20.5f * s, 18.4f * s, 18.6f * s, 19.9f * s, 15.8f * s)
                    moveTo(20.5f * s, 19.8f * s)
                    lineTo(20.0f * s, 15.6f * s)
                    lineTo(15.8f * s, 16.1f * s)
                }
                drawPath(arc2, tint, style = st)
            }
            MgIconType.SHIELD_CHECK -> {
                val shield = Path().apply {
                    moveTo(12f * s, 21.5f * s)
                    cubicTo(16.5f * s, 19.5f * s, 19.5f * s, 15.6f * s, 19.5f * s, 10.5f * s)
                    lineTo(19.5f * s, 5.2f * s)
                    lineTo(12f * s, 2.5f * s)
                    lineTo(4.5f * s, 5.2f * s)
                    lineTo(4.5f * s, 10.5f * s)
                    cubicTo(4.5f * s, 15.6f * s, 7.5f * s, 19.5f * s, 12f * s, 21.5f * s)
                    close()
                }
                drawPath(shield, tint, style = st)
                val chk = Path().apply {
                    moveTo(9f * s, 12f * s)
                    lineTo(11.1f * s, 14.1f * s)
                    lineTo(15.3f * s, 9.7f * s)
                }
                drawPath(chk, tint, style = st)
            }
            MgIconType.SERVER_RACKS -> {
                // Dos racks apilados con LEDs verde y cyan (_header.html & _tarjeta_granja.html)
                drawRoundRect(tint, topLeft = p(2.5f, 3f), size = Size(19f * s, 7.2f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawRoundRect(tint, topLeft = p(2.5f, 13.8f), size = Size(19f * s, 7.2f * s), cornerRadius = CornerRadius(2f * s), style = st)
                drawCircle(Color(0xFF10B981), radius = 1.25f * s, center = p(6.5f, 6.6f))
                drawLine(tint, p(10.5f, 6.6f), p(17.5f, 6.6f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawCircle(Color(0xFF38BDF8), radius = 1.25f * s, center = p(6.5f, 17.4f))
                drawLine(tint, p(10.5f, 17.4f), p(17.5f, 17.4f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.BOX_CUBE -> {
                // Cubo 3D para chip de versión App (_agente_info.html)
                val hex = Path().apply {
                    moveTo(12f * s, 2.6f * s)
                    lineTo(20f * s, 7.2f * s)
                    lineTo(20f * s, 16.8f * s)
                    lineTo(12f * s, 21.4f * s)
                    lineTo(4f * s, 16.8f * s)
                    lineTo(4f * s, 7.2f * s)
                    close()
                }
                drawPath(hex, tint, style = st)
                drawLine(tint, p(4f, 7.2f), p(12f, 12f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(20f, 7.2f), p(12f, 12f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(12f, 12f), p(12f, 21.4f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.AGENT_NODES -> {
                // Topología 3 nodos (Múltiples agentes conectados)
                drawRoundRect(tint, topLeft = p(2.5f, 3f), size = Size(7.5f * s, 6.5f * s), cornerRadius = CornerRadius(1.5f * s), style = st)
                drawRoundRect(tint, topLeft = p(14f, 3f), size = Size(7.5f * s, 6.5f * s), cornerRadius = CornerRadius(1.5f * s), style = st)
                drawRoundRect(tint, topLeft = p(8.2f, 14f), size = Size(7.5f * s, 6.5f * s), cornerRadius = CornerRadius(1.5f * s), style = st)
                val link = Path().apply {
                    moveTo(6.2f * s, 9.5f * s)
                    lineTo(6.2f * s, 11.8f * s)
                    lineTo(17.8f * s, 11.8f * s)
                    lineTo(17.8f * s, 9.5f * s)
                    moveTo(12f * s, 11.8f * s)
                    lineTo(12f * s, 14f * s)
                }
                drawPath(link, tint, style = st)
            }
            MgIconType.CAMERA -> {
                // Cámara limpia profesional para captura del gráfico
                val body = Path().apply {
                    moveTo(3.5f * s, 7.5f * s)
                    lineTo(7.2f * s, 7.5f * s)
                    lineTo(9f * s, 4.8f * s)
                    lineTo(15f * s, 4.8f * s)
                    lineTo(16.8f * s, 7.5f * s)
                    lineTo(20.5f * s, 7.5f * s)
                    lineTo(20.5f * s, 19.2f * s)
                    lineTo(3.5f * s, 19.2f * s)
                    close()
                }
                drawPath(body, tint, style = st)
                drawCircle(tint, radius = 3.6f * s, center = p(12f, 13.2f), style = st)
                drawCircle(tint, radius = 0.9f * s, center = p(17.6f, 10.2f))
            }
            MgIconType.SHARE -> {
                drawCircle(tint, radius = 2.6f * s, center = p(17.8f, 5.5f), style = st)
                drawCircle(tint, radius = 2.6f * s, center = p(6.2f, 12f), style = st)
                drawCircle(tint, radius = 2.6f * s, center = p(17.8f, 18.5f), style = st)
                drawLine(tint, p(8.5f, 10.7f), p(15.5f, 6.8f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
                drawLine(tint, p(8.5f, 13.3f), p(15.5f, 17.2f), strokeWidth = strokeWidth * s, cap = StrokeCap.Round)
            }
            MgIconType.CHEVRON_LEFT -> {
                val chev = Path().apply {
                    moveTo(15f * s, 6f * s)
                    lineTo(9f * s, 12f * s)
                    lineTo(15f * s, 18f * s)
                }
                drawPath(chev, tint, style = st)
            }
            MgIconType.CHEVRON_DOWN -> {
                val chev = Path().apply {
                    moveTo(5.5f * s, 8.8f * s)
                    lineTo(12f * s, 15.3f * s)
                    lineTo(18.5f * s, 8.8f * s)
                }
                drawPath(chev, tint, style = st)
            }
            MgIconType.CHEVRON_UP -> {
                val chev = Path().apply {
                    moveTo(5.5f * s, 15.2f * s)
                    lineTo(12f * s, 8.7f * s)
                    lineTo(18.5f * s, 15.2f * s)
                }
                drawPath(chev, tint, style = st)
            }
            MgIconType.LAN_BULK -> {
                // Hub superior de red + bus distribuidor a multiples nodos ASIC
                drawRoundRect(
                    color = tint.copy(alpha = 0.16f),
                    topLeft = Offset(7.5f * s, 2.5f * s),
                    size = Size(9f * s, 5.2f * s),
                    cornerRadius = CornerRadius(1.6f * s, 1.6f * s)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(7.5f * s, 2.5f * s),
                    size = Size(9f * s, 5.2f * s),
                    cornerRadius = CornerRadius(1.6f * s, 1.6f * s),
                    style = st
                )
                drawCircle(tint, radius = 0.9f * s, center = Offset(10.1f * s, 5.1f * s))
                drawLine(tint, Offset(12.2f * s, 5.1f * s), Offset(14.5f * s, 5.1f * s), strokeWidth = 1.6f * density, cap = StrokeCap.Round)
                val bus = Path().apply {
                    moveTo(12f * s, 7.7f * s)
                    lineTo(12f * s, 15.2f * s)
                    moveTo(4.5f * s, 11.6f * s)
                    lineTo(19.5f * s, 11.6f * s)
                    moveTo(4.5f * s, 11.6f * s)
                    lineTo(4.5f * s, 15.2f * s)
                    moveTo(19.5f * s, 11.6f * s)
                    lineTo(19.5f * s, 15.2f * s)
                }
                drawPath(bus, tint, style = st)
                listOf(2f, 9.5f, 17f).forEach { nx ->
                    drawRoundRect(
                        color = tint.copy(alpha = 0.16f),
                        topLeft = Offset(nx * s, 15.2f * s),
                        size = Size(5f * s, 5.6f * s),
                        cornerRadius = CornerRadius(1.4f * s, 1.4f * s)
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(nx * s, 15.2f * s),
                        size = Size(5f * s, 5.6f * s),
                        cornerRadius = CornerRadius(1.4f * s, 1.4f * s),
                        style = st
                    )
                }
            }
            MgIconType.LAN_SINGLE -> {
                // Equipo ASIC dedicado con interfaz LAN IP fija
                drawRoundRect(
                    color = tint.copy(alpha = 0.16f),
                    topLeft = Offset(4f * s, 3f * s),
                    size = Size(16f * s, 11.5f * s),
                    cornerRadius = CornerRadius(2.4f * s, 2.4f * s)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(4f * s, 3f * s),
                    size = Size(16f * s, 11.5f * s),
                    cornerRadius = CornerRadius(2.4f * s, 2.4f * s),
                    style = st
                )
                drawLine(tint, Offset(7.2f * s, 7.2f * s), Offset(13.8f * s, 7.2f * s), strokeWidth = 1.7f * density, cap = StrokeCap.Round)
                drawLine(tint, Offset(7.2f * s, 10.6f * s), Offset(12.2f * s, 10.6f * s), strokeWidth = 1.7f * density, cap = StrokeCap.Round)
                drawCircle(tint, radius = 1.15f * s, center = Offset(16.8f * s, 8.8f * s))
                drawLine(tint, Offset(12f * s, 14.5f * s), Offset(12f * s, 18.8f * s), strokeWidth = 1.8f * density, cap = StrokeCap.Round)
                drawLine(tint, Offset(5.5f * s, 18.8f * s), Offset(18.5f * s, 18.8f * s), strokeWidth = 1.8f * density, cap = StrokeCap.Round)
                drawCircle(tint, radius = 2.1f * s, center = Offset(12f * s, 18.8f * s))
            }
        }
    }
}

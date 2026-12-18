package com.measure.arruler.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.measure.arruler.model.MeasurementTool

/**
 * Custom crisp vector icons matching the AR Ruler visual language for each measurement mode:
 * Line, Height, Angle, Distance, Polygon Area, Cube, and Cylinder.
 */
@Composable
fun MeasurementToolIcon(
    tool: MeasurementTool,
    tint: Color = Color.White,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.075f
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dotR = w * 0.095f

        when (tool) {
            MeasurementTool.LINE -> {
                val y = h * 0.5f
                val x1 = w * 0.2f
                val x2 = w * 0.8f
                drawLine(tint, Offset(x1 + dotR, y), Offset(x2 - dotR, y), strokeWidth = strokeWidth, cap = StrokeCap.Round)
                drawCircle(tint, radius = dotR, center = Offset(x1, y), style = stroke)
                drawCircle(tint, radius = dotR, center = Offset(x2, y), style = stroke)
            }

            MeasurementTool.HEIGHT -> {
                val x = w * 0.5f
                val y1 = h * 0.18f
                val y2 = h * 0.82f
                drawLine(tint, Offset(x, y1 + dotR), Offset(x, y2 - dotR), strokeWidth = strokeWidth, cap = StrokeCap.Round)
                drawCircle(tint, radius = dotR, center = Offset(x, y1), style = stroke)
                drawCircle(tint, radius = dotR, center = Offset(x, y2), style = stroke)
                // Horizontal base tick
                drawLine(tint, Offset(w * 0.26f, y2), Offset(w * 0.74f, y2), strokeWidth = strokeWidth * 0.8f, cap = StrokeCap.Round)
            }

            MeasurementTool.ANGLE -> {
                val top = Offset(w * 0.5f, h * 0.22f)
                val left = Offset(w * 0.24f, h * 0.78f)
                val right = Offset(w * 0.76f, h * 0.78f)
                drawLine(tint, top, left, strokeWidth = strokeWidth, cap = StrokeCap.Round)
                drawLine(tint, top, right, strokeWidth = strokeWidth, cap = StrokeCap.Round)
                drawArc(
                    color = tint,
                    startAngle = 55f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(w * 0.30f, h * 0.25f),
                    size = Size(w * 0.40f, h * 0.40f),
                    style = stroke
                )
                drawCircle(tint, radius = dotR * 0.75f, center = left, style = stroke)
                drawCircle(tint, radius = dotR * 0.75f, center = right, style = stroke)
                drawCircle(tint, radius = dotR * 0.75f, center = top, style = stroke)
            }

            MeasurementTool.DISTANCE -> {
                val start = Offset(w * 0.22f, h * 0.24f)
                val end = Offset(w * 0.74f, h * 0.74f)
                val dash = PathEffect.dashPathEffect(floatArrayOf(w * 0.08f, w * 0.09f), 0f)
                drawLine(
                    color = tint,
                    start = start,
                    end = Offset(end.x - dotR * 0.7f, end.y - dotR * 0.7f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                    pathEffect = dash
                )
                drawCircle(tint, radius = dotR, center = end, style = stroke)
            }

            MeasurementTool.POLYGON -> {
                val pts = listOf(
                    Offset(w * 0.26f, h * 0.24f),
                    Offset(w * 0.78f, h * 0.30f),
                    Offset(w * 0.70f, h * 0.78f),
                    Offset(w * 0.22f, h * 0.70f)
                )
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                    close()
                }
                drawPath(path, color = tint.copy(alpha = 0.20f))
                drawPath(path, color = tint, style = stroke)
                pts.forEach { pt ->
                    drawCircle(tint, radius = dotR * 0.65f, center = pt)
                }
            }

            MeasurementTool.CUBE -> {
                // Isometric hexagon cube wireframe matching 16235.png
                val cx = w * 0.5f
                val cy = h * 0.5f
                val r = w * 0.34f
                val top = Offset(cx, cy - r)
                val tr = Offset(cx + r * 0.87f, cy - r * 0.5f)
                val br = Offset(cx + r * 0.87f, cy + r * 0.5f)
                val bot = Offset(cx, cy + r)
                val bl = Offset(cx - r * 0.87f, cy + r * 0.5f)
                val tl = Offset(cx - r * 0.87f, cy - r * 0.5f)
                val center = Offset(cx, cy)

                val outer = Path().apply {
                    moveTo(top.x, top.y)
                    lineTo(tr.x, tr.y)
                    lineTo(br.x, br.y)
                    lineTo(bot.x, bot.y)
                    lineTo(bl.x, bl.y)
                    lineTo(tl.x, tl.y)
                    close()
                }
                drawPath(outer, color = tint, style = stroke)
                drawLine(tint, tl, center, strokeWidth = strokeWidth * 0.85f)
                drawLine(tint, tr, center, strokeWidth = strokeWidth * 0.85f)
                drawLine(tint, bot, center, strokeWidth = strokeWidth * 0.85f)
                listOf(top, tr, br, bot, bl, tl, center).forEach {
                    drawCircle(tint, radius = dotR * 0.55f, center = it)
                }
            }

            MeasurementTool.CYLINDER -> {
                // Wireframe cylinder matching 16235.png and 16239.png
                val left = w * 0.24f
                val right = w * 0.76f
                val ellipseW = right - left
                val ellipseH = h * 0.19f
                val topY = h * 0.22f
                val botY = h * 0.78f

                drawOval(
                    color = tint,
                    topLeft = Offset(left, topY - ellipseH * 0.5f),
                    size = Size(ellipseW, ellipseH),
                    style = stroke
                )
                drawOval(
                    color = tint,
                    topLeft = Offset(left, botY - ellipseH * 0.5f),
                    size = Size(ellipseW, ellipseH),
                    style = stroke
                )
                drawLine(tint, Offset(left, topY), Offset(left, botY), strokeWidth = strokeWidth)
                drawLine(tint, Offset(right, topY), Offset(right, botY), strokeWidth = strokeWidth)
                drawLine(
                    tint.copy(alpha = 0.7f),
                    Offset(w * 0.5f, topY),
                    Offset(right, topY),
                    strokeWidth = strokeWidth * 0.8f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

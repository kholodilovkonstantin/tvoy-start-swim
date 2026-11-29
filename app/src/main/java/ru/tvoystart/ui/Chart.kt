package ru.tvoystart.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import ru.tvoystart.model.Result
import ru.tvoystart.model.formatTime
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** График прогресса: вверх — быстрее. ★ — PB, кольцо — SB, пунктир — нормативы. */
@Composable
fun ProgressChart(results: List<Result>, pb: Result?, sb: Result?, targets: List<Pair<String, Double>>) {
    if (results.size < 2) {
        Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            Text("Нужно минимум 2 результата, чтобы построить график", color = C.Muted)
        }
        return
    }
    val rs = results.sortedBy { it.date }
    Canvas(Modifier.fillMaxWidth().height(220.dp)) {
        val left = 54.dp.toPx(); val right = 12.dp.toPx(); val top = 12.dp.toPx(); val bottom = 24.dp.toPx()
        val w = size.width - left - right
        val h = size.height - top - bottom
        val times = rs.map { it.seconds } + targets.map { it.second }
        var minT = times.min(); var maxT = times.max()
        val pad = max((maxT - minT) * .12, .05)
        minT -= pad; maxT += pad
        val d0 = rs.first().date.toEpochDay().toFloat()
        val d1 = max(rs.last().date.toEpochDay().toFloat(), d0 + 1)
        fun x(r: Result) = left + (r.date.toEpochDay() - d0) / (d1 - d0) * w
        fun y(s: Double) = (top + (s - minT) / (maxT - minT) * h).toFloat()

        val paint = Paint().apply { isAntiAlias = true; textSize = 10.dp.toPx(); color = C.Muted.toArgb() }
        for (i in 0..4) {
            val yy = top + h * i / 4
            drawLine(C.Line, Offset(left, yy), Offset(left + w, yy), 1f)
            paint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(formatTime(minT + (maxT - minT) * i / 4), left - 6, yy + 4, paint)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
        for ((label, s) in targets) {
            val yy = y(s)
            drawLine(C.Red.copy(alpha = .7f), Offset(left, yy), Offset(left + w, yy), 3f, pathEffect = dash)
            paint.color = C.Red.toArgb(); paint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(label, left + w, yy - 6, paint)
        }
        val path = Path().apply {
            moveTo(x(rs[0]), y(rs[0].seconds))
            rs.drop(1).forEach { lineTo(x(it), y(it.seconds)) }
        }
        drawPath(path, C.Sky, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
        for (r in rs) {
            val o = Offset(x(r), y(r.seconds))
            if (r.id == pb?.id) {
                val star = Path()
                for (i in 0 until 10) {
                    val rr = if (i % 2 == 0) 9.dp.toPx() else 4.dp.toPx()
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    val px = o.x + (cos(a) * rr).toFloat(); val py = o.y + (sin(a) * rr).toFloat()
                    if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                }
                star.close()
                drawPath(star, C.Red)
                paint.color = C.Red.toArgb(); paint.textAlign = Paint.Align.LEFT
                drawContext.canvas.nativeCanvas.drawText("PB", o.x + 8.dp.toPx(), o.y - 8.dp.toPx(), paint)
                continue
            }
            drawCircle(C.Navy, 4.5.dp.toPx(), o)
            if (r.id == sb?.id) {
                drawCircle(C.Amber, 8.dp.toPx(), o, style = Stroke(2.5.dp.toPx()))
                paint.color = C.Amber.toArgb(); paint.textAlign = Paint.Align.LEFT
                drawContext.canvas.nativeCanvas.drawText("SB", o.x + 9.dp.toPx(), o.y - 8.dp.toPx(), paint)
            }
        }
        paint.color = C.Muted.toArgb()
        paint.textAlign = Paint.Align.LEFT
        drawContext.canvas.nativeCanvas.drawText(formatDate(rs.first().date), left, size.height - 4, paint)
        paint.textAlign = Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText(formatDate(rs.last().date), left + w, size.height - 4, paint)
    }
}

private fun formatDate(d: java.time.LocalDate) = "%02d.%02d.%02d".format(d.dayOfMonth, d.monthValue, d.year % 100)

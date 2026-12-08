package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.RatingPoint
import com.abhinavxt.chessview.ui.theme.Numeric

private const val PAD = 0.08f
private const val MAX_DRAWN = 400

/**
 * Canvas positions for [points]: X by game index (even spacing), Y scaled to [min, max] with 8% padding top and
 * bottom (higher rating = smaller y). One point sits in the middle, a flat series on the middle line.
 */
internal fun chartPoints(points: List<RatingPoint>, width: Float, height: Float): List<Offset> {
    if (points.isEmpty()) return emptyList()
    val lo = points.minOf { it.rating }
    val hi = points.maxOf { it.rating }
    val n = points.size
    return points.mapIndexed { i, p ->
        val x = if (n == 1) width / 2 else width * i / (n - 1)
        val t = if (hi == lo) 0.5f else (p.rating - lo).toFloat() / (hi - lo)
        Offset(x, height * (1 - PAD - t * (1 - 2 * PAD)))
    }
}

/** Keeps at most about [max] indices, always including first, last and [keep]. */
internal fun sampleIndices(n: Int, max: Int, keep: Int): List<Int> {
    if (n <= max) return (0 until n).toList()
    val step = (n + max - 1) / max
    return ((0 until n step step) + (n - 1) + keep).distinct().sorted()
}

@Composable
fun RatingChart(points: List<RatingPoint>, modifier: Modifier = Modifier, label: String = "Rating") {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val textStyle = MaterialTheme.typography.labelSmall.merge(Numeric).copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val lo = points.minOfOrNull { it.rating }
    val hi = points.maxOfOrNull { it.rating }
    val peakIdx = points.indexOfFirst { it.rating == hi }
    val desc = when {
        points.isEmpty() -> "$label rating chart, no rated games"
        points.size == 1 -> "$label rating $lo, one game"
        else -> "$label rating, ${points.first().rating} to ${points.last().rating} over ${games(points.size)}, low $lo, peak $hi"
    }
    Canvas(modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = desc }) {
        if (lo == null || hi == null) return@Canvas
        val axisH = 18.dp.toPx() // room for the date labels
        val h = size.height - axisH
        // Left gutter for the min/max labels so they never sit under the line.
        val gutter = maxOf(measurer.measure(lo.toString(), textStyle).size.width, measurer.measure(hi.toString(), textStyle).size.width) + 6.dp.toPx()
        val plotW = size.width - gutter
        val all = chartPoints(points, plotW, h).map { it.copy(x = it.x + gutter) }
        val pts = sampleIndices(all.size, MAX_DRAWN, peakIdx).map { all[it] }
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
        val yMax = h * PAD
        val yMin = h * (1 - PAD)
        val lines = if (hi == lo) listOf(h / 2 to hi) else listOf(yMax to hi, yMin to lo)
        for ((y, v) in lines) {
            drawLine(grid, Offset(gutter, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash)
            val t = measurer.measure(v.toString(), textStyle)
            drawText(t, topLeft = Offset(0f, y - t.size.height / 2f))
        }
        if (pts.size > 1) {
            val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, h); lineTo(pts[0].x, h); close() }
            drawPath(area, Brush.verticalGradient(listOf(primary.copy(alpha = 0.25f), Color.Transparent), 0f, h))
            drawPath(line, primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawCircle(if (pts.size == 1) primary else secondary, 4.dp.toPx(), all[peakIdx])
        val first = measurer.measure(formatDate(points.first().endTime), textStyle)
        val last = measurer.measure(formatDate(points.last().endTime), textStyle)
        val ty = size.height - first.size.height
        drawText(first, topLeft = Offset(gutter, ty))
        if (points.size > 1) drawText(last, topLeft = Offset(size.width - last.size.width, ty))
    }
}

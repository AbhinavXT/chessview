package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.winPercent
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.theme.classification
import com.abhinavxt.chessview.ui.theme.of
import androidx.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

/** White win% per position (index = ply, [size] entries); null where that ply has no analysis yet. */
internal fun winSeries(rows: List<PlyAnalysisEntity>, size: Int): List<Float?> {
    val out = arrayOfNulls<Float>(size)
    for (r in rows) {
        if (r.ply !in 0 until size) continue
        val whiteToMove = r.fen.split(' ').getOrNull(1) != "b"
        if (r.cp != null || r.mate != null) out[r.ply] = winPercent(r.cp, r.mate, whiteToMove).toFloat()
    }
    return out.toList()
}

/** Short mark shown next to a move; null for a plain good move. */
internal fun labelGlyph(c: Classification?): String? = when (c) {
    Classification.BRILLIANT -> "!!"
    Classification.GREAT -> "!"
    Classification.BEST -> "★"
    Classification.EXCELLENT -> "✓"
    Classification.BOOK -> "Bk"
    Classification.MISS -> "×"
    Classification.INACCURACY -> "?!"
    Classification.MISTAKE -> "?"
    Classification.BLUNDER -> "??"
    Classification.GOOD, null -> null
}

internal fun labelName(c: Classification) = c.name.lowercase()

/** Index of the point nearest to [x] when [n] points are spread over [width]. */
internal fun plyAt(x: Float, width: Float, n: Int): Int =
    if (n <= 1 || width <= 0f) 0 else (x / width * (n - 1)).roundToInt().coerceIn(0, n - 1)

/** Positions (ply index) reached by a mistake or blunder; [labels] is per move, so move i leads to position i + 1. */
internal fun markerPlies(labels: List<Classification?>): List<Pair<Int, Classification>> =
    labels.mapIndexedNotNull { i, c -> if (c == Classification.MISTAKE || c == Classification.BLUNDER || c == Classification.MISS) (i + 1) to c else null }

/** Tap or drag to jump; [labels] (per move, optional) puts a dot on every mistake and blunder. */
@Composable
fun EvalGraph(
    winPercents: List<Float?>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labels: List<Classification?> = emptyList(),
) {
    val primary = MaterialTheme.colorScheme.primary
    val marker = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val n = winPercents.size
    val colours = MaterialTheme.classification
    val markers = remember(labels) { markerPlies(labels) }
    val now = winPercents.getOrNull(current)
    val desc = "Evaluation graph, White's winning chances" + (now?.let { ", ${it.roundToInt()} percent at the selected move" } ?: "") +
        if (markers.isEmpty()) "" else ", ${markers.size} mistakes or blunders marked"
    Canvas(
        modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = desc }
            .pointerInput(n) { detectTapGestures { onSelect(plyAt(it.x, size.width.toFloat(), n)) } }
            .pointerInput(n) { detectHorizontalDragGestures { change, _ -> change.consume(); onSelect(plyAt(change.position.x, size.width.toFloat(), n)) } },
    ) {
        fun x(i: Int) = if (n <= 1) size.width / 2 else size.width * i / (n - 1)
        fun y(v: Float) = size.height * (1 - v / 100f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
        drawLine(grid, Offset(0f, y(50f)), Offset(size.width, y(50f)), 1.dp.toPx(), pathEffect = dash)
        val pts = winPercents.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (pts.size > 1) {
            val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(primary.copy(alpha = 0.25f), Color.Transparent), 0f, size.height))
            drawPath(line, primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        for ((ply, c) in markers) winPercents.getOrNull(ply)?.let { drawCircle(colours.of(c), 3.dp.toPx(), Offset(x(ply), y(it))) }
        if (n > 0) {
            val cx = x(current.coerceIn(0, n - 1))
            drawLine(marker, Offset(cx, 0f), Offset(cx, size.height), 1.5.dp.toPx())
            now?.let { drawCircle(marker, 4.dp.toPx(), Offset(cx, y(it))) }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EvalGraphPreview() = ChessviewTheme {
    EvalGraph(
        listOf(50f, 52f, 55f, 54f, 30f, 28f, 70f, 72f), current = 4, onSelect = {},
        labels = listOf(null, null, null, Classification.BLUNDER, null, Classification.MISTAKE, null),
    )
}

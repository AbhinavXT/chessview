package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.theme.BoardCoordOnDark
import com.abhinavxt.chessview.ui.theme.BoardCoordOnLight
import com.abhinavxt.chessview.ui.theme.BoardDark
import com.abhinavxt.chessview.ui.theme.BoardLight
import com.abhinavxt.chessview.ui.theme.PieceBlackFill
import com.abhinavxt.chessview.ui.theme.PieceBlackStroke
import com.abhinavxt.chessview.ui.theme.PieceWhiteFill
import com.abhinavxt.chessview.ui.theme.PieceWhiteStroke

/** 64 entries, index 0 = a8, row-major; FEN letters (uppercase = White), null = empty. Junk input yields empty squares. */
internal fun parsePlacement(fen: String): List<Char?> {
    val out = ArrayList<Char?>(64)
    for (c in fen.substringBefore(' ')) {
        when {
            c == '/' -> Unit
            c in '1'..'8' -> repeat(c - '0') { out.add(null) }
            else -> out.add(c)
        }
    }
    return List(64) { out.getOrNull(it) }
}

private val PIECE_NAMES = mapOf('k' to "king", 'q' to "queen", 'r' to "rook", 'b' to "bishop", 'n' to "knight", 'p' to "pawn")

internal fun describePosition(cells: List<Char?>): String {
    fun side(white: Boolean) = PIECE_NAMES.mapNotNull { (t, name) ->
        val n = cells.count { it != null && it.lowercaseChar() == t && it.isUpperCase() == white }
        if (n == 0) null else "$n $name${if (n > 1) "s" else ""}"
    }.joinToString(", ")
    return "Final position. White: ${side(true)}. Black: ${side(false)}."
}

/** Centres in pixels of an arrow's tail and tip on a board of side [size]; null if [uci] is not a move. */
internal fun arrowGeometry(uci: String, flipped: Boolean, size: Float): Pair<Offset, Offset>? {
    if (uci.length < 4) return null
    fun centre(file: Char, rank: Char): Offset? {
        if (file !in 'a'..'h' || rank !in '1'..'8') return null
        val col = file - 'a'
        val row = 7 - (rank - '1')
        val sq = size / 8f
        return Offset(((if (flipped) 7 - col else col) + 0.5f) * sq, ((if (flipped) 7 - row else row) + 0.5f) * sq)
    }
    val from = centre(uci[0], uci[1]) ?: return null
    val to = centre(uci[2], uci[3]) ?: return null
    return if (from == to) null else from to to
}

private fun glyph(c: Char): String = when (c.lowercaseChar()) {
    'k' -> "♚"
    'q' -> "♛"
    'r' -> "♜"
    'b' -> "♝"
    'n' -> "♞"
    else -> "♟︎" // VS15 keeps the pawn from rendering as emoji
}

/** [highlight] = from/to square indices (0 = a8, row-major) of the last move. */
@Composable
fun ChessBoard(
    fen: String,
    flipped: Boolean,
    modifier: Modifier = Modifier,
    highlight: Pair<Int, Int>? = null,
    selected: Int? = null,
    targets: Set<Int> = emptySet(),
    onSquareTap: ((Int) -> Unit)? = null,
    /** UCI move and colour; drawn under the pieces, so they stay decorative (the move card says the same in text). */
    arrows: List<Pair<String, Color>> = emptyList(),
) {
    val cells = remember(fen) { parsePlacement(fen) }
    val desc = remember(cells, fen, onSquareTap != null) {
        if (onSquareTap == null) describePosition(cells)
        else "${if (fen.split(' ').getOrNull(1) == "b") "Black" else "White"} to move. Tap a piece, then a square. " + describePosition(cells).removePrefix("Final position. ")
    }
    val measurer = rememberTextMeasurer()
    val latestTap by rememberUpdatedState(onSquareTap)
    val tapModifier = if (onSquareTap == null) Modifier else Modifier.pointerInput(flipped) {
        detectTapGestures { o -> squareAtOffset(o.x, o.y, size.width.toFloat(), flipped)?.let { latestTap?.invoke(it) } }
    }
    Canvas(
        modifier.fillMaxWidth().widthIn(max = 480.dp).aspectRatio(1f).then(tapModifier).semantics { contentDescription = desc },
    ) {
        val sq = size.width / 8f
        val coordStyle = TextStyle(fontSize = (sq * 0.2f).toSp(), fontWeight = FontWeight.Bold)
        for (row in 0..7) for (col in 0..7) {
            // Screen (row from top, col from left) -> index into the a8-first array.
            val idx = squareAt(row, col, flipped)
            val light = (row + col) % 2 == 0
            val topLeft = Offset(col * sq, row * sq)
            drawRect(if (light) BoardLight else BoardDark, topLeft, Size(sq, sq))
            if (highlight != null && (idx == highlight.first || idx == highlight.second)) {
                drawRect(Color(0x66FFEB3B), topLeft, Size(sq, sq))
            }
            if (idx == selected) drawRect(Color(0x6600B0FF), topLeft, Size(sq, sq))
            val coord = coordStyle.copy(color = if (light) BoardCoordOnLight else BoardCoordOnDark)
            if (col == 0) drawText(measurer, ('1' + (7 - idx / 8)).toString(), topLeft + Offset(sq * 0.05f, sq * 0.03f), coord)
            if (row == 7) {
                val file = ('a' + idx % 8).toString()
                val l = measurer.measure(file, coord)
                drawText(measurer, file, topLeft + Offset(sq - l.size.width - sq * 0.05f, sq - l.size.height - sq * 0.03f), coord)
            }
            if (idx in targets) {
                val piece = cells[idx]
                val c = topLeft + Offset(sq / 2f, sq / 2f)
                val dot = if (light) Color(0x80000000) else Color(0xB3FFFFFF) // dark on light squares, light on dark
                if (piece != null) drawCircle(dot, sq * 0.46f, c, style = Stroke(width = sq * 0.07f))
                else drawCircle(dot, sq * 0.15f, c)
            }
        }
        for ((uci, colour) in arrows) {
            val (from, to) = arrowGeometry(uci, flipped, size.width) ?: continue
            val dir = (to - from).let { it / it.getDistance() }
            val head = sq * 0.38f
            val neck = to - dir * head
            val tail = from + dir * (sq * 0.2f)
            val c = colour.copy(alpha = 0.75f)
            drawLine(c, tail, neck, sq * 0.15f, StrokeCap.Butt)
            val side = Offset(-dir.y, dir.x) * (head * 0.6f)
            drawPath(Path().apply { moveTo(to.x, to.y); lineTo(neck.x + side.x, neck.y + side.y); lineTo(neck.x - side.x, neck.y - side.y); close() }, c)
        }
        for (row in 0..7) for (col in 0..7) {
            val idx = squareAt(row, col, flipped)
            val topLeft = Offset(col * sq, row * sq)
            val piece = cells[idx] ?: continue
            val white = piece.isUpperCase()
            val base = TextStyle(fontSize = (sq * 0.82f).toSp())
            val g = glyph(piece)
            val size = measurer.measure(g, base).size
            val at = topLeft + Offset((sq - size.width) / 2f, (sq - size.height) / 2f)
            drawText(measurer, g, at, base.copy(color = if (white) PieceWhiteFill else PieceBlackFill, drawStyle = Fill))
            drawText(measurer, g, at, base.copy(color = if (white) PieceWhiteStroke else PieceBlackStroke, drawStyle = Stroke(width = sq * 0.04f)))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChessBoardArrowPreview() = ChessviewTheme {
    ChessBoard(
        "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2", flipped = false,
        highlight = 52 to 36, arrows = listOf("b8c6" to Color(0xFF1B7A43), "f1b5" to Color(0xFFBA1A1A)),
    )
}

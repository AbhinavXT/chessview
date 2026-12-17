package com.abhinavxt.chessview.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.abhinavxt.chessview.R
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
import com.abhinavxt.chessview.ui.theme.LocalBoardColors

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

internal fun describePosition(cells: List<Char?>, label: String = "Final position"): String {
    if (cells.all { it == null }) return "Pieces hidden."
    fun side(white: Boolean) = PIECE_NAMES.mapNotNull { (t, name) ->
        val n = cells.count { it != null && it.lowercaseChar() == t && it.isUpperCase() == white }
        if (n == 0) null else "$n $name${if (n > 1) "s" else ""}"
    }.joinToString(", ")
    return "$label. White: ${side(true)}. Black: ${side(false)}."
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

private val PIECE_RES = mapOf(
    'K' to R.drawable.piece_wk, 'Q' to R.drawable.piece_wq, 'R' to R.drawable.piece_wr, 'B' to R.drawable.piece_wb, 'N' to R.drawable.piece_wn, 'P' to R.drawable.piece_wp,
    'k' to R.drawable.piece_bk, 'q' to R.drawable.piece_bq, 'r' to R.drawable.piece_br, 'b' to R.drawable.piece_bb, 'n' to R.drawable.piece_bn, 'p' to R.drawable.piece_bp,
)

private const val PIECE_ORDER = "KQRBNPkqrbnp"
private const val SLIDE_MS = 180
private val BoardShape = RoundedCornerShape(10.dp)

/** Arrow as one closed outline (round tail, shaft, head) so translucency does not double up where parts overlap. */
private fun arrowPath(from: Offset, to: Offset, sq: Float): Path {
    val d = (to - from).let { it / it.getDistance() }
    val n = Offset(-d.y, d.x)
    val w = sq * 0.075f
    val headLen = sq * 0.38f
    val neck = to - d * headLen
    val tail = from + d * (sq * 0.2f)
    val a = Math.toDegrees(kotlin.math.atan2(d.y.toDouble(), d.x.toDouble())).toFloat()
    return Path().apply {
        moveTo(tail.x - n.x * w, tail.y - n.y * w)
        lineTo(neck.x - n.x * w, neck.y - n.y * w)
        lineTo(neck.x - n.x * headLen * 0.6f, neck.y - n.y * headLen * 0.6f)
        lineTo(to.x, to.y)
        lineTo(neck.x + n.x * headLen * 0.6f, neck.y + n.y * headLen * 0.6f)
        lineTo(neck.x + n.x * w, neck.y + n.y * w)
        lineTo(tail.x + n.x * w, tail.y + n.y * w)
        arcTo(Rect(tail, w), a + 90f, 180f, false)
        close()
    }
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
    /** Squares to ring in amber (pieces a mistake left hanging); decorative, the move card says the same in text. */
    marks: Set<Int> = emptySet(),
    onSquareTap: ((Int) -> Unit)? = null,
    /** UCI move and colour; drawn under the pieces, so they stay decorative (the move card says the same in text). */
    arrows: List<Pair<String, Color>> = emptyList(),
    /** Draw no pieces (blindfold play); [fen] stays the real position. */
    hidePieces: Boolean = false,
    /** False during a puzzle, where the position is not final. */
    finalPosition: Boolean = true,
) {
    val cells = remember(fen, hidePieces) { if (hidePieces) List(64) { null } else parsePlacement(fen) }
    val desc = remember(cells, fen, onSquareTap != null, finalPosition) {
        if (onSquareTap == null) describePosition(cells, if (finalPosition) "Final position" else "Position")
        else "${if (fen.split(' ').getOrNull(1) == "b") "Black" else "White"} to move. Tap a piece, then a square. " + describePosition(cells, "Position")
    }
    val measurer = rememberTextMeasurer()
    val latestTap by rememberUpdatedState(onSquareTap)
    val tapModifier = if (onSquareTap == null) Modifier else Modifier.pointerInput(flipped) {
        detectTapGestures { o -> squareAtOffset(o.x, o.y, size.width.toFloat(), flipped)?.let { latestTap?.invoke(it) } }
    }
    val boardColors = LocalBoardColors.current
    val painters = PIECE_ORDER.map { painterResource(PIECE_RES.getValue(it)) } // painterResource caches the vector; the list is tiny
    val resolver = LocalContext.current.contentResolver
    // Compared during composition so the first frame of a new position already starts the slide from the old one.
    val previousFen = remember { arrayOf(fen) }
    val motion = remember(fen) {
        // Read per motion so turning animations off in system settings applies without a restart.
        val animationsOn = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val m = if (animationsOn) detectMotion(previousFen[0], fen) else null
        previousFen[0] = fen
        m?.let { it to Animatable(0f) }
    }
    LaunchedEffect(motion) { motion?.second?.animateTo(1f, tween(SLIDE_MS, easing = FastOutSlowInEasing)) }
    val checkSq = remember(fen) { checkedKingSquare(fen) }

    Spacer(
        modifier.fillMaxWidth().widthIn(max = 480.dp).aspectRatio(1f)
            .shadow(3.dp, BoardShape, clip = true)
            .then(tapModifier).semantics { contentDescription = desc }
            .drawWithCache {
                val sq = size.width / 8f
                val bc = boardColors
                val coordStyle = TextStyle(fontSize = (sq * 0.19f).toSp(), fontWeight = FontWeight.Medium)
                val ranks = Array(8) { row ->
                    val light = row % 2 == 0
                    measurer.measure(('1' + (7 - squareAt(row, 0, flipped) / 8)).toString(), coordStyle.copy(color = if (light) bc.coordOnLight else bc.coordOnDark))
                }
                val files = Array(8) { col ->
                    val light = (7 + col) % 2 == 0
                    measurer.measure(('a' + squareAt(7, col, flipped) % 8).toString(), coordStyle.copy(color = if (light) bc.coordOnLight else bc.coordOnDark))
                }
                val arrowPaths = arrows.mapNotNull { (uci, colour) -> arrowGeometry(uci, flipped, size.width)?.let { (f, t) -> arrowPath(f, t, sq) to colour } }
                fun topLeftOf(idx: Int): Offset {
                    val i = if (flipped) 63 - idx else idx
                    return Offset((i % 8) * sq, (i / 8) * sq)
                }
                val glow = checkSq?.let { k ->
                    val c = topLeftOf(k) + Offset(sq / 2f, sq / 2f)
                    Brush.radialGradient(listOf(Color(0xE6FF2D2D), Color(0x99E03030), Color(0x00E03030)), c, sq * 0.7f) to c
                }
                val frame = lerp(bc.dark, Color.Black, 0.3f)
                val pieceSize = Size(sq * 0.96f, sq * 0.96f)
                val inset = Offset(sq * 0.02f, sq * 0.02f)

                onDrawBehind {
                    for (row in 0..7) for (col in 0..7) {
                        val idx = squareAt(row, col, flipped)
                        val light = (row + col) % 2 == 0
                        val topLeft = Offset(col * sq, row * sq)
                        drawRect(if (light) bc.light else bc.dark, topLeft, Size(sq, sq))
                        if (highlight != null && (idx == highlight.first || idx == highlight.second)) drawRect(bc.lastMove, topLeft, Size(sq, sq))
                        if (idx == selected) drawRect(bc.selection, topLeft, Size(sq, sq))
                        if (col == 0) drawText(ranks[row], topLeft = topLeft + Offset(sq * 0.06f, sq * 0.03f))
                        if (row == 7) drawText(files[col], topLeft = topLeft + Offset(sq - files[col].size.width - sq * 0.06f, sq - files[col].size.height - sq * 0.03f))
                    }
                    glow?.let { (brush, c) -> drawCircle(brush, sq * 0.7f, c) }
                    for ((path, colour) in arrowPaths) drawPath(path, colour, alpha = 0.8f)

                    val p = motion?.second?.value ?: 1f
                    val moving = if (motion != null && p < 1f) motion.first else null
                    fun piece(c: Char, at: Offset, alpha: Float = 1f) {
                        val i = PIECE_ORDER.indexOf(c)
                        if (i < 0) return // unknown letter in a malformed FEN: leave the square empty
                        translate(at.x + inset.x, at.y + inset.y) { with(painters[i]) { draw(pieceSize, alpha) } }
                    }
                    for (idx in 0..63) {
                        val c = cells[idx] ?: continue
                        if (moving != null && (moving.captured?.first == idx || moving.slides.any { it.to == idx })) continue
                        piece(c, topLeftOf(idx))
                    }
                    if (moving != null) {
                        moving.captured?.let { (sqIdx, c) -> piece(c, topLeftOf(sqIdx), if (moving.reversed) p else 1f - p) }
                        // A promoting pawn slides as a pawn, then crossfades to the new piece over the last 40%.
                        val fade = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
                        for (s in moving.slides) {
                            val at = topLeftOf(s.from) + (topLeftOf(s.to) - topLeftOf(s.from)) * p
                            if (s.end == s.piece) piece(s.piece, at) else { piece(s.piece, at, 1f - fade); piece(s.end, at, fade) }
                        }
                    }
                    // Markers go above the pieces so a capture ring stays visible.
                    for (idx in targets) {
                        val tl = topLeftOf(idx)
                        val light = (idx / 8 + idx % 8) % 2 == 0
                        val dot = if (light) bc.dotOnLight else bc.dotOnDark
                        val c = tl + Offset(sq / 2f, sq / 2f)
                        if (cells[idx] != null) drawCircle(dot, sq * 0.45f, c, style = Stroke(width = sq * 0.08f))
                        else drawCircle(dot, sq * 0.14f, c)
                    }
                    for (idx in marks) drawCircle(Color(0xFFFFB300), sq * 0.44f, topLeftOf(idx) + Offset(sq / 2f, sq / 2f), style = Stroke(width = sq * 0.07f))
                    // Inset by half the stroke so the whole line stays inside the clipped board.
                    val half = sq * 0.015f
                    drawRoundRect(frame.copy(alpha = 0.55f), Offset(half, half), Size(size.width - half * 2, size.height - half * 2), CornerRadius(10.dp.toPx() - half), Stroke(width = sq * 0.03f))
                }
            },
    )
}

@Preview(showBackground = true)
@Composable
private fun ChessBoardArrowPreview() = ChessviewTheme {
    ChessBoard(
        "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2", flipped = false,
        highlight = 52 to 36, arrows = listOf("b8c6" to Color(0xFF1B7A43), "f1b5" to Color(0xFFBA1A1A)),
    )
}

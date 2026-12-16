package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.VALUE
import com.abhinavxt.chessview.chess.isHanging
import com.abhinavxt.chessview.chess.materialSwing
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import kotlin.math.exp

/** Declaration order is display order (summary table). Stored by name, so reordering is safe. */
enum class Classification { BRILLIANT, GREAT, BEST, EXCELLENT, GOOD, BOOK, INACCURACY, MISTAKE, MISS, BLUNDER }

/** Bump when the rules change; the Reclassifier relabels stored games below this. */
const val CLASSIFIER_VERSION = 2

/** Null for a missing or unknown stored name (e.g. written by a newer version). */
fun parseClassification(name: String?): Classification? = Classification.entries.firstOrNull { it.name == name }

/** The labels that cost something: inaccuracy, mistake, miss, blunder. */
val Classification.isFlaw get() = this == Classification.INACCURACY || this == Classification.MISTAKE ||
    this == Classification.MISS || this == Classification.BLUNDER

/** Drop in the mover's win probability, in win% points. The only place thresholds live. */
object Thresholds {
    const val INACCURACY = 5.0
    const val MISTAKE = 10.0
    const val BLUNDER = 15.0
    const val EXCELLENT = 2.0 // drop below this is "excellent"
    const val GREAT_GAP = 10.0 // best move beats the second line by this much win%
    const val GREAT_MAX_WIN_ALT = 80.0 // the second line must not keep a clearly winning position
    const val BRILLIANT_MAX_WIN_BEFORE = 97.0 // already winning: a sacrifice is not brilliant
    const val BRILLIANT_MIN_WIN_AFTER = 50.0 // and it must not leave the mover worse
    const val BRILLIANT_MIN_SWING = -2 // material swing over the engine line that makes it a sacrifice
}

/** White's win% (0..100) from a White-POV eval. Lichess formula, cp clamped to +-1000. Mate wins outright. */
fun winPercent(cp: Int?, mate: Int?, whiteToMove: Boolean): Double = when {
    // mate == 0 means the side to move is mated
    mate == 0 -> if (whiteToMove) 0.0 else 100.0
    mate != null -> if (mate > 0) 100.0 else 0.0
    cp != null -> 50 + 50 * (2 / (1 + exp(-0.00368208 * cp.coerceIn(-1000, 1000))) - 1)
    else -> error("eval has neither cp nor mate")
}

/** Mover's win% lost by the move; both arguments are White win%. */
fun winDrop(whiteWinBefore: Double, whiteWinAfter: Double, moverIsWhite: Boolean): Double =
    if (moverIsWhite) whiteWinBefore - whiteWinAfter else whiteWinAfter - whiteWinBefore

/** [givesMate]: the move checkmates, which is always best whatever the engine's preferred mate or the win% rounding. */
fun classify(move: String, bestMove: String?, drop: Double, givesMate: Boolean = false): Classification = when {
    givesMate || move == bestMove -> Classification.BEST
    drop >= Thresholds.BLUNDER -> Classification.BLUNDER
    drop >= Thresholds.MISTAKE -> Classification.MISTAKE
    drop >= Thresholds.INACCURACY -> Classification.INACCURACY
    drop < Thresholds.EXCELLENT -> Classification.EXCELLENT
    else -> Classification.GOOD
}

private fun whiteToMove(fen: String) = fen.split(' ').getOrNull(1) != "b"

private fun pieceTotal(fen: String) = fen.substringBefore(' ').count { it.isLetter() }

/**
 * One label per row (null where there is no move). [rows] must be complete and sorted by ply, each with a score.
 * [isBook] says whether the position of row `ply` is a known opening position. Precedence: book, mate/brilliant/great,
 * best, miss, blunder/mistake/inaccuracy, excellent, good.
 */
fun classifyGame(rows: List<PlyAnalysisEntity>, isBook: (ply: Int) -> Boolean = { false }): List<Classification?> {
    val white = rows.map { whiteToMove(it.fen) }
    val win = rows.indices.map { winPercent(rows[it].cp, rows[it].mate, white[it]) }
    fun mover(i: Int, w: Double) = if (white[i]) w else 100 - w
    val drops = rows.indices.map { i -> if (i + 1 < rows.size) winDrop(win[i], win[i + 1], white[i]) else 0.0 }
    var inBook = true
    return rows.indices.map { i ->
        val r = rows[i]
        val move = r.move
        if (move == null || i + 1 >= rows.size) return@map null
        val drop = drops[i]
        inBook = inBook && isBook(i + 1)
        val prev = rows.getOrNull(i - 1)
        // shortcut: piece count misses en passant (same count change but different square) and promotion captures; fine for a label
        val prevCaptured = prev != null && pieceTotal(prev.fen) > pieceTotal(r.fen)
        val gaveMate = rows[i + 1].mate == 0
        when {
            inBook && drop < Thresholds.INACCURACY -> Classification.BOOK
            gaveMate -> Classification.BEST
            isBrilliant(r, rows[i + 1], drop, mover(i, win[i]), mover(i, win[i + 1])) -> Classification.BRILLIANT
            move == r.bestMove && (r.cp2 != null || r.mate2 != null) && !(prevCaptured && prev?.move?.substring(2, 4) == move.substring(2, 4)) &&
                mover(i, winPercent(r.cp2, r.mate2, white[i])).let { alt ->
                    mover(i, win[i]) - alt >= Thresholds.GREAT_GAP && alt < Thresholds.GREAT_MAX_WIN_ALT } -> Classification.GREAT
            move == r.bestMove -> Classification.BEST
            drop >= Thresholds.MISTAKE && prev != null && drops[i - 1] >= Thresholds.MISTAKE &&
                mover(i, win[i + 1]) >= mover(i, win[i - 1]) - Thresholds.INACCURACY -> Classification.MISS
            else -> classify(move, r.bestMove, drop)
        }
    }
}

/** A near-best move of a knight or bigger that gives up material (hangs the piece or loses it over the engine line) and does not leave the mover worse. */
private fun isBrilliant(r: PlyAnalysisEntity, next: PlyAnalysisEntity, drop: Double, winBefore: Double, winAfter: Double): Boolean = try {
    val move = r.move!!
    val pos = Position.fromFen(r.fen)
    val piece = pos.pieceAt(move.substring(0, 2))!!.uppercaseChar()
    val captured = pos.pieceAt(move.substring(2, 4))?.uppercaseChar()
    val after = pos.play(move)
    drop < Thresholds.EXCELLENT && (VALUE[piece] ?: 0) >= 3 && piece != 'K' && !pos.isCheck() &&
        winBefore < Thresholds.BRILLIANT_MAX_WIN_BEFORE && winAfter >= Thresholds.BRILLIANT_MIN_WIN_AFTER &&
        (captured == null || (VALUE[captured] ?: 0) < (VALUE[piece] ?: 0)) &&
        (isHanging(after, move.substring(2, 4)) ||
            (materialSwing(r.fen, listOf(move) + next.pv.split(' ').filter { it.isNotEmpty() }, 4) ?: 0) <= Thresholds.BRILLIANT_MIN_SWING)
} catch (_: RuntimeException) { false }

/** Puzzle selection and answer checking, in mover win% points. */
object PuzzleRules {
    const val MIN_WIN_BEFORE = 10.0 // skip positions already lost
    const val ACCEPT = Thresholds.INACCURACY // a move this close to the best line counts as solved
    const val LINES = 3 // MultiPV width at generation
    const val MAX_ACCEPTED = 2 // more accepted lines than this = no single idea to find; skip
}

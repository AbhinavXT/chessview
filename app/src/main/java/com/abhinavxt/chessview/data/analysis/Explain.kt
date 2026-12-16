package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Pin
import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.VALUE
import com.abhinavxt.chessview.chess.forkTargets
import com.abhinavxt.chessview.chess.isHanging
import com.abhinavxt.chessview.chess.materialSwing
import com.abhinavxt.chessview.chess.newPins
import com.abhinavxt.chessview.chess.newQueenPins
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import kotlin.math.abs

enum class ExplanationKind { MISSED_MATE, ALLOWS_MATE, HANGS_PIECE, BAD_CAPTURE, ALLOWS_FORK, MISSED_FORK, MISSED_PIN, ALLOWS_PIN, MISSED_MATERIAL, ALLOWS }

/** [arrow] is a UCI move to draw: green for what was missed, red for what is allowed. */
data class Explanation(val kind: ExplanationKind, val text: String, val arrow: String?)

private const val MIN_HANGING_VALUE = 3 // a minor piece or better
private const val MIN_MATERIAL_SWING = 2 // two pawns' worth
internal val NAMES = mapOf('P' to "pawn", 'N' to "knight", 'B' to "bishop", 'R' to "rook", 'Q' to "queen", 'K' to "king")

/** True when a White-POV [mate] score (0 = side to move is mated) is a win for the given colour. */
private fun mateFavours(mate: Int?, whiteToMove: Boolean, forWhite: Boolean): Boolean =
    mate != null && (if (mate == 0) !whiteToMove else mate > 0) == forWhite

internal fun pv(row: PlyAnalysisEntity) = row.pv.split(' ').filter { it.isNotEmpty() }

/** SAN of [ucis] played from [fen], as a player writes it: only a line that starts with Black gets a leading ellipsis. */
internal fun sanLine(fen: String, ucis: List<String>): String {
    var pos = Position.fromFen(fen)
    val lead = if (pos.whiteToMove) "" else "…"
    return lead + ucis.joinToString(" ") { u -> pos.uciToSan(u).also { pos = pos.play(u) } }
}

private fun isCapture(pos: Position, uci: String): Boolean {
    val from = pos.pieceAt(uci.substring(0, 2)) ?: return false
    val target = pos.pieceAt(uci.substring(2, 4))
    return target != null || (from.uppercaseChar() == 'P' && uci[0] != uci[2])
}

private fun forkText(pos: Position, uci: String, targets: List<String>): String {
    val hit = targets.joinToString(" and ") { sq ->
        val name = NAMES.getValue(pos.play(uci).pieceAt(sq)!!.uppercaseChar())
        if (name == "king") "the king" else "the $name on $sq"
    }
    return "${sanLine(pos.fen, listOf(uci))} hits $hit"
}

/**
 * The hangs and fork rules treat absolutely pinned pieces as unable to capture or defend (see isHanging); relative
 * pins (to the queen) are not, since such a piece can legally move. Missed mate, fork and pin fire only for a MISTAKE or BLUNDER (the stricter reading: an inaccuracy that still
 * keeps the mate or the win is not worth a "missed" claim).
 *
 * One plain-language reason for a move, or null. [before] is the row of the position the move was played from and
 * [after] the next row (its best move and pv are the opponent's reply). First matching rule wins; a rule that throws
 * on odd data is skipped.
 */
fun explain(before: PlyAnalysisEntity, after: PlyAnalysisEntity, classification: Classification?): Explanation? {
    if (classification == null) return null
    val played = before.move ?: return null
    val bad = classification == Classification.MISTAKE || classification == Classification.BLUNDER || classification == Classification.MISS
    val notBest = classification.isFlaw || classification == Classification.GOOD || classification == Classification.EXCELLENT
    val rules: List<() -> Explanation?> = listOf(
        { if (bad) missedMate(before, after) else null },
        { if (notBest) allowsMate(before, after) else null },
        { if (bad) hangsPiece(before, after, played) else null },
        { if (bad) badCapture(before, after, played) else null },
        { if (bad) allowsFork(after) else null },
        { if (bad) missedFork(before) else null },
        { if (bad) missedPin(before, after, played) else null },
        { if (bad) allowsQueenPin(after) else null },
        { if (bad) missedMaterial(before, after, played) else null },
        { if (bad) allows(after) else null },
    )
    return rules.firstNotNullOfOrNull { rule -> try { rule() } catch (_: RuntimeException) { null } }
}

private fun missedMate(before: PlyAnalysisEntity, after: PlyAnalysisEntity): Explanation? {
    val white = Position.fromFen(before.fen).whiteToMove
    val best = before.bestMove ?: return null
    if (before.mate == null || before.mate == 0) return null
    if (!mateFavours(before.mate, white, white) || mateFavours(after.mate, !white, white)) return null
    return Explanation(ExplanationKind.MISSED_MATE, "Missed mate in ${abs(before.mate)}: ${sanLine(before.fen, listOf(best))}", best)
}

private fun allowsMate(before: PlyAnalysisEntity, after: PlyAnalysisEntity): Explanation? {
    val white = Position.fromFen(before.fen).whiteToMove
    val mate = after.mate ?: return null
    if (!mateFavours(mate, !white, !white) || mateFavours(before.mate, white, !white)) return null
    val line = pv(after).ifEmpty { listOfNotNull(after.bestMove) }.take(minOf(2 * abs(mate) - 1, 6))
    if (line.isEmpty()) return null
    return Explanation(ExplanationKind.ALLOWS_MATE, "Allows mate in ${abs(mate)}: ${sanLine(after.fen, line)}", line[0])
}

private fun hangsPiece(before: PlyAnalysisEntity, after: PlyAnalysisEntity, played: String): Explanation? {
    val pos = Position.fromFen(after.fen)
    val best = after.bestMove ?: return null
    val x = best.substring(2, 4)
    val piece = pos.pieceAt(x) ?: return null
    if (pos.whiteToMove == piece.isUpperCase() || (VALUE[piece.uppercaseChar()] ?: 0) < MIN_HANGING_VALUE) return null
    if (!isHanging(pos, x)) return null
    val name = NAMES.getValue(piece.uppercaseChar())
    val take = sanLine(after.fen, listOf(best))
    val text = when {
        x == played.substring(2, 4) -> "Moves the $name to $x, where it can be taken ($take)"
        pos.attackersOf(x, piece.isUpperCase()).isEmpty() -> "Leaves the $name on $x unprotected ($take)"
        else -> "Leaves the $name on $x attacked by a cheaper piece ($take)"
    }
    return Explanation(ExplanationKind.HANGS_PIECE, text, best)
}

private fun badCapture(before: PlyAnalysisEntity, after: PlyAnalysisEntity, played: String): Explanation? {
    if (!isCapture(Position.fromFen(before.fen), played)) return null
    val reply = pv(after)
    if (reply.isEmpty()) return null
    val swing = materialSwing(before.fen, listOf(played) + reply, 4) ?: return null
    if (swing > -MIN_MATERIAL_SWING) return null
    val text = "${sanLine(before.fen, listOf(played))} loses material: ${sanLine(after.fen, reply.take(1))}"
    return Explanation(ExplanationKind.BAD_CAPTURE, text, reply[0])
}

private fun allowsFork(after: PlyAnalysisEntity): Explanation? {
    val best = after.bestMove ?: return null
    val pos = Position.fromFen(after.fen)
    val targets = forkTargets(pos, best)
    if (targets.size < 2) return null
    return Explanation(ExplanationKind.ALLOWS_FORK, "Allows a fork: ${forkText(pos, best, targets)}", best)
}

private fun missedFork(before: PlyAnalysisEntity): Explanation? {
    val best = before.bestMove ?: return null
    val pos = Position.fromFen(before.fen)
    val targets = forkTargets(pos, best)
    if (targets.size < 2) return null
    return Explanation(ExplanationKind.MISSED_FORK, "Missed a fork: ${forkText(pos, best, targets)}", best)
}

/** The best move pins a piece to the king and the engine line wins material that the played move did not. */
private fun missedPin(before: PlyAnalysisEntity, after: PlyAnalysisEntity, played: String): Explanation? {
    val best = before.bestMove ?: return null
    val pos = Position.fromFen(before.fen)
    val bestLine = pv(before)
    // The gain must come from taking the pinned piece on the line's third ply, else the pin is not the reason.
    // Absolute pins come first; a pin to the queen needs the same evidence, and the line may take the pinned piece or the queen.
    val third = bestLine.getOrNull(2)?.substring(2, 4)
    val pin = newPins(pos, best).firstOrNull { third == it.pinned }?.let { it to "king" }
        ?: newQueenPins(pos, best).firstOrNull { takesPinTarget(before.fen, bestLine, it) }?.let { it to "queen" }
        ?: return null
    val gain = materialSwing(before.fen, bestLine, 3) ?: return null
    if (gain < MIN_MATERIAL_SWING) return null
    val got = materialSwing(before.fen, listOf(played) + pv(after), 3) ?: return null
    if (got >= gain - 1) return null
    val (p, target) = pin
    val name = NAMES.getValue(pos.pieceAt(p.pinned)!!.uppercaseChar())
    return Explanation(ExplanationKind.MISSED_PIN, "Missed a pin: ${sanLine(before.fen, listOf(best))} pins the $name on ${p.pinned} to the $target", best)
}

/** The third ply of [line] (played from [fen]) captures the piece [pin] pins or the queen it pins to, as they stood after the first ply. */
private fun takesPinTarget(fen: String, line: List<String>, pin: Pin): Boolean {
    val third = line.getOrNull(2) ?: return false
    val sq = third.substring(2, 4)
    val start = Position.fromFen(fen).play(line[0])
    val now = start.play(line[1])
    val piece = now.pieceAt(sq) ?: return false
    return (sq == pin.pinned && piece == start.pieceAt(pin.pinned)) ||
        (sq == pin.target && piece.uppercaseChar() == 'Q' && piece == start.pieceAt(pin.target))
}

/** The opponent's best reply pins a piece to our queen and its line wins material by taking the pinned piece or the queen. */
private fun allowsQueenPin(after: PlyAnalysisEntity): Explanation? {
    val best = after.bestMove ?: return null
    val pos = Position.fromFen(after.fen)
    val line = pv(after)
    if (line.firstOrNull() != best) return null
    val third = line.getOrNull(2)?.substring(2, 4)
    val pin = newQueenPins(pos, best).firstOrNull { takesPinTarget(after.fen, line, it) } ?: return null
    val gain = materialSwing(after.fen, line, 3) ?: return null
    if (gain < MIN_MATERIAL_SWING) return null
    val name = NAMES.getValue(pos.pieceAt(pin.pinned)!!.uppercaseChar())
    return Explanation(ExplanationKind.ALLOWS_PIN, "This allows ${sanLine(after.fen, listOf(best))}, pinning the $name on ${pin.pinned} to the queen", best)
}

private fun missedMaterial(before: PlyAnalysisEntity, after: PlyAnalysisEntity, played: String): Explanation? {
    val bestLine = pv(before)
    if (bestLine.isEmpty()) return null
    val gain = materialSwing(before.fen, bestLine, 3) ?: return null
    if (gain < MIN_MATERIAL_SWING) return null
    val got = materialSwing(before.fen, listOf(played) + pv(after), 3) ?: return null
    if (got >= gain - 1) return null
    return Explanation(ExplanationKind.MISSED_MATERIAL, "Missed winning material: ${sanLine(before.fen, bestLine.take(1))}", bestLine[0])
}

private fun allows(after: PlyAnalysisEntity): Explanation? {
    val line = pv(after).ifEmpty { listOfNotNull(after.bestMove) }.take(3)
    if (line.isEmpty()) return null
    val first = sanLine(after.fen, line.take(1))
    val text = if (line.size > 1) "Allows $first (best reply: ${sanLine(after.fen, line)})" else "Allows $first"
    return Explanation(ExplanationKind.ALLOWS, text, line[0])
}

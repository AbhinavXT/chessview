package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.Threat
import com.abhinavxt.chessview.chess.ThreatKind
import com.abhinavxt.chessview.chess.looseSquares
import com.abhinavxt.chessview.chess.materialSwing
import com.abhinavxt.chessview.chess.passTurn
import com.abhinavxt.chessview.chess.threats
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.Spent

enum class Cause { HUNG_PIECE, IGNORED_THREAT, LAST_MOVE_BLINDNESS, ALLOWED_TACTIC, MISSED_TACTIC, BAD_TRADE, POSITIONAL }

/** [lines] are ordered plain-English facts (at most 4), [marks] squares to ring, [refutation] the opponent's reply line in UCI. */
data class Insight(val cause: Cause?, val lines: List<String>, val tip: String?, val marks: Set<String>, val refutation: List<String>)

private const val MAX_LINES = 4
private const val LOW_CLOCK_SECS = 20
private const val LOW_CLOCK_SHARE = 0.1
private const val QUICK_MOVE_SECS = 3
private const val MIN_SWING = 2 // two pawns, as in Explain
private val NONE = Insight(null, emptyList(), null, emptySet(), emptyList())

private val TIPS = mapOf(
    Cause.HUNG_PIECE to "Before you let go of a move: which of my pieces are undefended or attacked more than defended?",
    Cause.IGNORED_THREAT to "First question every move: what does my opponent's last move threaten?",
    Cause.LAST_MOVE_BLINDNESS to "List the squares the piece that just moved now attacks.",
    Cause.MISSED_TACTIC to "Checks, captures, threats: look for yours before anything else.",
    Cause.ALLOWED_TACTIC to "After choosing a move, check your opponent's checks, captures and threats.",
    Cause.BAD_TRADE to "Count attackers and defenders before you capture.",
    Cause.POSITIONAL to "Compare two or three candidate moves; prefer the one that improves your worst piece.",
)

/** Mover's win% to a short phrase; the bands mirror around 50. */
internal fun band(win: Double) = when {
    win >= 90 -> "winning"; win >= 70 -> "clearly better"; win >= 55 -> "slightly better"; win >= 45 -> "equal"
    win >= 30 -> "slightly worse"; win >= 10 -> "clearly worse"; else -> "losing"
}

private fun material(swing: Int) = when { swing >= 9 -> "a queen"; swing >= 5 -> "a rook"; swing >= 3 -> "a piece"; else -> "two pawns" }

private fun clock(secs: Int) = "%d:%02d".format(secs / 60, secs % 60)

private fun Position.name(sq: String) = NAMES.getValue(pieceAt(sq)!!.uppercaseChar())

private val MISSED = setOf(ExplanationKind.MISSED_MATE, ExplanationKind.MISSED_FORK, ExplanationKind.MISSED_PIN, ExplanationKind.MISSED_MATERIAL)
private val ALLOWED = setOf(ExplanationKind.ALLOWS_MATE, ExplanationKind.ALLOWS_FORK, ExplanationKind.ALLOWS_PIN)

/**
 * Why a flawed move was bad, from stored rows only (no engine): [before] is the row of the position it was played from,
 * [after] the next row (its best move and pv are the opponent's reply), [prev] the row before [before] (the opponent's last move).
 * [clockLeft] is the mover's clock before the move and [baseSecs] the time control's base, both optional.
 * Null cause and no lines for a move that is not a flaw.
 */
fun insight(
    prev: PlyAnalysisEntity?, before: PlyAnalysisEntity, after: PlyAnalysisEntity, cls: Classification?,
    spent: Spent?, clockLeft: Int?, baseSecs: Int? = null,
): Insight {
    val played = before.move ?: return NONE
    if (cls == null || !cls.isFlaw) return NONE
    return try { build(prev, before, after, cls, played, spent, clockLeft, baseSecs) } catch (_: RuntimeException) { NONE }
}

private fun build(
    prev: PlyAnalysisEntity?, before: PlyAnalysisEntity, after: PlyAnalysisEntity, cls: Classification,
    played: String, spent: Spent?, clockLeft: Int?, baseSecs: Int?,
): Insight {
    val posBefore = Position.fromFen(before.fen)
    val posAfter = Position.fromFen(after.fen)
    val white = posBefore.whiteToMove
    val refutation = pv(after)
    val reply = after.bestMove ?: refutation.firstOrNull()
    val replyTo = reply?.substring(2, 4)
    val san = before.san ?: sanLine(before.fen, listOf(played))
    val expl = explain(before, after, cls)

    val aWas = winPercent(before.cp, before.mate, white).let { if (white) it else 100 - it }
    val aNow = winPercent(after.cp, after.mate, !white).let { if (white) it else 100 - it }

    val ourNow = looseSquares(posAfter, white)
    val ourThen = looseSquares(posBefore, white)
    val newlyHanging = ourNow.hanging - ourThen.hanging.toSet()
    val newlyLoose = ourNow.loose - ourThen.loose.toSet()
    val marks = (newlyHanging + newlyLoose).toSet()

    val threat: Threat? = if (reply == null) null else threats(before.fen).firstOrNull {
        it.uci == reply || (it.kind == ThreatKind.WIN_PIECE && it.uci.substring(2, 4) == replyTo)
    }
    val swing = materialSwing(before.fen, listOf(played) + refutation, 6)
    val matedIn = after.mate != null && after.mate != 0 && (after.mate > 0) != white || (after.mate == 0 && posAfter.whiteToMove == white)
    val lastTo = prev?.move?.substring(2, 4)
    val blind = lastTo != null && reply != null && (reply.substring(0, 2) == lastTo || replyTo == lastTo || threat?.uci?.substring(0, 2) == lastTo)

    val cause = when {
        replyTo != null && replyTo in newlyHanging || (expl?.kind == ExplanationKind.HANGS_PIECE && threat == null) -> Cause.HUNG_PIECE
        threat != null -> Cause.IGNORED_THREAT
        blind -> Cause.LAST_MOVE_BLINDNESS
        expl?.kind in MISSED -> Cause.MISSED_TACTIC
        expl?.kind in ALLOWED -> Cause.ALLOWED_TACTIC
        expl?.kind == ExplanationKind.BAD_CAPTURE -> Cause.BAD_TRADE
        (swing ?: 0) > -MIN_SWING && !matedIn -> Cause.POSITIONAL
        else -> Cause.ALLOWED_TACTIC
    }

    val facts = ArrayList<String>()
    expl?.let { facts += it.text + "." }
    if (cause == Cause.IGNORED_THREAT && threat != null) {
        val flipped = Position.fromFen(passTurn(before.fen))
        val desc = when (threat.kind) {
            ThreatKind.MATE -> "mate"
            ThreatKind.WIN_PIECE -> "winning your ${flipped.name(threat.targets[0])} on ${threat.targets[0]}"
            ThreatKind.FORK -> "a fork of your " + threat.targets.joinToString(" and your ") { flipped.name(it) }
        }
        facts += "Your opponent was threatening ${sanLine(flipped.fen, listOf(threat.uci))}, $desc. $san did not deal with it."
    }
    newlyHanging.firstOrNull()?.let { facts += "After $san your ${posAfter.name(it)} on $it is attacked and not defended well enough." }
    newlyLoose.firstOrNull { it == replyTo }?.let { facts += "After $san your ${posAfter.name(it)} on $it has no defender." }
    if (cause == Cause.LAST_MOVE_BLINDNESS) {
        val piece = posBefore.name(lastTo!!)
        facts += "The reply uses the $piece your opponent just moved to $lastTo: look at what each moved piece attacks."
    }
    if (cause == Cause.POSITIONAL) {
        val best = before.bestMove?.let { sanLine(before.fen, listOf(it)) }
        facts += "No material is lost soon; the position just gets worse." + (best?.let { " $it kept you ${band(aWas)}." } ?: "")
    } else if (swing != null && swing <= -MIN_SWING && refutation.isNotEmpty()) {
        facts += "Their best reply ${sanLine(after.fen, refutation.take(3))} wins ${material(-swing)}."
    }
    facts += "$san dropped your winning chances from ${aWas.toInt()}% to ${aNow.toInt()}% (${band(aWas)} → ${band(aNow)})."

    val low = clockLeft != null && (clockLeft < LOW_CLOCK_SECS || (baseSecs != null && clockLeft < LOW_CLOCK_SHARE * baseSecs))
    val time = listOfNotNull(
        if (low) "You had ${clock(clockLeft!!)} left." else null,
        if (spent != null && spent.secs <= QUICK_MOVE_SECS) "You spent ${spent.secs}s on this move." else null,
    )
    val lines = facts.distinct().take(MAX_LINES - time.size) + time
    return Insight(cause, lines, TIPS.getValue(cause), marks, refutation)
}

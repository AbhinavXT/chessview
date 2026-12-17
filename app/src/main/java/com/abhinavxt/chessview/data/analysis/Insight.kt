package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.Threat
import com.abhinavxt.chessview.chess.ThreatKind
import com.abhinavxt.chessview.chess.capturedBy
import com.abhinavxt.chessview.chess.looseSquares
import com.abhinavxt.chessview.chess.materialSwing
import com.abhinavxt.chessview.chess.passTurn
import com.abhinavxt.chessview.chess.threats
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.Spent

enum class Cause { HUNG_PIECE, IGNORED_THREAT, LAST_MOVE_BLINDNESS, ALLOWED_TACTIC, MISSED_TACTIC, BAD_TRADE, POSITIONAL, UNKNOWN }

/** [cause] is null only for a non-flaw; UNKNOWN (no tip) when the reply line is missing and nothing else explains it. [lines] are ordered plain-English facts (at most 4), [marks] squares to ring, [refutation] the opponent's reply line in UCI. */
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


private fun clock(secs: Int) = "%d:%02d".format(secs / 60, secs % 60)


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
    return try { build(prev, before, after, cls, played, spent, clockLeft, baseSecs) } catch (_: RuntimeException) { NONE } // unreadable FEN
}

/** [block]'s result, or null when the data it reads is odd; each fact fails on its own so the others survive. */
private inline fun <T> safe(block: () -> T): T? = try { block() } catch (_: RuntimeException) { null }

private fun uciOk(m: String?) = m != null && m.length >= 4

private fun material(swing: Int) = when (swing) {
    1 -> "a pawn"; 2 -> "two pawns"; 3 -> "a minor piece"; 5 -> "a rook"; 9 -> "a queen"
    else -> "$swing points of material"
}

private fun article(c: Char) = "a ${NAMES.getValue(c)}"

/** "your queen for a rook" when both sides captured in the first four plies of [line], else null. */
internal fun trade(fen: String, line: List<String>): String? {
    val (lost, took) = capturedBy(fen, line, 4)
    if (lost.isEmpty() || took.isEmpty()) return null
    // Equal pieces are grouped: "two pawns"; a single piece takes the article only on the winning side.
    fun group(l: List<Char>, a: Boolean) = l.groupingBy { it }.eachCount().entries.joinToString(" and ") { (c, n) ->
        val name = NAMES.getValue(c)
        if (n > 1) "${COUNT.getOrElse(n) { "$n" }} ${name}s" else if (a) article(c) else name
    }
    return "your " + group(lost, false) + " for " + group(took, true)
}

private val COUNT = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight")

val CAUSE_LABEL = mapOf(
    Cause.HUNG_PIECE to "Hung piece", Cause.IGNORED_THREAT to "Ignored a threat", Cause.LAST_MOVE_BLINDNESS to "Missed the last move",
    Cause.ALLOWED_TACTIC to "Allowed a tactic", Cause.MISSED_TACTIC to "Missed a tactic", Cause.BAD_TRADE to "Bad trade", Cause.POSITIONAL to "Positional slip",
)

/** One plain-language line for a flawed move: [explain]'s text, else the cause label plus the trade, else null (not a flaw or nothing to say). */
fun headline(before: PlyAnalysisEntity, after: PlyAnalysisEntity, cls: Classification?): String? {
    if (cls == null || !cls.isFlaw) return null
    safe { explain(before, after, cls) }?.let { return it.text + "." }
    val i = insight(null, before, after, cls, null, null)
    val label = CAUSE_LABEL[i.cause] ?: return null
    val t = safe { trade(before.fen, listOf(before.move!!) + i.refutation) }
    return if (t != null) "$label: $t" else label
}

private fun Position.nameOrNull(sq: String) = pieceAt(sq)?.let { NAMES[it.uppercaseChar()] }

private fun build(
    prev: PlyAnalysisEntity?, before: PlyAnalysisEntity, after: PlyAnalysisEntity, cls: Classification,
    played: String, spent: Spent?, clockLeft: Int?, baseSecs: Int?,
): Insight {
    val posBefore = Position.fromFen(before.fen)
    val white = posBefore.whiteToMove
    val posAfter = safe { Position.fromFen(after.fen) }
    val refutation = pv(after).filter { it.length >= 4 }
    val reply = (after.bestMove ?: refutation.firstOrNull()).takeIf(::uciOk)
    val replyTo = reply?.substring(2, 4)
    val san = before.san ?: safe { sanLine(before.fen, listOf(played)) } ?: played
    val expl = safe { explain(before, after, cls) }

    // White-POV evals -> the mover's win%; null when a row has no score.
    fun moverWin(cp: Int?, mate: Int?, whiteToMove: Boolean) =
        safe { winPercent(cp, mate, whiteToMove).let { if (white) it else 100 - it } }
    val aWas = moverWin(before.cp, before.mate, white)
    val aNow = moverWin(after.cp, after.mate, !white)

    val ourNow = posAfter?.let { safe { looseSquares(it, white) } }
    val ourThen = safe { looseSquares(posBefore, white) }
    val newlyHanging = ((ourNow?.hanging ?: emptyList()) - (ourThen?.hanging ?: emptyList()).toSet())
    val newlyLoose = ((ourNow?.loose ?: emptyList()) - (ourThen?.loose ?: emptyList()).toSet())
    // The opponent's own moves in the reply line (every other ply) and where they land.
    val hitSquares = refutation.filterIndexed { i, _ -> i % 2 == 0 }.map { it.substring(2, 4) }.toSet()
    val hungHit = newlyHanging.filter { it in hitSquares || it == replyTo }
    val looseHit = newlyLoose.filter { it in hitSquares }
    val marks = (newlyHanging + looseHit).toSet()

    val threat: Threat? = if (reply == null) null else safe {
        threats(before.fen).firstOrNull { it.uci == reply || (it.kind == ThreatKind.WIN_PIECE && it.uci.substring(2, 4) == replyTo) }
    }
    val swing = if (refutation.isEmpty()) null else safe { materialSwing(before.fen, listOf(played) + refutation, 4) }
    val matedIn = after.mate != null && (if (after.mate == 0) posAfter?.whiteToMove == white else (after.mate > 0) != white)
    val lastTo = prev?.move?.takeIf(::uciOk)?.substring(2, 4)
    val blind = lastTo != null && reply != null && (reply.substring(0, 2) == lastTo || replyTo == lastTo || threat?.uci?.substring(0, 2) == lastTo)

    // No reply line and nothing else matched: UNKNOWN, not "positional".
    val cause = when {
        replyTo != null && replyTo in newlyHanging || (expl?.kind == ExplanationKind.HANGS_PIECE && threat == null) -> Cause.HUNG_PIECE
        threat != null -> Cause.IGNORED_THREAT
        blind -> Cause.LAST_MOVE_BLINDNESS
        expl?.kind in MISSED -> Cause.MISSED_TACTIC
        expl?.kind in ALLOWED -> Cause.ALLOWED_TACTIC
        expl?.kind == ExplanationKind.BAD_CAPTURE -> Cause.BAD_TRADE
        matedIn -> Cause.ALLOWED_TACTIC
        swing == null -> Cause.UNKNOWN
        swing > -MIN_SWING -> Cause.POSITIONAL
        else -> Cause.ALLOWED_TACTIC
    }

    val facts = ArrayList<String>()
    // The hung-piece sentence below says the same as explain()'s "Leaves the X on sq unprotected".
    expl?.takeUnless { it.kind == ExplanationKind.HANGS_PIECE && (hungHit + looseHit).any { sq -> sq in it.text } }?.let { facts += it.text + "." }
    if (cause == Cause.IGNORED_THREAT && threat != null) safe {
        val flipped = Position.fromFen(passTurn(before.fen))
        val desc = when (threat.kind) {
            ThreatKind.MATE -> "mate"
            ThreatKind.WIN_PIECE -> "winning your ${flipped.nameOrNull(threat.targets[0])} on ${threat.targets[0]}"
            ThreatKind.FORK -> "a fork of your " + threat.targets.joinToString(" and your ") { flipped.nameOrNull(it) ?: "piece" }
        }
        facts += "Your opponent was threatening ${sanLine(flipped.fen, listOf(threat.uci))}, $desc. Your move $san did not deal with it."
    }
    hungHit.firstOrNull()?.let { sq -> posAfter?.nameOrNull(sq)?.let { facts += "After $san your $it on $sq is attacked and not defended well enough." } }
    looseHit.firstOrNull()?.let { sq -> posAfter?.nameOrNull(sq)?.let { facts += "After $san your $it on $sq has no defender." } }
    if (cause == Cause.LAST_MOVE_BLINDNESS) posBefore.nameOrNull(lastTo!!)?.let {
        facts += "The reply uses the $it your opponent just moved to $lastTo: look at what each moved piece attacks."
    }
    val best = before.bestMove?.takeIf(::uciOk)?.let { safe { sanLine(before.fen, listOf(it)) } }
    if (cause == Cause.POSITIONAL) {
        facts += "No material is lost soon; the position just gets worse." + (best?.let { " The best move, $it, kept you ${aWas?.let(::band) ?: "better off"}." } ?: "")
    } else if (swing == null) {
        best?.let { facts += "The engine preferred $it." }
    } else if (swing <= -MIN_SWING) {
        val t = safe { trade(before.fen, listOf(played) + refutation) }
        facts += "Their best reply ${sanLine(after.fen, refutation.take(3))} wins " + (if (t != null) "material: $t" else material(-swing)) + "."
    }
    val change = if (aWas != null && aNow != null)
        "Your move $san dropped your winning chances from ${aWas.toInt()}% to ${aNow.toInt()}% (${band(aWas)} → ${band(aNow)})." else null

    val low = clockLeft != null && (clockLeft < LOW_CLOCK_SECS || (baseSecs != null && clockLeft < LOW_CLOCK_SHARE * baseSecs))
    val time = listOfNotNull(
        if (low) "You had ${clock(clockLeft!!)} left." else null,
        if (spent != null && spent.secs <= QUICK_MOVE_SECS) "You spent ${spent.secs}s on this move." else null,
    )
    // Budget: the win-chance line and time lines are kept; the other facts fill what is left, in order.
    val lines = facts.distinct().take(MAX_LINES - time.size - (if (change != null) 1 else 0)) + listOfNotNull(change) + time
    return Insight(cause, lines, TIPS[cause], marks, refutation)
}

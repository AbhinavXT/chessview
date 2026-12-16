package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.clockText
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict

/** Two of my consecutive endgame moves from a clearly winning position, and the game was won. */
private val convertEndgame = LessonCheck { i ->
    val mine = i.myPlies
    fun winning(p: Int) = i.summary.phases[p] == Phase.ENDGAME && i.myWin(p) >= LessonRules.ENDGAME_WIN
    val start = mine.firstOrNull { p -> (0 until LessonRules.ENDGAME_CONSECUTIVE).all { k -> (p + 2 * k) in mine && winning(p + 2 * k) } }
        ?: return@LessonCheck notApplicable("You had no winning endgame, so this did not come up.")
    val from = "Winning endgame from move ${i.moveNumber(start)} (${i.myWin(start).toInt()}%)"
    val good = Evidence(start, true, "Winning endgame")
    if (i.outcome == Outcome.Win) return@LessonCheck verdict(true, listOf(good), "✓ $from, and you won it.")
    val result = if (i.outcome == Outcome.Draw) "drawn" else "lost"
    val worst = mine.filter { it >= start && it + 1 < i.rows.size }.maxByOrNull { i.myWin(it) - i.myWin(it + 1) }
        ?.takeIf { i.cls.getOrNull(it)?.isFlaw == true }
    val flagged = i.outcome == Outcome.Loss && i.endReason == EndReason.Timeout
    val clock = mine.last().let { i.clocks.getOrNull(it) }
    val ev = listOfNotNull(
        worst?.let { Evidence(it, false, "${i.label(it)} from ${i.myWin(it).toInt()}% to ${i.myWin(it + 1).toInt()}%") },
        if (flagged) Evidence(mine.last(), false, "Lost on time" + (clock?.let { " with ${clockText(it)} left on the move before" } ?: "")) else null,
        good,
    )
    val tail = listOfNotNull(worst?.let { "${i.label(it)} let it go" }, if (flagged) "you lost on time" else null).joinToString("; ")
    verdict(false, ev, "✗ $from, $result." + if (tail.isNotEmpty()) " ${tail.replaceFirstChar { it.uppercase() }}." else " The winning position slipped away.")
}

private fun noQueens(fen: String) = fen.substringBefore(' ').none { it == 'Q' || it == 'q' }

/** My king on c3-f6, or on my fourth rank or further, or next to an enemy pawn. Returns its square when active. */
private fun activeKing(fen: String, white: Boolean): Pair<String, Boolean> {
    val b = boardOf(fen)
    val sq = b.entries.first { it.value == if (white) 'K' else 'k' }.key
    val (f, r) = (sq[0] - 'a') to (sq[1] - '0')
    val centre = f in 2..5 && r in 3..6
    val advanced = if (white) r >= 4 else r <= 5
    val enemy = if (white) 'p' else 'P'
    val nearPawn = b.any { (s, c) -> c == enemy && maxOf(kotlin.math.abs((s[0] - 'a') - f), kotlin.math.abs((s[1] - '0') - r)) <= 1 }
    return sq to (centre || advanced || nearPawn)
}

/** Rule of thumb: in a queenless endgame my king became active within my first [LessonRules.KING_WINDOW] moves. */
// shortcut: no "king must guard a passer" exception; add if wrong in practice.
private val kingActive = LessonCheck { i ->
    val start = i.rows.indices.firstOrNull { i.summary.phases[it] == Phase.ENDGAME && noQueens(i.rows[it].fen) }
        ?: return@LessonCheck notApplicable("There was no queenless endgame, so this did not come up.")
    val moves = i.myPlies.filter { it >= start }.takeWhile { noQueens(i.rows[it].fen) && noQueens(i.rows[it + 1].fen) }
    if (moves.size < LessonRules.KING_MIN_MOVES) return@LessonCheck notApplicable("The queenless endgame was too short for this to come up.")
    val window = moves.take(LessonRules.KING_WINDOW)
    val states = window.map { it to activeKing(i.rows[it + 1].fen, i.white) }
    val hit = states.firstOrNull { it.second.second }
    if (hit != null) return@LessonCheck verdict(true, listOf(Evidence(hit.first, true, "King on ${hit.second.first}")),
        "✓ Rule of thumb: your king was active by move ${i.moveNumber(hit.first)} (${hit.second.first}).")
    val (last, info) = states.last()
    verdict(false, listOf(Evidence(last, false, "King on ${info.first}")),
        "✗ Rule of thumb: in the endgame your king stayed on ${info.first} for ${window.size} moves.")
}

private val SIGNATURES = mapOf("P" to "", "RP" to "R", "Q" to "", "R" to "")

private fun pieceLetters(fen: String, white: Boolean) =
    boardOf(fen).values.filter { it.isUpperCase() == white && it.uppercaseChar() != 'K' }.map { it.uppercaseChar() }.sortedBy { "QRBNP".indexOf(it) }.joinToString("")

/** "K+R+P v K+R" when [fen] is one of the basic signatures, from either side; null otherwise. */
private fun signature(fen: String): String? {
    val (w, b) = pieceLetters(fen, true) to pieceLetters(fen, false)
    val (strong, weak) = when {
        SIGNATURES[w] == b -> w to b
        SIGNATURES[b] == w -> b to w
        else -> return null
    }
    fun side(s: String) = "K" + s.map { "+$it" }.joinToString("")
    return "${side(strong)} v ${side(weak)}"
}

/** The first K+P v K, K+R+P v K+R, K+Q v K or K+R v K position ended at least as well as its evaluation said. */
private val technique = LessonCheck { i ->
    val entry = i.rows.indices.firstOrNull { signature(i.rows[it].fen) != null }
        ?: return@LessonCheck notApplicable("No basic endgame came up in this game.")
    val name = signature(i.rows[entry].fen)!!
    val w = i.myWin(entry)
    val expected = if (w >= LessonRules.TECHNIQUE_WIN) 2 else if (w > LessonRules.TECHNIQUE_LOSS) 1 else 0
    val got = when (i.outcome) { Outcome.Win -> 2; Outcome.Draw -> 1; Outcome.Loss -> 0 }
    val want = listOf("a loss", "a draw", "a win")[expected]
    val result = listOf("lost", "drawn", "won")[got]
    val from = "$name from move ${i.moveNumber(entry)}"
    val good = Evidence(entry, true, name)
    if (got >= expected) return@LessonCheck verdict(true, listOf(good), "✓ $from: par was $want; the game was $result.")
    val bad = i.myPlies.firstOrNull { it >= entry && i.isBad(it) }
    val tail = bad?.let { " ${i.label(it)} let it go." } ?: ""
    verdict(false, listOfNotNull(bad?.let { Evidence(it, false, i.label(it)) }, good), "✗ $from: par was $want; the game was $result.$tail")
}

internal val ENDGAME_CHECKS: Map<LessonId, LessonCheck> = mapOf(
    LessonId.CONVERT_ENDGAME to convertEndgame,
    LessonId.KING_ACTIVE to kingActive,
    LessonId.TECHNIQUE to technique,
)

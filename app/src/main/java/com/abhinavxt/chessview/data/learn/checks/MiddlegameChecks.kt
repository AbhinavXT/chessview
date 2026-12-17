package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.VALUE
import com.abhinavxt.chessview.chess.material
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonInput
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict
import kotlin.math.abs

/** No bad move from any of my positions that was clearly winning. */
private val alertWhenWinning = LessonCheck { i ->
    val winning = i.myPlies.filter { i.myWin(it) >= LessonRules.WINNING_WIN }
    if (winning.isEmpty()) return@LessonCheck notApplicable("You were never clearly better, so this did not come up.")
    val first = winning.first()
    val bad = winning.filter { i.isBad(it) }
    val start = Evidence(first, true, "Clearly better here")
    if (bad.isEmpty() && i.outcome == Outcome.Loss) return@LessonCheck notApplicable(
        "You lost from a clearly better position, but without a clear mistake from it, so there is no habit to point at.")
    if (bad.isEmpty()) return@LessonCheck verdict(true, listOf(start),
        "✓ You were clearly better from move ${i.moveNumber(first)} and kept it together.")
    val b = bad.first()
    val more = if (bad.size > 1) " (${bad.size - 1} more after it)" else ""
    verdict(false, bad.map { Evidence(it, false, "${i.label(it)} from ${i.myWin(it).toInt()}% to ${i.myWin(it + 1).toInt()}%") } + start,
        "✗ You were clearly better from move ${i.moveNumber(first)}; ${i.label(b)} ${if (i.myWin(b + 1) < 50) "threw it away" else "gave some of it back"} " +
            "(${i.myWin(b).toInt()}% → ${i.myWin(b + 1).toInt()}%)$more.")
}

/** Square name to piece letter (upper case = White) for a FEN's board. */
internal fun boardOf(fen: String): Map<String, Char> {
    val out = mutableMapOf<String, Char>()
    fen.substringBefore(' ').split('/').forEachIndexed { r, row ->
        var f = 0
        for (c in row) if (c.isDigit()) f += c - '0' else out["${'a' + f++}${8 - r}"] = c
    }
    return out
}

private val BLESSED = setOf(Classification.BRILLIANT, Classification.GREAT, Classification.BEST, Classification.EXCELLENT)

/** Piece values of what my move at [p] took and of my piece that the reply took on the same square; null unless both are minor-or-better. */
private fun tradeValues(i: LessonInput, p: Int): Pair<Int, Int>? {
    val reply = i.rows.getOrNull(p + 1)?.move ?: return null
    val to = i.rows[p].move!!.substring(2, 4)
    if (reply.substring(2, 4) != to) return null
    val taken = Position.fromFen(i.rows[p].fen).pieceAt(to) ?: return null
    val lost = Position.fromFen(i.rows[p + 1].fen).pieceAt(to) ?: return null
    val (a, b) = VALUE.getValue(taken.uppercaseChar()) to VALUE.getValue(lost.uppercaseChar())
    return (a to b).takeIf { a >= LessonRules.TRADE_MIN_VALUE && b >= LessonRules.TRADE_MIN_VALUE && abs(a - b) <= LessonRules.TRADE_VALUE_GAP }
}

/** Rule of thumb: no trade while behind in material (unless the engine liked it), and a trade or a win when ahead. */
private val trades = LessonCheck { i ->
    val after = i.myPlies.filter { i.summary.phases[it] != Phase.OPENING }
    val balance = after.associateWith { p -> Position.fromFen(i.rows[p].fen).let { material(it, i.white) - material(it, !i.white) } }
    val big = LessonRules.TRADE_BALANCE
    if (balance.values.none { abs(it) >= big }) return@LessonCheck notApplicable("Material stayed close after the opening, so this did not come up.")
    val traded = after.filter { tradeValues(i, it) != null }
    val bad = traded.filter { balance.getValue(it) <= -big && i.cls.getOrNull(it) !in BLESSED }
    val good = traded.filter { balance.getValue(it) >= big }
    val ahead = balance.filterValues { it >= big }.keys.sorted()
    fun note(p: Int) = "${i.label(p)} with material ${if (balance.getValue(p) > 0) "+" else "-"}${abs(balance.getValue(p))}"
    if (bad.isNotEmpty()) {
        val b = bad.first()
        val more = if (bad.size > 1) " (${bad.size - 1} more)" else ""
        return@LessonCheck verdict(false, bad.map { Evidence(it, false, note(it)) } + good.take(1).map { Evidence(it, true, note(it)) },
            "✗ Rule of thumb: ${i.label(b)} traded pieces while you were ${-balance.getValue(b)} points behind in material$more.")
    }
    if (ahead.size >= LessonRules.AHEAD_MOVES && good.isEmpty() && i.outcome != Outcome.Win) {
        val result = if (i.outcome == Outcome.Draw) "drawn" else "lost"
        return@LessonCheck verdict(false, listOf(Evidence(ahead.first(), false, "Ahead from move ${i.moveNumber(ahead.first())}, no trade")),
            "✗ Rule of thumb: you were ahead in material from move ${i.moveNumber(ahead.first())} for ${ahead.size} moves without trading pieces, and the game was $result.")
    }
    if (good.isNotEmpty()) return@LessonCheck verdict(true, good.map { Evidence(it, true, note(it)) },
        "✓ Rule of thumb: you traded pieces when ahead (${i.label(good.first())}).")
    verdict(true, emptyList(), "✓ Rule of thumb: you did not trade pieces while behind in material.")
}

/** Rule of thumb: one of my rooks stood on an open or half-open (no pawns of mine) file after some middlegame move. */
private val rookFiles = LessonCheck { i ->
    val mid = i.myPlies.filter { i.summary.phases[it + 1] == Phase.MIDDLEGAME }
    if (i.summary.phases.count { it == Phase.MIDDLEGAME } - 1 < LessonRules.ROOK_MIN_PLIES) return@LessonCheck notApplicable("The middlegame was too short for this to come up.")
    val mine = if (i.white) 'R' else 'r'
    val pawn = if (i.white) 'P' else 'p'
    // Per position: does a file without my pawns exist, and is one of my rooks on such a file?
    val states = mid.associateWith { p ->
        val b = boardOf(i.rows[p + 1].fen)
        val rooks = b.filterValues { it == mine }.keys
        val free = ('a'..'h').filter { f -> b.none { (sq, c) -> sq[0] == f && c == pawn } }
        (rooks.isNotEmpty() && free.isNotEmpty()) to rooks.any { it[0] in free }
    }
    if (states.values.none { it.first }) return@LessonCheck notApplicable("There was no open file for your rooks, so this did not come up.")
    val hit = states.entries.firstOrNull { it.value.second }?.key
    if (hit != null) return@LessonCheck verdict(true, listOf(Evidence(hit, true, "Rook on an open file after ${i.label(hit, false)}")),
        "✓ Rule of thumb: you put a rook on an open file (after ${i.label(hit, false)}).")
    val last = states.filterValues { it.first }.keys.last()
    verdict(false, listOf(Evidence(last, false, "No rook on an open file")),
        "✗ Rule of thumb: there was an open file in the middlegame, but none of your rooks stood on one.")
}

internal val MIDDLEGAME_CHECKS: Map<LessonId, LessonCheck> = mapOf(
    LessonId.ALERT_WHEN_WINNING to alertWhenWinning,
    LessonId.TRADES to trades,
    LessonId.ROOK_FILES to rookFiles,
)

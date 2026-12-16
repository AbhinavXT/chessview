package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonInput
import com.abhinavxt.chessview.data.learn.LessonRules
import com.abhinavxt.chessview.data.learn.Verdict
import com.abhinavxt.chessview.data.learn.notApplicable
import com.abhinavxt.chessview.data.learn.verdict

private const val START_BOARD = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"

/** Minor pieces of [white] still on their start squares, e.g. "Bc1". */
private fun minorsAtHome(pos: Position, white: Boolean): List<String> {
    val r = if (white) "1" else "8"
    fun at(sq: String, kind: Char) = pos.pieceAt(sq)?.takeIf { it == if (white) kind else kind.lowercaseChar() }?.let { "${kind}$sq" }
    return listOfNotNull(at("b$r", 'N'), at("c$r", 'B'), at("f$r", 'B'), at("g$r", 'N'))
}

private fun kingSquare(pos: Position, white: Boolean): String =
    ('a'..'h').flatMap { f -> ('1'..'8').map { "$f$it" } }.first { pos.pieceAt(it) == if (white) 'K' else 'k' }

private fun list(xs: List<String>) = when (xs.size) { 0 -> ""; 1 -> xs[0]; 2 -> "${xs[0]} and ${xs[1]}"; else -> xs.dropLast(1).joinToString(", ") + " and " + xs.last() }

/** Castled and at most one minor piece still at home after my [LessonRules.DEVELOP_BY_MOVE]th move. */
private val developCastle = LessonCheck { i ->
    val n = LessonRules.DEVELOP_BY_MOVE
    if (i.rows[0].fen.substringBefore(' ') != START_BOARD) return@LessonCheck notApplicable("This game did not start from the usual position.")
    if (i.myPlies.size < n) return@LessonCheck notApplicable("The game ended before your move $n.")
    val mine = i.myPlies.take(n)
    val last = mine.last()
    val after = Position.fromFen(i.rows[last + 1].fen)
    val board = i.rows[last + 1].fen.substringBefore(' ')
    if ('Q' !in board || 'q' !in board) return@LessonCheck notApplicable("A queen was off the board by move $n, so this did not come up.")
    val castle = mine.firstOrNull { i.san(it).startsWith("O-O") }
    val forced = mine.any { p ->
        val pos = Position.fromFen(i.rows[p].fen)
        pos.pieceAt(i.rows[p].move!!.substring(0, 2))?.uppercaseChar() == 'K' && p != castle && pos.isCheck()
    }
    if (forced) return@LessonCheck notApplicable("Your king had to move out of check, so this did not come up.")
    val home = minorsAtHome(after, i.white)
    val homeText = list(home)
    when {
        castle != null && home.size <= LessonRules.MAX_MINORS_HOME -> verdict(true, listOf(Evidence(castle, true, "Castled")),
            "✓ Castled on move ${i.moveNumber(castle)} and your pieces were out.")
        castle != null -> verdict(false, listOf(Evidence(last, false, "$homeText still at home")),
            "✗ You castled on move ${i.moveNumber(castle)}, but after move $n $homeText were still at home.")
        else -> verdict(false, listOf(Evidence(last, false, "King still on ${kingSquare(after, i.white)}")),
            "✗ After move $n your king was still on ${kingSquare(after, i.white)}" + if (home.isEmpty()) "." else ", with $homeText at home.")
    }
}

internal val OPENING_CHECKS: Map<LessonId, LessonCheck> = mapOf(LessonId.DEVELOP_CASTLE to developCastle)

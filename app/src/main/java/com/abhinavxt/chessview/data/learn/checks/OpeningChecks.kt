package com.abhinavxt.chessview.data.learn.checks

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.insights.PgnParser
import com.abhinavxt.chessview.data.insights.openingName
import com.abhinavxt.chessview.data.learn.Evidence
import com.abhinavxt.chessview.data.learn.LessonCheck
import com.abhinavxt.chessview.data.learn.LessonId
import com.abhinavxt.chessview.data.learn.LessonRules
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
    val castle = mine.firstOrNull { i.san(it).startsWith("O-O") }
    val home = minorsAtHome(after, i.white)
    val homeText = list(home)
    val were = if (home.size == 1) "was" else "were"
    if (castle != null && home.size <= LessonRules.MAX_MINORS_HOME) return@LessonCheck verdict(true, listOf(Evidence(castle, true, "Castled")),
        "✓ Castled on move ${i.moveNumber(castle)} with your minor pieces developed.")
    if ('Q' !in board || 'q' !in board) return@LessonCheck notApplicable("A queen was off the board by move $n, so this did not come up.")
    if (castle == null && mine.any { p ->
            val pos = Position.fromFen(i.rows[p].fen)
            pos.pieceAt(i.rows[p].move!!.substring(0, 2))?.uppercaseChar() == 'K' && pos.isCheck()
        }) return@LessonCheck notApplicable("Your king had to move out of check, so this did not come up.")
    if (castle != null) verdict(false, listOf(Evidence(last, false, "$homeText still at home")),
        "✗ You castled on move ${i.moveNumber(castle)}, but after move $n $homeText $were still at home.")
    else verdict(false, listOf(Evidence(last, false, "King still on ${kingSquare(after, i.white)}")),
        "✗ After move $n your king was still on ${kingSquare(after, i.white)}" + if (home.isEmpty()) "." else ", with $homeText at home.")
}

private fun Classification.text() = if (this == Classification.MISS) "a Miss" else "a ${name.lowercase().replaceFirstChar { it.uppercase() }}"

/** No bad move among my first [LessonRules.CLEAN_MOVES]. */
private val cleanOpening = LessonCheck { i ->
    val n = LessonRules.CLEAN_MOVES
    val bad = i.myPlies.take(n).filter { i.isBad(it) }
    if (bad.isEmpty() && i.myPlies.size < n) return@LessonCheck notApplicable("The game ended before your move $n.")
    if (bad.isEmpty()) return@LessonCheck verdict(true, emptyList(), "✓ No mistakes in your first $n moves.")
    // the first row whose move is not book, if the game began in book: my first move from there on
    val exit = i.cls.indexOfFirst { it != null && it != Classification.BOOK }.takeIf { it > 0 && i.cls[0] == Classification.BOOK }
        ?.let { e -> i.myPlies.firstOrNull { it >= e } }
    val first = bad.first()
    val more = if (bad.size > 1) " (and ${bad.size - 1} more)" else ""
    val name = runCatching { PgnParser.headers(i.game.pgn).let { h -> openingName(h["ECOUrl"], h["ECO"]) } }.getOrNull()
        ?.takeUnless { it.startsWith("ECO ") || it == "Unknown opening" }
    val left = exit?.takeIf { it < first }?.let { "You left the book at ${i.label(it, false)}${name?.let { n -> " ($n)" } ?: ""}; " } ?: ""
    verdict(false,
        bad.map { Evidence(it, false, "${i.label(it)} was ${i.cls[it]!!.text()}") } + listOfNotNull(exit?.let { Evidence(it, true, "Left the book") }),
        "✗ $left${i.label(first)} was ${i.cls[first]!!.text()}$more.")
}

private fun stripped(san: String) = san.trimEnd('+', '#')

/** My usual move (>= [LessonRules.REPERTOIRE_TOP_SHARE] of >= [LessonRules.REPERTOIRE_MIN_GAMES] earlier games) at every known position of my first moves. */
private val repertoire = LessonCheck { i ->
    val tree = i.repertoire ?: return@LessonCheck notApplicable("Your earlier games were not available.")
    val deviations = mutableListOf<Triple<Int, String, Pair<Int, Int>>>() // ply, usual move, (games with it, games)
    var known = 0
    var lastKnown: Int? = null
    for (p in i.myPlies.take(LessonRules.REPERTOIRE_MOVES)) {
        val path = (0 until p).map { i.san(it) } // every move so far, theirs included
        if ((tree.node(path)?.wdl?.total ?: 0) < LessonRules.REPERTOIRE_MIN_GAMES) break // they left the games I know
        val kids = tree.children(path)
        val total = kids.sumOf { it.second.wdl.total }
        val top = kids.firstOrNull()
        if (top != null && total >= LessonRules.REPERTOIRE_MIN_GAMES && top.second.wdl.total >= LessonRules.REPERTOIRE_TOP_SHARE * total) {
            known++
            lastKnown = p
            if (stripped(top.first) != stripped(i.san(p))) deviations += Triple(p, top.first, top.second.wdl.total to total)
        }
    }
    if (known == 0) return@LessonCheck notApplicable("You had no regular moves in this opening yet.")
    if (deviations.isEmpty()) return@LessonCheck verdict(true, listOf(Evidence(lastKnown!!, true, "Played your usual move")),
        "✓ You played your usual move in all $known positions you know.")
    val (p, usual, share) = deviations.first()
    val c = i.cls.getOrNull(p)
    val verdictText = if (c != null && c.isFlaw) c.text().let { "it was $it" } else "the engine was fine with it"
    verdict(false, deviations.map { (dp, _, _) ->
        val dc = i.cls.getOrNull(dp)
        Evidence(dp, false, "Left your usual move: " + if (dc != null && dc.isFlaw) dc.text() else "the engine was fine with it")
    }, "✗ ${i.label(p, false)} instead of your usual $usual (${share.first} of ${share.second} games); $verdictText.")
}

internal val OPENING_CHECKS: Map<LessonId, LessonCheck> = mapOf(
    LessonId.DEVELOP_CASTLE to developCastle,
    LessonId.CLEAN_OPENING to cleanOpening,
    LessonId.REPERTOIRE to repertoire,
)

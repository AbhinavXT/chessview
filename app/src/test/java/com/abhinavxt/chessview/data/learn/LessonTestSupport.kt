package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.replay
import com.abhinavxt.chessview.data.analysis.classifyGame
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome

/** Rows for [sans] from [initialFen]; [cp] is the White-POV eval of the position at each row (0..n). [best] and [pv] are keyed by row. */
fun rowsOf(
    sans: List<String>, initialFen: String = START_FEN, cp: (Int) -> Int? = { 0 },
    best: Map<Int, String> = emptyMap(), pv: Map<Int, String> = emptyMap(),
): List<PlyAnalysisEntity> {
    val plies = replay(initialFen, sans)
    val rows = plies.map {
        PlyAnalysisEntity(1, it.index, it.fenBefore, it.uci, it.san, cp(it.index), null, best[it.index], pv[it.index] ?: "", 16, null)
    } + PlyAnalysisEntity(1, plies.size, plies.last().fenAfter, null, null, cp(plies.size), null, best[plies.size], pv[plies.size] ?: "", 16, null)
    if (rows.any { it.cp == null }) return rows
    val cls = classifyGame(rows)
    return rows.mapIndexed { i, r -> r.copy(classification = cls[i]?.name) }
}

/** "1. e4 {[%clk 0:03:00]} e5 {[%clk 0:03:00]} ..." with each side's clock after its move; [clockAfter] gets the row. */
private fun pgnOf(sans: List<String>, clockAfter: ((Int) -> Int)?): String = sans.indices.joinToString(" ") { i ->
    val num = if (i % 2 == 0) "${i / 2 + 1}. " else ""
    val c = clockAfter?.invoke(i)?.let { " {[%clk ${it / 3600}:${"%02d".format(it / 60 % 60)}:${"%02d".format(it % 60)}]}" } ?: ""
    "$num${sans[i]}$c"
}

fun inputOf(
    sans: List<String>, white: Boolean = true, outcome: Outcome = Outcome.Win, end: EndReason = EndReason.Resignation,
    initialFen: String = START_FEN, timeControl: String = "180", cp: (Int) -> Int? = { 0 },
    best: Map<Int, String> = emptyMap(), pv: Map<Int, String> = emptyMap(), clockAfter: ((Int) -> Int)? = null,
): LessonInput? {
    val game = GameEntity(
        1, "u", pgnOf(sans, clockAfter), 0, "blitz", timeControl, "chess", true, initialFen, "", "me", 0, "win", "opp", 0, "x", null, null, "", 0,
    )
    return LessonInput.from(game, rowsOf(sans, initialFen, cp, best, pv), white, outcome, end)
}

/** Italian-ish game where both sides castle and develop by move 10. */
val DEVELOPED = "e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bh4 Bg4 a3 a6 Na4 Ba7".split(' ')

/** Both sides shuffle pawns and a rook for ten moves. */
val SHUFFLED = "e4 e5 Nf3 Nc6 a3 a6 h3 h6 a4 a5 h4 h5 b3 b6 c3 d6 d3 g6 g3 Rb8".split(' ')

/** The Fried Liver: Black's Ke6 answers a check, White castles. */
val FRIED_LIVER = ("e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7 Kxf7 Qf3+ Ke6 Nc3 Nb4 O-O c6 d4 Nxc2").split(' ')

/** White (or, mirrored, Black) is a rook up in a king and pawn ending; five moves each way. */
const val ROOK_UP_WHITE = "8/5pk1/6p1/8/8/6P1/5PK1/3R4 w - - 0 1"
const val ROOK_UP_BLACK = "3r4/5pk1/6p1/8/8/6P1/5PK1/8 b - - 0 1"
val ROOK_ENDING_WHITE = "Rd5 Kf6 Kf3 Ke6 Rd4 Kf5 Ke3 Ke5 Rd1 Kf5".split(' ')
val ROOK_ENDING_BLACK = "Rd5 Kf3 Kf6 Ke3 Ke5 Kf3 Rd3+ Kg4 Rd4+ Kf3".split(' ')

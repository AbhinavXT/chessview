package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.winPercent
import com.abhinavxt.chessview.engine.EngineEval
import java.util.Locale

enum class DrillGoal { WIN, DRAW }

/** You play the side to move in [fen]. Positions are standard textbook set-ups, checked against tablebases. */
data class Drill(val id: String, val title: String, val fen: String, val goal: DrillGoal, val maxPlies: Int, val text: String)

val DRILLS: List<Drill> = listOf(
    Drill("kqk", "King and queen against king", "8/8/8/4k3/8/8/8/K6Q w - - 0 1", DrillGoal.WIN, 40,
        "Checkmate. Restrict the king with the queen a knight's move away, then bring your king up. Beware stalemate."),
    Drill("krk", "King and rook against king", "8/8/8/4k3/8/8/8/K6R w - - 0 1", DrillGoal.WIN, 70,
        "Checkmate. Cut the king off with the rook, then use the opposition to push it to the edge."),
    Drill("kpk-win", "King and pawn: key squares", "4k3/8/4K3/4P3/8/8/8/8 w - - 0 1", DrillGoal.WIN, 40,
        "Promote the pawn. Your king stands on a key square in front of the pawn, so it cannot be stopped."),
    Drill("kpk-draw", "King and pawn: opposition", "4k3/8/8/4K3/4P3/8/8/8 b - - 0 1", DrillGoal.DRAW, 30,
        "Hold the draw. Find the one move that keeps the opposition, then keep the white king out."),
    Drill("lucena", "Lucena position", "1K1k4/1P6/8/8/8/8/r7/2R5 w - - 0 1", DrillGoal.WIN, 40,
        "Promote the pawn. Build a bridge: the rook goes to the fourth rank, then shields your king from checks."),
    Drill("philidor", "Philidor defence", "4k3/8/r7/3PK3/8/8/8/7R b - - 0 1", DrillGoal.DRAW, 40,
        "Hold the draw. Keep the rook on the third rank until the pawn advances, then check from behind."),
    Drill("square", "Square of the pawn", "3k4/8/8/7P/8/8/8/K7 w - - 0 1", DrillGoal.WIN, 20,
        "Promote the pawn. The black king is outside the pawn's square, so just run."),
    Drill("outside", "Outside passed pawn", "8/8/4k3/6p1/P5P1/4K3/8/8 w - - 0 1", DrillGoal.WIN, 70,
        "Win the game. Your a-pawn is an outside passed pawn: push it to pull the black king away, then use your king to win the blocked kingside pawn."),
)

fun drillById(id: String): Drill? = DRILLS.firstOrNull { it.id == id }

enum class DrillOutcome { GOAL, FAILED, LIMIT }

enum class ResultClass { LOST, DRAWN, WON }

/** [myWin] is the player's win% (0..100). */
fun resultClass(myWin: Double) = when { myWin >= 75 -> ResultClass.WON; myWin <= 25 -> ResultClass.LOST; else -> ResultClass.DRAWN }

fun myWinPercent(e: EngineEval, myWhite: Boolean): Double =
    winPercent(e.cpWhite, e.mateWhite, true).let { if (myWhite) it else 100 - it }

/** The player's score as text: pawns with a sign, or mate. */
fun evalText(e: EngineEval, myWhite: Boolean): String {
    val sign = if (myWhite) 1 else -1
    e.mateWhite?.let { m -> val mine = m * sign; return if (mine > 0) "mate in $mine" else if (mine < 0) "mated in ${-mine}" else "mated" }
    return String.format(Locale.ROOT, "%.1f", (e.cpWhite ?: 0) * sign / 100.0)
}

/** The warning for a mistake or blunder that drops the result class, else null. [after] is the score text. */
fun slipMessage(cls: Classification, myWinBefore: Double, myWinAfter: Double, after: String): String? {
    if (cls != Classification.MISTAKE && cls != Classification.BLUNDER) return null
    val b = resultClass(myWinBefore)
    if (resultClass(myWinAfter) >= b) return null
    return if (b == ResultClass.WON) "That lets the win slip (now $after)" else "That loses the draw (now $after)"
}

private fun insufficient(fen: String): Boolean {
    val rest = fen.substringBefore(' ').filter { it.isLetter() && it.lowercaseChar() != 'k' }.lowercase()
    return rest.isEmpty() || (rest.length == 1 && rest[0] in "nb")
}

/**
 * Null while the drill goes on. [myWin] is the player's win% in [fen] (null if not evaluated); [promoted] says my last move promoted.
 * shortcut: no repetition detection, draws are by ply count; upgrade if a drill needs a real 3-fold draw.
 */
fun drillOutcome(d: Drill, fen: String, plies: Int, myWhite: Boolean, promoted: Boolean, myWin: Double?): DrillOutcome? {
    val pos = Position.fromFen(fen)
    if (pos.legalMoves().isEmpty()) {
        if (pos.isCheck()) return if (pos.whiteToMove == myWhite) DrillOutcome.FAILED else DrillOutcome.GOAL // mated side to move
        return if (d.goal == DrillGoal.DRAW) DrillOutcome.GOAL else DrillOutcome.FAILED // stalemate
    }
    if (insufficient(fen)) return if (d.goal == DrillGoal.DRAW) DrillOutcome.GOAL else DrillOutcome.FAILED
    if (promoted && d.goal == DrillGoal.WIN && (myWin ?: 0.0) >= 90) return DrillOutcome.GOAL
    if (plies >= d.maxPlies) return if (d.goal == DrillGoal.DRAW && (myWin ?: 0.0) >= 15) DrillOutcome.GOAL else DrillOutcome.LIMIT
    return null
}

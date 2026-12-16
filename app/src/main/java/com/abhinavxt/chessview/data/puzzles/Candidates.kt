package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.PuzzleRules
import com.abhinavxt.chessview.data.analysis.explain
import com.abhinavxt.chessview.data.analysis.insight
import com.abhinavxt.chessview.data.analysis.parseClassification
import com.abhinavxt.chessview.data.analysis.winDrop
import com.abhinavxt.chessview.data.analysis.winPercent
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineEval

data class Candidate(val ply: Int, val fen: String, val played: String, val classification: String, val winDrop: Double)

enum class Verdict { CORRECT_BEST, CORRECT_OK, PLAYED, WRONG }

private fun whiteToMove(fen: String) = fen.split(' ').getOrNull(1) != "b"

/** My mistakes and blunders (rules 1-4 of the design); the MultiPV check happens later. */
fun puzzleCandidates(game: GameEntity, plies: List<PlyAnalysisEntity>, me: String): List<Candidate> {
    val byPly = plies.associateBy { it.ply }
    return plies.mapNotNull { p ->
        val white = whiteToMove(p.fen)
        val mine = (if (white) game.whiteUsername else game.blackUsername).equals(me, ignoreCase = true)
        val cls = p.classification
        val move = p.move
        if (!mine || move == null || (cls != Classification.MISTAKE.name && cls != Classification.BLUNDER.name && cls != Classification.MISS.name)) return@mapNotNull null
        if (p.bestMove == null || p.bestMove == move) return@mapNotNull null
        val next = byPly[p.ply + 1] ?: return@mapNotNull null
        val before = winPercent(p.cp, p.mate, white)
        val after = winPercent(next.cp, next.mate, !white)
        val moverBefore = if (white) before else 100 - before
        if (moverBefore < PuzzleRules.MIN_WIN_BEFORE) return@mapNotNull null
        Candidate(p.ply, p.fen, move, cls, winDrop(before, after, white))
    }
}

/** (kind, phase, cause) tags of the puzzle at [ply]; [plies] is the full sorted game and [phases] its per-row phases. Null parts when unknown. */
fun puzzleTags(plies: List<PlyAnalysisEntity>, ply: Int, phases: List<Phase>?): Triple<String?, String?, String?> {
    val before = plies.getOrNull(ply)
    val after = plies.getOrNull(ply + 1)
    // One unreadable row must not fail the whole game (the Reclassifier would roll back and retry every launch).
    val kind = if (before == null || after == null) null else try { explain(before, after, parseClassification(before.classification))?.kind?.name } catch (_: RuntimeException) { null }
    // No clock or time spent: the cause never depends on them (they only add a fact line).
    val cause = if (before == null || after == null) null
    else try { insight(plies.getOrNull(ply - 1), before, after, parseClassification(before.classification), null, null).cause?.name } catch (_: RuntimeException) { null }
    return Triple(kind, phases?.getOrNull(ply)?.name, cause)
}

/** UCI moves of [lines] (best first) within ACCEPT win% of the best line, for the side to move in [fen]. */
fun acceptedMoves(fen: String, lines: List<EngineEval>): List<String> {
    val white = whiteToMove(fen)
    fun win(e: EngineEval) = winPercent(e.cpWhite, e.mateWhite, white).let { if (white) it else 100 - it }
    val best = lines.maxOfOrNull { win(it) } ?: return emptyList()
    return lines.filter { best - win(it) <= PuzzleRules.ACCEPT }.mapNotNull { it.bestMove }
}

fun judge(solution: String, accepted: List<String>, played: String, uci: String): Verdict = when {
    uci in accepted -> if (uci == solution) Verdict.CORRECT_BEST else Verdict.CORRECT_OK
    uci == played -> Verdict.PLAYED
    else -> Verdict.WRONG
}

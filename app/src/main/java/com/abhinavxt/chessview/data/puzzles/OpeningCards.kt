package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.analysis.parseClassification
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.OpeningCardEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineEval

/** Opening slips only count before this ply (row index = half-moves played). */
const val OPENING_CARD_MAX_PLY = 20

/**
 * My first inaccuracy-or-worse before [OPENING_CARD_MAX_PLY], as a card keyed by the position before it; null when I have none.
 * Book moves are never flaws, and a card needs a best move different from mine. No engine: the second line comes from the stored MultiPV 2 row.
 */
fun openingCard(game: GameEntity, plies: List<PlyAnalysisEntity>, me: String, phases: List<Phase>?, now: Long = 0L): OpeningCardEntity? {
    val p = plies.firstOrNull { p ->
        val white = p.fen.split(' ').getOrNull(1) != "b"
        val mine = (if (white) game.whiteUsername else game.blackUsername).equals(me, ignoreCase = true)
        mine && p.ply < OPENING_CARD_MAX_PLY && p.move != null && parseClassification(p.classification)?.isFlaw == true &&
            phases?.getOrNull(p.ply).let { it == null || it == Phase.OPENING }
    } ?: return null
    val played = p.move ?: return null
    val best = p.bestMove ?: return null
    if (best == played) return null
    val lines = listOfNotNull(
        EngineEval(p.cp, p.mate, best, emptyList(), p.depth),
        p.secondMove?.takeIf { p.cp2 != null || p.mate2 != null }?.let { EngineEval(p.cp2, p.mate2, it, emptyList(), p.depth) },
    )
    val accepted = (listOf(best) + acceptedMoves(p.fen, lines)).distinct().filter { it != played }
    val path = plies.filter { it.ply < p.ply }.sortedBy { it.ply }.map { it.san ?: return null }
    return OpeningCardEntity(
        me.lowercase(), p.fen, path.joinToString(" "), played, accepted.joinToString(" "), p.classification!!, game.id, p.ply, now,
    )
}

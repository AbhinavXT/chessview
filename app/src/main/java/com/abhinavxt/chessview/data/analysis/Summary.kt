package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import kotlin.math.exp
import kotlin.math.sqrt

enum class Phase { OPENING, MIDDLEGAME, ENDGAME }

/** Phase boundaries; piece counts are queens+rooks+bishops+knights of both sides. Not classification thresholds. */
object PhaseRules {
    const val ENDGAME_MAX_PIECES = 6
    const val OPENING_MIN_PIECES = 10 // opening needs more than this
    const val OPENING_MAX_PLY = 20 // and ply below this
    const val MAX_TURNING_POINTS = 3
}

data class SideSummary(
    val accuracy: Double,
    val counts: Map<Classification, Int>,
    val badByPhase: Map<Phase, Int>, // mistakes + blunders
    val accuracyByPhase: Map<Phase, Double?> = emptyMap(), // null: no moves in that phase
)

data class GameSummary(
    val white: SideSummary,
    val black: SideSummary,
    val phases: List<Phase>, // one per row (ply)
    val turningPoints: List<Int>, // plies of the biggest drops, in ply order
)

private fun pieceCount(fen: String) = fen.substringBefore(' ').count { it.lowercaseChar() in "qrbn" }

private fun whiteToMove(fen: String) = fen.split(' ').getOrNull(1) != "b"

private fun moveAccuracy(drop: Double) =
    if (drop <= 0) 100.0 else (103.1668 * exp(-0.04354 * drop) - 3.1669 + 1).coerceIn(0.0, 100.0) // +1: lila's uncertainty bonus

/** Lichess game accuracy: mean of volatility-weighted mean and harmonic mean. */
private fun gameAccuracy(acc: List<Double>, weights: List<Double>): Double {
    if (acc.isEmpty()) return 100.0
    val weighted = acc.indices.sumOf { acc[it] * weights[it] } / weights.sum()
    val harmonic = acc.size / acc.sumOf { 1.0 / maxOf(it, 0.01) }
    return (weighted + harmonic) / 2
}

/** Null unless every position 0..n is present, each move is classified and the last position has no move. */
fun summarise(rows: List<PlyAnalysisEntity>): GameSummary? {
    val r = rows.sortedBy { it.ply }
    if (r.size < 2 || r.indices.any { r[it].ply != it }) return null
    if (r.any { it.cp == null && it.mate == null }) return null
    val moves = r.dropLast(1)
    if (r.last().move != null || moves.any { it.move == null || it.classification == null }) return null
    val cls = moves.map { c -> parseClassification(c.classification) ?: return null }

    val white = r.map { whiteToMove(it.fen) }
    val win = r.indices.map { winPercent(r[it].cp, r[it].mate, white[it]) }
    val drops = moves.indices.map { winDrop(win[it], win[it + 1], white[it]) }

    var phase = Phase.OPENING
    val phases = r.mapIndexed { i, row ->
        val p = pieceCount(row.fen)
        val now = when {
            p <= PhaseRules.ENDGAME_MAX_PIECES -> Phase.ENDGAME
            i < PhaseRules.OPENING_MAX_PLY && p > PhaseRules.OPENING_MIN_PIECES -> Phase.OPENING
            else -> Phase.MIDDLEGAME
        }
        if (now > phase) phase = now
        phase
    }

    // lila: windowSize = moves / 10 in 2..8; first windows are padded copies of the first window.
    val size = ((r.size - 1) / 10).coerceIn(2, 8)
    val windows = List(minOf(size, r.size) - 2) { win.take(size) } + win.windowed(size)
    val weights = windows.map { w ->
        val mean = w.average()
        sqrt(w.sumOf { (it - mean) * (it - mean) } / w.size).coerceIn(0.5, 12.0)
    }

    fun side(isWhite: Boolean): SideSummary {
        val idx = moves.indices.filter { white[it] == isWhite }
        val bad = idx.filter { cls[it] == Classification.MISTAKE || cls[it] == Classification.BLUNDER || cls[it] == Classification.MISS }
        return SideSummary(
            accuracy = gameAccuracy(idx.map { moveAccuracy(drops[it]) }, idx.map { weights[it] }),
            counts = Classification.entries.associateWith { c -> idx.count { cls[it] == c } },
            badByPhase = Phase.entries.associateWith { p -> bad.count { phases[it] == p } },
            accuracyByPhase = Phase.entries.associateWith { p ->
                idx.filter { phases[it] == p }.takeIf { it.isNotEmpty() }?.let { ix -> gameAccuracy(ix.map { moveAccuracy(drops[it]) }, ix.map { weights[it] }) }
            },
        )
    }

    val turning = moves.indices.filter { drops[it] >= Thresholds.MISTAKE }
        .sortedWith(compareByDescending<Int> { drops[it] }.thenBy { it })
        .take(PhaseRules.MAX_TURNING_POINTS).sorted()
    return GameSummary(side(true), side(false), phases, turning)
}

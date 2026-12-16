package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTest {
    private val full = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
    private val B = Classification.BEST
    private val G = Classification.GOOD

    private fun row(ply: Int, cp: Int?, c: Classification?, placement: String = full, mate: Int? = null, last: Boolean = false) =
        PlyAnalysisEntity(1, ply, "$placement ${if (ply % 2 == 0) "w" else "b"} - - 0 1", if (last) null else "a2a3", null,
            cp, mate, null, "", 10, if (last) null else c?.name)

    /** cps[i] = White-POV eval at ply i (n+1 entries); cls[i] = class of move i. */
    private fun game(cps: List<Int>, cls: List<Classification>, placement: String = full) =
        cps.mapIndexed { i, cp -> row(i, cp, cls.getOrNull(i), placement, last = i == cps.size - 1) }

    @Test fun cleanGameIsNear100() {
        val s = summarise(game(List(21) { 0 }, List(20) { B }))!!
        assertEquals(100.0, s.white.accuracy, 0.01)
        assertEquals(100.0, s.black.accuracy, 0.01)
        assertTrue(s.turningPoints.isEmpty())
        assertEquals(10, s.white.counts[B])
        assertEquals(10, s.black.counts[B])
    }

    @Test fun handComputedSingleMoveToMated() {
        // White's only move allows mate in 1: win 50 -> 0, drop 50,
        // acc = 103.1668*exp(-0.04354*50) - 3.1669 + 1 = 11.6696 - 3.1669 + 1 = 9.53 (python3: 9.5303)
        val rows = listOf(row(0, 0, Classification.BLUNDER), row(1, null, null, mate = -1, last = true))
        val s = summarise(rows)!!
        assertEquals(9.53, s.white.accuracy, 0.05)
        assertEquals(100.0, s.black.accuracy, 0.0) // no moves
        assertEquals(listOf(0), s.turningPoints)
        assertEquals(1, s.white.counts[Classification.BLUNDER])
    }

    @Test fun mateScoreForBlackIsFullDrop() {
        // ply 1: Black to move at win% 50 (White POV); ply 2 is mate=+1 (White mates), White win 100.
        // Black's drop = 100 - 50 = 50, so acc = 9.53 as in the test above; White's move 50 -> 50 stays 100.
        val rows = listOf(row(0, 0, G), row(1, 0, Classification.BLUNDER), row(2, null, null, mate = 1, last = true))
        val s = summarise(rows)!!
        assertEquals(9.53, s.black.accuracy, 0.05)
        assertEquals(100.0, s.white.accuracy, 0.01)
        assertEquals(listOf(1), s.turningPoints)
    }

    @Test fun oneBlunderHurtsMoreThanArithmeticMean() {
        val cps = MutableList(21) { 0 }.also { for (i in 12..20) it[i] = 800 } // Black blunders at ply 11
        val cls = MutableList(20) { B }.also { it[11] = Classification.BLUNDER }
        val s = summarise(game(cps, cls))!!
        val drop = winDrop(winPercent(0, null, false), winPercent(800, null, true), false)
        val arith = (9 * 100.0 + (103.1668 * kotlin.math.exp(-0.04354 * drop) - 3.1669 + 1)) / 10
        assertTrue(s.black.accuracy < arith)
        assertEquals(listOf(11), s.turningPoints)
    }

    @Test fun incompleteOrEmptyIsNull() {
        assertNull(summarise(emptyList()))
        assertNull(summarise(listOf(row(0, 0, B, last = true))))
        val g = game(List(5) { 0 }, List(4) { B })
        assertNull(summarise(g.dropLast(1))) // last row still has a move
        assertNull(summarise(g.filterIndexed { i, _ -> i != 2 })) // gap
        assertNull(summarise(g.mapIndexed { i, r -> if (i == 1) r.copy(classification = null) else r }))
        assertNull(summarise(g.mapIndexed { i, r -> if (i == 1) r.copy(cp = null, mate = null) else r }))
    }

    private fun phases(vararg placements: String) = summarise(
        placements.mapIndexed { i, p -> row(i, 0, B, p, last = i == placements.size - 1) },
    )!!.phases

    @Test fun phaseTable() {
        val end = "4k3/8/8/8/8/8/8/R3KB1r" // 3 pieces
        assertEquals(listOf(Phase.OPENING, Phase.OPENING), phases(full, full))
        assertEquals(Phase.OPENING, phases(*Array(20) { full }).last()) // ply 19
        assertEquals(Phase.MIDDLEGAME, phases(*Array(21) { full }).last()) // ply 20
        assertEquals(Phase.ENDGAME, phases(full, end).last())
        // never goes back
        assertEquals(listOf(Phase.OPENING, Phase.ENDGAME, Phase.ENDGAME), phases(full, end, full))
    }

    @Test fun phaseBoundaryPieceCounts() {
        fun phaseOf(p: String) = phases(p, p)[0]
        assertEquals(Phase.OPENING, phaseOf("rnbqkbnr/8/8/8/8/8/8/RNBQK3")) // 11
        assertEquals(Phase.MIDDLEGAME, phaseOf("rnbqkbnr/8/8/8/8/8/8/RNBK4")) // 10
        assertEquals(Phase.MIDDLEGAME, phaseOf("rnbqkbnr/8/8/8/8/8/8/4K3")) // 7
        assertEquals(Phase.ENDGAME, phaseOf("rnbqkb1r/8/8/8/8/8/8/4K3")) // 6
    }

    @Test fun turningPointsCapAndOrder() {
        // win% drops per mover (python3 from the cp values): ply0 17.62, ply1 17.62, ply2 25.11, ply3 50.23,
        // ply4 7.49, ply5 0, ply6 48.97, ply7 0. Top 3 by drop = plies 3, 6, 2; returned in ply order.
        val evals = listOf(0, -200, 0, -300, 300, 200, 200, -400, -400)
        val s = summarise(game(evals, List(8) { G }))!!
        assertEquals(listOf(2, 3, 6), s.turningPoints)
    }

    @Test fun turningPointTiesPreferEarlierPly() {
        // eight equal drops (White -300 then Black restores 0): the earliest three win the tie
        val cps = listOf(0, -300, 0, -300, 0, -300, 0, -300, 0)
        val s = summarise(game(cps, List(8) { G }))!!
        assertEquals(listOf(0, 1, 2), s.turningPoints)
    }

    @Test fun badByPhaseCountsMistakesAndBlunders() {
        val g = game(listOf(0, -300, -300), listOf(Classification.MISTAKE, G))
        val s = summarise(g)!!
        assertEquals(1, s.white.badByPhase[Phase.OPENING])
        assertEquals(0, s.black.badByPhase[Phase.OPENING])
        assertNotNull(s.phases)
    }

    @Test fun accuracyByPhase() {
        val s = summarise(game(listOf(0, -300, -300), listOf(Classification.MISTAKE, G)))!!
        assertTrue(s.white.accuracyByPhase[Phase.OPENING]!! < 60)
        assertEquals(100.0, s.black.accuracyByPhase[Phase.OPENING]!!, 0.01)
        assertNull(s.white.accuracyByPhase[Phase.MIDDLEGAME])
        assertNull(s.black.accuracyByPhase[Phase.ENDGAME])
    }
}

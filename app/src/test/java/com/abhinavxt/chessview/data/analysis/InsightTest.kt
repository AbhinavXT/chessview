package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.ThreatKind
import com.abhinavxt.chessview.chess.looseSquares
import com.abhinavxt.chessview.chess.threats
import com.abhinavxt.chessview.data.analysis.Classification.BLUNDER
import com.abhinavxt.chessview.data.analysis.Classification.INACCURACY
import com.abhinavxt.chessview.data.analysis.Classification.MISTAKE
import com.abhinavxt.chessview.data.insights.Spent
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightTest {
    private fun row(fen: String, move: String?, best: String?, pv: String, cp: Int?, mate: Int? = null) =
        PlyAnalysisEntity(1, 0, fen, move, null, if (mate == null) cp else null, mate, best, pv, 16, null)

    private fun run(
        fen: String, move: String, best: String? = null, cp: Int? = 0, mate: Int? = null,
        reply: String? = null, replyPv: String = reply ?: "", afterCp: Int? = 0, afterMate: Int? = null,
        prevMove: String? = null, cls: Classification = BLUNDER, spent: Spent? = null, clock: Int? = null,
    ): Insight {
        val after = Position.fromFen(fen).play(move).fen
        val prev = prevMove?.let { row("8/8/8/8/8/8/8/8 w - - 0 1", it, null, "", 0) }
        return insight(prev, row(fen, move, best, "", cp, mate), row(after, null, reply, replyPv, afterCp, afterMate), cls, spent, clock)
    }

    @Test fun hungPiece() {
        val i = run("4k3/1b6/8/8/8/8/8/R2QK3 w - - 0 1", "d1d5", best = "d1d2", reply = "b7d5", replyPv = "b7d5 a1a2 d5e4", afterCp = -800)
        assertEquals(Cause.HUNG_PIECE, i.cause)
        assertTrue("d5" in i.marks)
        assertEquals(listOf("b7d5", "a1a2", "d5e4"), i.refutation)
        assertEquals("Moves the queen to d5, where it can be taken (…Bxd5).", i.lines[0])
        assertTrue(i.lines.toString(), i.lines.contains("After Qd5 your queen on d5 is attacked and not defended well enough."))
        assertTrue(i.lines.toString(), i.lines.contains("Their best reply …Bxd5 Ra2 Be4 wins a queen."))
        assertEquals("Before you let go of a move: which of my pieces are undefended or attacked more than defended?", i.tip)
        assertTrue(i.lines.size <= 4)
    }

    @Test fun ignoredThreat() {
        // Black's Bb6 already attacks the loose Nd4; White plays a king move instead.
        val i = run("4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 1", "g1h1", best = "d4e2", reply = "b6d4", replyPv = "b6d4 h1g1 d4e5", afterCp = -300)
        assertEquals(Cause.IGNORED_THREAT, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("Your opponent was threatening …Bxd4+, winning your knight on d4. Kh1 did not deal with it."))
        assertEquals("First question every move: what does my opponent's last move threaten?", i.tip)
    }

    @Test fun ignoredMateThreat() {
        // Black threatens ...Ra1#; White pushes a pawn.
        val i = run("r3k3/8/8/8/8/1P6/5PPP/6K1 w - - 0 1", "b3b4", reply = "a8a1", afterMate = -1)
        assertEquals(Cause.IGNORED_THREAT, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("Your opponent was threatening …Ra1#, mate. b4 did not deal with it."))
    }

    @Test fun looseButNotHangingPieceIsMarkedOnlyWhenTheReplyHitsIt() {
        // Nd4 is defended by the pawn on e3 before the move; moving the pawn leaves it with no defender.
        val i = run("4k3/8/8/8/3N4/4P3/8/6K1 w - - 0 1", "e3e4", best = "g1f1", reply = "e8d7", afterCp = -50, cls = INACCURACY)
        assertTrue("d4" in i.marks)
        assertTrue(i.lines.none { it.contains("has no defender") })
        val j = run("4k3/8/1b6/8/3N4/4P3/8/6K1 w - - 0 1", "e3e4", best = "g1f1", reply = "b6d4", replyPv = "b6d4 g1f1 d4e5", afterCp = -300)
        assertTrue(j.lines.toString(), j.lines.contains("After e4 your knight on d4 is attacked and not defended well enough."))
    }

    @Test fun looseReplyLine() {
        // The knight on d4 is not attacked, so it is loose, not hanging; the reply goes to d4 anyway.
        val i = run("4k3/8/8/8/3N4/4P3/8/6K1 w - - 0 1", "e3e4", best = "g1f1", reply = "e8d7", afterCp = -50, cls = INACCURACY)
        assertEquals(setOf("d4"), i.marks)
        val posAfter = Position.fromFen("4k3/8/8/8/3NP3/8/8/6K1 b - - 0 1")
        assertEquals(listOf("d4"), looseSquares(posAfter, true).loose)
        assertTrue(looseSquares(posAfter, true).hanging.isEmpty())
    }

    @Test fun lastMoveBlindness() {
        // Black's knight has just come to e4 (so White is not in check); the best reply starts from it.
        val i = run(
            "4k3/8/8/8/4n3/8/8/4K2R w - - 0 1", "h1h2", best = "h1h8", reply = "e4d2", replyPv = "e4d2 h2h8 e8d7",
            afterCp = -100, prevMove = "g5e4", cls = MISTAKE,
        )
        assertEquals(Cause.LAST_MOVE_BLINDNESS, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("The reply uses the knight your opponent just moved to e4: look at what each moved piece attacks."))
        assertEquals("List the squares the piece that just moved now attacks.", i.tip)
    }

    @Test fun timeTroubleIsAFactNotACause() {
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", afterCp = -200, spent = Spent(2, false), clock = 12, cls = MISTAKE)
        assertEquals(Cause.POSITIONAL, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("You had 0:12 left."))
        assertTrue(i.lines.toString(), i.lines.contains("You spent 2s on this move."))
        assertTrue(i.lines.size <= 4)
        val calm = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", afterCp = -200, spent = Spent(30, false), clock = 300, cls = MISTAKE)
        assertTrue(calm.lines.none { it.startsWith("You ") })
    }

    @Test fun missedWin() {
        val i = run("6k1/5ppp/8/8/8/8/8/R3K3 w - - 0 1", "e1d2", best = "a1a8", mate = 1, afterCp = 900, cls = MISTAKE)
        assertEquals(Cause.MISSED_TACTIC, i.cause)
        assertEquals("Missed mate in 1: Ra8#.", i.lines[0])
        assertEquals("Checks, captures, threats: look for yours before anything else.", i.tip)
    }

    @Test fun allowedMate() {
        val i = run("4r1k1/5ppp/8/8/8/4B3/5PPP/6K1 w - - 0 1", "e3d4", reply = "e8e1", afterMate = -1)
        assertEquals(Cause.ALLOWED_TACTIC, i.cause)
        assertTrue(i.lines[0].startsWith("Allows mate in 1: "))
    }

    @Test fun positionalFallbackAndChangeLine() {
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", cp = 300, afterCp = 0, cls = MISTAKE)
        assertEquals(Cause.POSITIONAL, i.cause)
        assertEquals(
            listOf(
                "No material is lost soon; the position just gets worse. Ra8+ kept you clearly better.",
                "Ra2 dropped your winning chances from 75% to 50% (clearly better → equal).",
            ),
            i.lines,
        )
        assertEquals("Compare two or three candidate moves; prefer the one that improves your worst piece.", i.tip)
    }

    @Test fun badTrade() {
        val i = run("4r1k1/8/8/4p3/8/6B1/8/4R1K1 w - - 0 1", "e1e5", best = "g1f1", reply = "e8e5", replyPv = "e8e5 g1f1", afterCp = -400)
        assertEquals(Cause.BAD_TRADE, i.cause)
        assertEquals("Count attackers and defenders before you capture.", i.tip)
    }

    @Test fun notAFlawGivesNothing() {
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a8", best = "a1a8", cls = Classification.BEST)
        assertNull(i.cause); assertTrue(i.lines.isEmpty()); assertNull(i.tip)
    }

    @Test fun threatsFindMateWinAndFork() {
        // Black to move would play ...Ra1#.
        assertEquals(ThreatKind.MATE, threats("r3k3/8/8/8/8/8/5PPP/6K1 w - - 0 1").single { it.uci == "a8a1" }.kind)
        // Black's Bb6 would take the loose Nd4.
        assertEquals(listOf("d4"), threats("4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 1").single { it.kind == ThreatKind.WIN_PIECE }.targets)
        val fork = threats("4k3/8/8/8/8/2n5/8/2R3K1 w - - 0 1").single { it.kind == ThreatKind.FORK }
        assertEquals("c3e2", fork.uci); assertEquals(listOf("g1", "c1"), fork.targets)
        // The side to move being in check means there is nothing to read.
        assertTrue(threats("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1").isEmpty())
    }
}

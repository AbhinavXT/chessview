package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.chess.ThreatKind
import com.abhinavxt.chessview.chess.looseSquares
import com.abhinavxt.chessview.chess.passTurn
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
        assertEquals("After Qd5 your queen on d5 is attacked and not defended well enough.", i.lines[0]) // explain() repeats it, so it is dropped
        assertTrue(i.lines.toString(), i.lines.none { it.startsWith("Moves the queen") })
        assertTrue(i.lines.toString(), i.lines.contains("After Qd5 your queen on d5 is attacked and not defended well enough."))
        assertTrue(i.lines.toString(), i.lines.contains("Their best reply …Bxd5 Ra2 Be4 wins a queen."))
        assertEquals("Before you let go of a move: which of my pieces are undefended or attacked more than defended?", i.tip)
        assertTrue(i.lines.size <= 4)
    }

    @Test fun ignoredThreat() {
        // Black's Bb6 already attacks the loose Nd4; White plays a king move instead.
        val i = run("4k3/8/1b6/8/3N4/8/8/6K1 w - - 0 1", "g1h1", best = "d4e2", reply = "b6d4", replyPv = "b6d4 h1g1 d4e5", afterCp = -300)
        assertEquals(Cause.IGNORED_THREAT, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("Your opponent was threatening …Bxd4+, winning your knight on d4. Your move Kh1 did not deal with it."))
        assertEquals("First question every move: what does my opponent's last move threaten?", i.tip)
    }

    @Test fun ignoredMateThreat() {
        // Black threatens ...Ra1#; White pushes a pawn.
        val i = run("r3k3/8/8/8/8/1P6/5PPP/6K1 w - - 0 1", "b3b4", reply = "a8a1", afterMate = -1)
        assertEquals(Cause.IGNORED_THREAT, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("Your opponent was threatening …Ra1#, mate. Your move b4 did not deal with it."))
    }

    @Test fun hangingLineAfterQuietMove() {
        val j = run("4k3/8/1b6/8/3N4/4P3/8/6K1 w - - 0 1", "e3e4", best = "g1f1", reply = "b6d4", replyPv = "b6d4 g1f1 d4e5", afterCp = -300)
        assertTrue(j.lines.toString(), j.lines.contains("After e4 your knight on d4 is attacked and not defended well enough."))
    }

    @Test fun looseLineOnlyWhenTheReplyLineHitsIt() {
        // e4 leaves Nd4 with no defender; Black's rook reaches it with ...Ra4 and ...Rxd4.
        val fen = "r3k3/8/8/8/3N4/4P3/8/6K1 w - - 0 1"
        val hit = run(fen, "e3e4", best = "g1f1", reply = "a8a4", replyPv = "a8a4 g1f1 a4d4", afterCp = -50, cls = INACCURACY)
        assertEquals(setOf("d4"), hit.marks)
        assertTrue(hit.lines.toString(), hit.lines.contains("After e4 your knight on d4 has no defender."))
        val miss = run(fen, "e3e4", best = "g1f1", reply = "e8d7", replyPv = "e8d7 g1f1", afterCp = -50, cls = INACCURACY)
        assertTrue(miss.marks.isEmpty()); assertTrue(miss.lines.none { it.contains("no defender") })
    }

    @Test fun blackMoverUsesBlackPointOfView() {
        // Black's Qd4?? hangs to Bxd4; scores are White POV, so the mover's chances fall from 50% to 4%.
        val i = run("r2qk3/8/8/8/8/8/1B6/4K3 b - - 0 1", "d8d4", best = "d8d7", reply = "b2d4", replyPv = "b2d4 a8a7 e1e2", afterCp = 800)
        assertEquals(Cause.HUNG_PIECE, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("After …Qd4 your queen on d4 is attacked and not defended well enough."))
        assertTrue(i.lines.toString(), i.lines.contains("Your move …Qd4 dropped your winning chances from 50% to 4% (equal → losing)."))
        assertTrue(i.lines.toString(), i.lines.contains("Their best reply Bxd4 Ra7 Ke2 wins a queen."))
    }

    @Test fun promotionReplyIsReadable() {
        val i = run("4k3/8/8/8/8/8/p6K/8 w - - 0 1", "h2h3", reply = "a2a1q", replyPv = "a2a1q h3g3", afterCp = -800)
        assertEquals(listOf("a2a1q", "h3g3"), i.refutation)
        assertTrue(i.cause != null && i.lines.isNotEmpty())
    }

    @Test fun missingReplyLineIsNotCalledPositional() {
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", afterCp = -200, cls = MISTAKE)
        assertEquals(Cause.UNKNOWN, i.cause); assertNull(i.tip)
        assertTrue(i.lines.toString(), i.lines.none { it.contains("No material") })
        assertEquals("The engine preferred Ra8+.", i.lines[0])
        assertTrue(i.lines.last().startsWith("Your move Ra2 dropped"))
    }

    @Test fun missingEvalDropsOnlyTheChangeLine() {
        val fen = "4k3/8/8/8/8/8/8/R3K3 w - - 0 1"
        val after = Position.fromFen(fen).play("a1a2").fen
        val i = insight(null, row(fen, "a1a2", "a1a8", "", null), row(after, null, "e8d8", "e8d8 a2a3", null), MISTAKE, null, null)
        assertEquals(Cause.POSITIONAL, i.cause)
        assertTrue(i.lines.none { it.contains("winning chances") } && i.lines.isNotEmpty())
    }

    @Test fun changeLineSurvivesTheLineBudget() {
        val i = run(
            "4k3/1b6/8/8/8/8/8/R2QK3 w - - 0 1", "d1d5", best = "d1d2", reply = "b7d5", replyPv = "b7d5 a1a2 d5e4",
            afterCp = -800, spent = Spent(2, false), clock = 5,
        )
        assertEquals(4, i.lines.size)
        assertTrue(i.lines.any { it.startsWith("Your move Qd5 dropped") })
        assertTrue(i.lines.takeLast(2) == listOf("You had 0:05 left.", "You spent 2s on this move."))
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
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", reply = "e8d8", replyPv = "e8d8 a2a3", afterCp = -200, spent = Spent(2, false), clock = 12, cls = MISTAKE)
        assertEquals(Cause.POSITIONAL, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("You had 0:12 left."))
        assertTrue(i.lines.toString(), i.lines.contains("You spent 2s on this move."))
        assertTrue(i.lines.size <= 4)
        val calm = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", reply = "e8d8", replyPv = "e8d8 a2a3", afterCp = -200, spent = Spent(30, false), clock = 300, cls = MISTAKE)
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
        val i = run("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a2", best = "a1a8", cp = 300, reply = "e8d8", replyPv = "e8d8 a2a3", afterCp = 0, cls = MISTAKE)
        assertEquals(Cause.POSITIONAL, i.cause)
        assertTrue(i.lines.toString(), i.lines.containsAll(listOf(
            "No material is lost soon; the position just gets worse. The best move, Ra8+, kept you clearly better.",
            "Your move Ra2 dropped your winning chances from 75% to 50% (clearly better → equal).",
        )))
        assertEquals("Compare two or three candidate moves; prefer the one that improves your worst piece.", i.tip)
    }

    @Test fun badTrade() {
        // Rxe5? Rxe5 and Black's queen on h8 stops Kxe5, so the rook is lost for a pawn without being "hanging".
        val i = run("4r1kq/8/8/4p3/3K4/8/8/4R3 w - - 0 1", "e1e5", best = "d4c3", reply = "e8e5", replyPv = "e8e5 d4c3", afterCp = -400)
        assertEquals(Cause.BAD_TRADE, i.cause)
        assertTrue(i.lines.toString(), i.lines.contains("Their best reply …Rxe5 Kc3 wins material: your rook for a pawn."))
        assertEquals("Count attackers and defenders before you capture.", i.tip)
    }

    @Test fun headlinePrefersTheExplanation() {
        val fen = "4r1kq/8/8/4p3/3K4/8/8/4R3 w - - 0 1"
        val before = row(fen, "e1e5", "d4c3", "", 0)
        val after = row(Position.fromFen(fen).play("e1e5").fen, null, "e8e5", "e8e5 d4c3", -400)
        assertEquals("Rxe5 loses material: …Rxe5.", headline(before, after, BLUNDER))
        assertNull(headline(before, after, null))
    }

    @Test fun tradeGroupsEqualPieces() {
        assertEquals("your rook for two pawns", trade("4k3/8/1p6/p7/8/1N6/8/R3K3 w - - 0 1", listOf("a1a5", "b6a5", "b3a5")))
        assertNull(trade("4k3/8/1p6/p7/8/1N6/8/R3K3 w - - 0 1", listOf("a1a5")))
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

    @Test fun passTurnFlipsSideAndClearsEnPassant() {
        assertEquals("rnbqkbnr/pppp1ppp/8/4p3/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 2", passTurn("rnbqkbnr/pppp1ppp/8/4p3/8/8/PPPPPPPP/RNBQKBNR w KQkq e6 0 2"))
        assertEquals("4k3/8/8/8/8/8/4r3/4K3 b - - 0 1", passTurn("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1")) // in check: still just flipped
    }
}

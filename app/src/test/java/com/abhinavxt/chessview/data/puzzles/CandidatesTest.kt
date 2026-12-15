package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.engine.EngineEval
import org.junit.Assert.assertEquals
import org.junit.Test

class CandidatesTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private val blackFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1"

    private fun game(white: String = "2im2im", black: String = "opp") = GameEntity(
        url = "u", pgn = "", endTime = 0, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
        initialFen = start, finalFen = start, whiteUsername = white, whiteRating = 0, whiteResult = "",
        blackUsername = black, blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null,
        archiveUrl = "", importedAt = 0,
    )

    private fun ply(n: Int, fen: String, cp: Int?, cls: String? = null, move: String? = "e2e4", best: String? = "d2d4", mate: Int? = null) =
        PlyAnalysisEntity(1, n, fen, move, null, cp, mate, best, "", 10, cls)

    private fun cands(g: GameEntity, vararg p: PlyAnalysisEntity) = puzzleCandidates(g, p.toList(), "2IM2IM").map { it.ply }

    @Test fun whiteBlunderKept() {
        assertEquals(listOf(0), cands(game(), ply(0, start, 100, "BLUNDER"), ply(1, blackFen, -400)))
    }

    @Test fun blackToMoveFenUsesBlackPlayer() {
        // FEN says Black to move at ply 0 (even ply), so the Black player's name matters
        assertEquals(listOf(0), cands(game("opp", "2im2im"), ply(0, blackFen, -100, "MISTAKE"), ply(1, start, 300)))
        assertEquals(emptyList<Int>(), cands(game("2im2im", "opp"), ply(0, blackFen, -100, "MISTAKE"), ply(1, start, 300)))
    }

    @Test fun opponentBlunderIgnored() {
        assertEquals(emptyList<Int>(), cands(game("opp", "2im2im"), ply(0, start, 100, "BLUNDER"), ply(1, blackFen, -400)))
    }

    @Test fun inaccuracyAndGoodIgnored() {
        assertEquals(emptyList<Int>(), cands(game(), ply(0, start, 100, "INACCURACY"), ply(1, blackFen, -100)))
        assertEquals(emptyList<Int>(), cands(game(), ply(0, start, 100, "GOOD"), ply(1, blackFen, 90)))
    }

    @Test fun bestMoveEqualsMoveIgnored() {
        assertEquals(emptyList<Int>(), cands(game(), ply(0, start, 100, "BLUNDER", best = "e2e4"), ply(1, blackFen, -400)))
    }

    @Test fun alreadyLostSkippedAndNearLostKept() {
        // win% for White: -650cp is just under 10, -550cp is just over
        assertEquals(emptyList<Int>(), cands(game(), ply(0, start, -650, "BLUNDER"), ply(1, blackFen, -1000)))
        assertEquals(listOf(0), cands(game(), ply(0, start, -550, "BLUNDER"), ply(1, blackFen, -1000)))
    }

    @Test fun mateScoresUseWinPercent() {
        // White mates in 3 before (100%), then the eval collapses to 0 after the move
        assertEquals(listOf(0), cands(game(), ply(0, start, null, "BLUNDER", mate = 3), ply(1, blackFen, 0)))
    }

    @Test fun blunderOnLastMoveKept() {
        // the runner stores a final-position row with move = null
        assertEquals(listOf(0), cands(game(), ply(0, start, 100, "BLUNDER"), ply(1, blackFen, -400, move = null, best = null)))
    }

    private fun line(move: String, win: Double) = EngineEval(winToCp(win), null, move, listOf(move), 10)

    // inverse of the win% curve
    private fun winToCp(win: Double): Int {
        val x = (win - 50) / 50
        return (kotlin.math.ln((1 + x) / (1 - x)) / 0.00368208).toInt()
    }

    @Test fun acceptedTwoKept() {
        assertEquals(listOf("a", "b"), acceptedMoves(start, listOf(line("a", 60.0), line("b", 57.0), line("c", 40.0))))
    }

    @Test fun acceptedBestNotFirstLine() {
        // line 1 is not the best: b (60) is, so a (57) is within 5 and c (40) is not
        assertEquals(listOf("a", "b"), acceptedMoves(start, listOf(line("a", 57.0), line("b", 60.0), line("c", 40.0))))
    }

    @Test fun acceptedThreeAllReturned() {
        assertEquals(3, acceptedMoves(start, listOf(line("a", 60.0), line("b", 58.0), line("c", 56.0))).size)
    }

    @Test fun acceptedBlackPerspective() {
        // White-POV win 40/43/60 means Black has 60/57/40
        assertEquals(listOf("a", "b"), acceptedMoves(blackFen, listOf(line("a", 40.0), line("b", 43.0), line("c", 60.0))))
    }

    @Test fun acceptedMateLine() {
        val mate = EngineEval(null, 2, "a", listOf("a"), 10)
        val cp = EngineEval(300, null, "b", listOf("b"), 10)
        assertEquals(listOf("a"), acceptedMoves(start, listOf(mate, cp)))
    }

    @Test fun judgeVerdicts() {
        val acc = listOf("a", "b")
        assertEquals(Verdict.CORRECT_BEST, judge("a", acc, "p", "a"))
        assertEquals(Verdict.CORRECT_OK, judge("a", acc, "p", "b"))
        assertEquals(Verdict.PLAYED, judge("a", acc, "p", "p"))
        assertEquals(Verdict.WRONG, judge("a", acc, "p", "z"))
    }
}

package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpeningCardsTest {
    private val game = GameEntity(
        id = 5, url = "u", pgn = "", endTime = 0, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
        initialFen = "", finalFen = "", whiteUsername = "Me", whiteRating = 0, whiteResult = "",
        blackUsername = "opp", blackRating = 0, blackResult = "", whiteAccuracy = null, blackAccuracy = null, archiveUrl = "", importedAt = 0,
    )
    private fun fen(ply: Int) = "f$ply ${if (ply % 2 == 0) "w" else "b"} - - 0 1"

    private fun row(ply: Int, cls: String?, move: String? = "m$ply", best: String? = "b$ply", cp: Int = 50, second: String? = null, cp2: Int? = null) =
        PlyAnalysisEntity(5, ply, fen(ply), move, "s$ply", cp, null, best, "", 12, cls, cp2, null, second)

    private fun rows(vararg over: PlyAnalysisEntity) = (0..24).map { n -> over.firstOrNull { it.ply == n } ?: row(n, "GOOD") }

    @Test fun firstFlawIsTheCardAndBookIsSkipped() {
        val c = openingCard(game, rows(row(0, "BOOK"), row(2, "BOOK"), row(4, "MISTAKE", second = "x", cp2 = 40), row(6, "BLUNDER")), "me", null, now = 9)!!
        assertEquals(4, c.ply); assertEquals(fen(4), c.fen); assertEquals("me", c.username)
        assertEquals("s0 s1 s2 s3", c.path)
        assertEquals("b4 x", c.accepted) // second line within ACCEPT of the best
        assertEquals("m4", c.played); assertEquals("MISTAKE", c.classification); assertEquals(5L, c.gameId); assertEquals(9L, c.createdAt)
    }

    @Test fun secondLineOutsideAcceptAndPlayedMoveAreLeftOut() {
        assertEquals("b4", openingCard(game, rows(row(4, "BLUNDER", second = "x", cp2 = -300)), "me", null)!!.accepted)
        assertEquals("b4", openingCard(game, rows(row(4, "BLUNDER", second = "m4", cp2 = 40)), "me", null)!!.accepted)
    }

    @Test fun noCardForOpponentLateBestEqualsPlayedOrNoBest() {
        assertNull(openingCard(game, rows(row(1, "BLUNDER")), "me", null)) // Black's move
        assertNull(openingCard(game, rows(row(20, "BLUNDER")), "me", null))
        assertNull(openingCard(game, rows(row(2, "BLUNDER", best = "m2")), "me", null))
        assertNull(openingCard(game, rows(row(2, "BLUNDER", best = null)), "me", null))
        assertNull(openingCard(game, rows(row(2, "BLUNDER")), "me", List(25) { Phase.MIDDLEGAME }))
    }

    @Test fun blackCardUsesBlackPerspective() {
        val c = openingCard(game.copy(whiteUsername = "x", blackUsername = "ME"), rows(row(3, "INACCURACY", cp = -100, second = "y", cp2 = -110)), "me", null)!!
        assertEquals("b3 y", c.accepted)
    }
}

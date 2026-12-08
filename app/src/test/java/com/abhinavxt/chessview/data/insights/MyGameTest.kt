package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.chesscom.ChessComJson
import com.abhinavxt.chessview.data.database.GameEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal fun entity(
    url: String, end: Long, white: String = "2im2im", black: String = "opp", wr: Int = 1000, br: Int = 1000,
    wres: String = "win", bres: String = "resigned", tc: String = "blitz", ctl: String = "180", rated: Boolean = true,
    pgn: String = "", rules: String = "chess", wacc: Double? = null, bacc: Double? = null,
) = GameEntity(
    url = url, pgn = pgn, endTime = end, timeClass = tc, timeControl = ctl, rules = rules, rated = rated,
    initialFen = "", finalFen = "", whiteUsername = white, whiteRating = wr, whiteResult = wres,
    blackUsername = black, blackRating = br, blackResult = bres, whiteAccuracy = wacc, blackAccuracy = bacc,
    archiveUrl = "", importedAt = 0,
)

class MyGameTest {
    private val fixture = ChessComJson.parseMonth(
        checkNotNull(javaClass.getResource("/chesscom/month-2025-12.json")).readText(),
    ).map {
        entity(
            it.url, it.endTime, it.white.username, it.black.username, it.white.rating, it.black.rating,
            it.white.result, it.black.result, it.timeClass, it.timeControl, it.rated, it.pgn.orEmpty(), rules = it.rules,
            wacc = it.accuracies?.white, bacc = it.accuracies?.black,
        )
    }

    @Test fun fixtureGames() {
        val g = fixture.toMyGames("2IM2IM")
        assertEquals(listOf(Side.White, Side.Black, Side.Black), g.map { it.side })
        assertEquals(listOf(Outcome.Win, Outcome.Win, Outcome.Win), g.map { it.outcome })
        assertEquals(listOf(EndReason.Resignation, EndReason.Timeout, EndReason.Resignation), g.map { it.endReason })
        assertEquals("2im2im won by resignation", g[0].termination)
        assertEquals("alkha099", g[0].opponent)
        assertEquals(100, g[0].opponentRating)
        assertEquals(279, g[0].myRating)
        assertEquals(83.69, g[0].myAccuracy!!, 1e-9)
        assertEquals(38.01, g[0].opponentAccuracy!!, 1e-9)
        assertEquals(64.77, g[1].myAccuracy!!, 1e-9)
        assertEquals(76.96, g[1].opponentAccuracy!!, 1e-9)
        assertNull(g[2].myAccuracy)
        assertEquals("10+0", g[0].timeControlLabel)
        assertEquals("Grob Opening", g[0].opening)
        assertEquals("A00", g[0].eco)
        assertEquals("Queen's Pawn Opening", g[1].openingFamily)
        assertEquals("King's Pawn Opening King's Knight Variation", g[2].opening)
        assertEquals("King's Pawn Opening", g[2].openingFamily)
    }

    @Test fun unknownUserSkipped() {
        val e = listOf(entity("a", 1), entity("b", 2, white = "x", black = "y"))
        assertEquals(listOf("a"), e.toMyGames("2im2im").map { it.url })
        assertEquals(emptyList<MyGame>(), e.toMyGames("nobody"))
    }

    @Test fun outcomesAndReasons() {
        assertEquals(Outcome.Win, outcomeOf("win"))
        for (c in DRAW_CODES) assertEquals(Outcome.Draw, outcomeOf(c))
        for (c in listOf("checkmated", "resigned", "timeout", "abandoned")) assertEquals(Outcome.Loss, outcomeOf(c))
        assertEquals(EndReason.Checkmate, endReasonOf("win", "checkmated"))
        assertEquals(EndReason.Resignation, endReasonOf("resigned", "win"))
        assertEquals(EndReason.Timeout, endReasonOf("timeout", "win"))
        assertEquals(EndReason.Abandoned, endReasonOf("win", "abandoned"))
        assertEquals(EndReason.Agreement, endReasonOf("agreed", "agreed"))
        assertEquals(EndReason.Repetition, endReasonOf("repetition", "repetition"))
        assertEquals(EndReason.Stalemate, endReasonOf("stalemate", "stalemate"))
        assertEquals(EndReason.Insufficient, endReasonOf("insufficient", "insufficient"))
        assertEquals(EndReason.FiftyMove, endReasonOf("50move", "50move"))
        assertEquals(EndReason.TimeoutVsInsufficient, endReasonOf("timevsinsufficient", "timevsinsufficient"))
        assertEquals(EndReason.Other, endReasonOf("win", "kingofthehill"))
    }

    @Test fun outcomeAsBlackAndDraw() {
        val g = listOf(
            entity("a", 1, white = "opp", black = "2im2im", wres = "checkmated", bres = "win"),
            entity("b", 2, white = "opp", black = "2im2im", wres = "agreed", bres = "agreed"),
            entity("c", 3, white = "opp", black = "2IM2im", wres = "win", bres = "timeout"),
        ).toMyGames("2im2im")
        assertEquals(listOf(Outcome.Win, Outcome.Draw, Outcome.Loss), g.map { it.outcome })
        assertEquals(listOf(EndReason.Checkmate, EndReason.Agreement, EndReason.Timeout), g.map { it.endReason })
        assertEquals(Side.Black, g[0].side)
    }

    @Test fun timeControlLabels() {
        assertEquals("10+0", timeControlLabel("600"))
        assertEquals("3+2", timeControlLabel("180+2"))
        assertEquals("30s", timeControlLabel("30"))
        assertEquals("45s+1", timeControlLabel("45+1"))
        assertEquals("1 day", timeControlLabel("1/86400"))
        assertEquals("3 days", timeControlLabel("1/259200"))
        assertEquals("weird", timeControlLabel("weird"))
    }

    @Test fun openingNames() {
        assertEquals("Grob Opening", openingName("https://www.chess.com/openings/Grob-Opening-1...d5-2.h3-e5", "A00"))
        assertEquals("Queen's Gambit Declined", openingName("https://www.chess.com/openings/Queens-Gambit-Declined", null))
        assertEquals("ECO A00", openingName(null, "A00"))
        assertEquals("Unknown opening", openingName(null, null))
        assertEquals("Unknown opening", openingName("https://www.chess.com/foo", ""))
        assertEquals("Queen's Pawn Opening", openingFamily("Queen's Pawn Opening Mikenas Defense"))
        assertEquals("Sicilian Defense", openingFamily("Sicilian Defense Najdorf"))
        assertEquals("Zukertort", openingFamily("Zukertort"))
    }

    @Test fun ratingChangePerTimeClassAndUnrated() {
        // DAO order: newest first
        val newestFirst = listOf(
            entity("b6", 60, wr = 1100, tc = "blitz"),
            entity("r2", 50, wr = 950, tc = "rapid"),
            entity("b5", 40, wr = 1090, tc = "blitz", rated = false),
            entity("b4", 30, wr = 1070, tc = "blitz"),
            entity("r1", 20, wr = 900, tc = "rapid"),
            entity("b1", 10, wr = 1000, tc = "blitz"),
        )
        val m = newestFirst.toMyGames("2im2im").associateBy { it.url }
        assertNull(m.getValue("b1").ratingChange)
        assertNull(m.getValue("r1").ratingChange)
        assertEquals(50, m.getValue("r2").ratingChange)
        assertEquals(70, m.getValue("b4").ratingChange)
        assertNull(m.getValue("b5").ratingChange)
        assertEquals(30, m.getValue("b6").ratingChange) // skips the unrated gap
        assertEquals(newestFirst.map { it.url }, newestFirst.toMyGames("2im2im").map { it.url })
    }

    @Test fun variantsDoNotAffectRatingChange() {
        val g = listOf(
            entity("b3", 30, wr = 1030),
            entity("v", 20, wr = 1500, rules = "chess960"),
            entity("b1", 10, wr = 1000),
        ).toMyGames("2im2im").associateBy { it.url }
        assertNull(g.getValue("v").ratingChange)
        assertEquals(30, g.getValue("b3").ratingChange)
    }

    @Test fun dailyUnderOneDayShowsHours() {
        assertEquals("12 hours", timeControlLabel("1/43200"))
        assertEquals("1 hour", timeControlLabel("1/3600"))
        assertEquals("1/60", timeControlLabel("1/60"))
    }

    @Test fun endTimeTiesOrderByUrl() {
        val g = listOf(entity("b", 10, wr = 1020), entity("a", 10, wr = 1000)).toMyGames("2im2im").associateBy { it.url }
        assertNull(g.getValue("a").ratingChange)
        assertEquals(20, g.getValue("b").ratingChange)
    }

    @Test fun ruyLopezFamilyAndNoFamilyWord() {
        assertEquals("Ruy Lopez", openingFamily("Ruy Lopez Berlin"))
        assertEquals("Ruy Lopez Berlin Defense", openingFamily("Ruy Lopez Berlin Defense Open"))
    }

    @Test fun loseCodeAndVariantResultAreLosses() {
        val g = listOf(
            entity("a", 1, wres = "kingofthehill", bres = "win"),
            entity("b", 2, wres = "lose", bres = "win"),
        ).toMyGames("2im2im")
        assertEquals(listOf(Outcome.Loss, Outcome.Loss), g.map { it.outcome })
        assertEquals(listOf(EndReason.Other, EndReason.Other), g.map { it.endReason })
    }
}

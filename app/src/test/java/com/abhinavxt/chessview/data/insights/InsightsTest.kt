package com.abhinavxt.chessview.data.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private fun pgn(ecoUrl: String) = "[ECO \"X\"]\n[ECOUrl \"https://www.chess.com/openings/$ecoUrl\"]\n\n1. e4 *"

    // oldest -> newest by endTime; list below is given newest first like the DAO.
    private val entities = listOf(
        // t=80 loss as black vs Bob (timeout), rapid unrated
        entity("g8", 80, white = "Bob", black = "2im2im", wres = "win", bres = "timeout", tc = "rapid", ctl = "900+10",
            rated = false, br = 900, pgn = pgn("Sicilian-Defense-Najdorf")),
        // t=70 win vs bob (case differs) as white, blitz, checkmate
        entity("g7", 70, black = "BOB", wr = 1120, br = 1300, wres = "win", bres = "checkmated",
            pgn = pgn("Sicilian-Defense"), wacc = 90.0, bacc = 50.0),
        // t=60 win vs Carl as white, blitz
        entity("g6", 60, black = "Carl", wr = 1100, br = 1000, pgn = pgn("Italian-Game"), wacc = 70.0),
        // t=50 draw as black vs Bob
        entity("g5", 50, white = "Bob", black = "2im2im", wres = "agreed", bres = "agreed", br = 1080,
            pgn = pgn("Italian-Game")),
        // t=40 loss as white vs Dan (resign), blitz
        entity("g4", 40, black = "Dan", wr = 1090, wres = "resigned", bres = "win", pgn = pgn("Italian-Game")),
        // t=30 win vs Eve, rapid rated
        entity("g3", 30, black = "Eve", wr = 800, br = 1500, tc = "rapid", ctl = "600", pgn = pgn("Scotch-Game")),
        // t=20 win vs Bob blitz
        entity("g2", 20, black = "Bob", wr = 1050, br = 1200, pgn = pgn("Italian-Game")),
        // t=10 win vs Bob blitz, first game
        entity("g1", 10, black = "Bob", wr = 1000, br = 1000, pgn = pgn("Italian-Game")),
        // not mine
        entity("zz", 5, white = "x", black = "y"),
    )
    private val ins = computeInsights(entities, "2im2im")
    private val s = ins.stats

    @Test fun overallAndSplits() {
        assertEquals(8, ins.games.size)
        assertEquals(listOf("g8", "g7", "g6", "g5", "g4", "g3", "g2", "g1"), ins.games.map { it.url })
        assertEquals(Wdl(5, 1, 2), s.overall)
        assertEquals(8, s.overall.total)
        assertEquals(5.0 / 8, s.overall.winRate, 1e-9)
        assertEquals(0.0, Wdl().winRate, 0.0)
        assertEquals(Wdl(5, 0, 1), s.bySide.getValue(Side.White))
        assertEquals(Wdl(0, 1, 1), s.bySide.getValue(Side.Black))
        assertEquals(listOf("blitz" to Wdl(4, 1, 1), "rapid" to Wdl(1, 0, 1)), s.byTimeClass)
        assertEquals(listOf("blitz", "rapid"), ins.timeClasses)
        assertEquals(ins.games[1], ins.byUrl["g7"])
    }

    @Test fun ratingSeriesPeakCurrent() {
        assertEquals(listOf(1000, 1050, 1090, 1080, 1100, 1120), s.ratingSeries.getValue("blitz").map { it.rating })
        assertEquals(listOf(10L, 20L, 40L, 50L, 60L, 70L), s.ratingSeries.getValue("blitz").map { it.endTime })
        assertEquals(listOf(800), s.ratingSeries.getValue("rapid").map { it.rating }) // g8 unrated
        assertEquals(RatingPoint(70, 1120), s.peakRating["blitz"])
        assertEquals(1120, s.currentRating["blitz"])
        assertEquals(800, s.currentRating["rapid"])
        assertEquals(20, ins.byUrl.getValue("g7").ratingChange) // 1120 vs 1100 (g6)
        assertEquals(20, ins.byUrl.getValue("g6").ratingChange) // 1100 vs 1080 (g5, as black)
    }

    @Test fun streaks() {
        // oldest->newest: W W W L D W W L
        assertEquals(Streaks(3, 1, Outcome.Loss), s.streaks)
        val winning = computeInsights(listOf(entity("a", 1), entity("b", 2), entity("c", 3, bres = "timeout")), "2im2im")
        assertEquals(Streaks(3, 3, Outcome.Win), winning.stats.streaks)
        val drawBreaks = computeInsights(
            listOf(entity("a", 1), entity("b", 2, wres = "agreed", bres = "agreed"), entity("c", 3)), "2im2im",
        )
        assertEquals(Streaks(1, 1, Outcome.Win), drawBreaks.stats.streaks)
        assertEquals(Streaks(0, 0, null), computeInsights(emptyList(), "2im2im").stats.streaks)
    }

    @Test fun bestWinAndEndings() {
        assertEquals("g3", s.bestWin?.url) // opponent 1500 rated
        assertEquals(listOf(EndReason.Resignation to 4, EndReason.Checkmate to 1), s.winEndings)
        assertEquals(listOf(EndReason.Resignation to 1, EndReason.Timeout to 1).toSet(), s.lossEndings.toSet())
        assertNull(computeInsights(listOf(entity("a", 1, rated = false, br = 3000)), "2im2im").stats.bestWin)
    }

    @Test fun opponentsAndAccuracy() {
        assertEquals(listOf(OpponentStat("Bob", Wdl(3, 1, 1))), s.topOpponents) // name of newest game
        assertEquals(1, s.topOpponents.size) // Carl, Dan, Eve have 1 game
        assertEquals(80.0, s.averageAccuracy!!, 1e-9) // 90 and 70; g8 as black has none
        assertEquals(2, s.accuracyGames)
        assertNull(computeInsights(listOf(entity("a", 1)), "2im2im").stats.averageAccuracy)
    }

    @Test fun openings() {
        val o = ins.openings
        assertEquals(OpeningStat("Italian Game", Side.White, Wdl(3, 0, 1), 60), o.first())
        assertEquals(Wdl(0, 1, 0), o.first { it.family == "Italian Game" && it.side == Side.Black }.wdl)
        assertEquals(Wdl(0, 0, 1), o.first { it.family == "Sicilian Defense" && it.side == Side.Black }.wdl)
        assertEquals(Wdl(1, 0, 0), o.first { it.family == "Sicilian Defense" && it.side == Side.White }.wdl)
        assertEquals(5, o.size)
        assertEquals(ins.games.size, o.sumOf { it.wdl.total })
    }

    @Test fun variantExcludedFromRatingsButCountedInWdl() {
        val i = computeInsights(
            listOf(entity("c", 3, wr = 1010), entity("v", 2, wr = 1900, rules = "chess960"), entity("a", 1, wr = 1000)),
            "2im2im",
        )
        assertEquals(listOf(1000, 1010), i.stats.ratingSeries.getValue("blitz").map { it.rating })
        assertEquals(1010, i.stats.currentRating["blitz"])
        assertEquals(1010, i.stats.peakRating.getValue("blitz").rating)
        assertEquals(3, i.stats.overall.total)
    }

    @Test fun tiedEndTimesAreDeterministic() {
        val a = entity("a", 5, wres = "resigned", bres = "win")
        val b = entity("b", 5)
        assertEquals(computeInsights(listOf(a, b), "2im2im").stats.streaks, computeInsights(listOf(b, a), "2im2im").stats.streaks)
    }

    @Test fun filters() {
        fun ids(f: GameFilter) = ins.games.filter(f::matches).map { it.url }
        assertFalse(GameFilter().isActive)
        assertEquals(8, ids(GameFilter()).size)
        assertEquals(listOf("g8", "g3"), ids(GameFilter(timeClass = "rapid")))
        assertEquals(listOf("g5"), ids(GameFilter(outcome = Outcome.Draw)))
        assertEquals(listOf("g8", "g5"), ids(GameFilter(side = Side.Black)))
        assertEquals(listOf("g7", "g5", "g2", "g1", "g8").sorted(), ids(GameFilter(query = "  BOB ")).sorted())
        assertEquals(listOf("g7"), ids(GameFilter(query = "bob", side = Side.White, timeClass = "blitz", outcome = Outcome.Win,
            openingFamily = "Sicilian Defense")))
        assertEquals(listOf("g6", "g5", "g4", "g2", "g1"), ids(GameFilter(openingFamily = "Italian Game")))
        assertTrue(GameFilter(query = "x").isActive)
        assertFalse(GameFilter(query = "  ").isActive)
        assertTrue(GameFilter(openingFamily = "a").isActive)
    }

    @Test fun ratingChartStartsOnTheClassPlayedMostRecently() {
        val games = listOf(
            entity("b1", 10, tc = "bullet", wr = 1000), entity("b2", 20, tc = "bullet", wr = 1010), entity("b3", 30, tc = "bullet", wr = 1020),
            entity("d2", 500, tc = "daily", wr = 1500), entity("d1", 400, tc = "daily", wr = 1490),
        )
        val series = computeInsights(games, "2im2im").stats.ratingSeries
        assertEquals(30L, series.getValue("bullet").last().endTime) // last point is the newest game of the class
        assertEquals(500L, series.getValue("daily").last().endTime)
        assertEquals("daily", latestRatingClass(series, listOf("bullet", "daily"))) // bullet has more games but ended earlier
    }

    @Test fun slowerHint() {
        fun wdl(w: Int, l: Int) = Wdl(w, 0, l)
        val msg = slowerHint(listOf("blitz" to wdl(19, 31), "rapid" to wdl(13, 12)))
        assertEquals("You score 52% in rapid but 38% in blitz. Slower games suit you; play more rapid.", msg)
        assertNull(slowerHint(listOf("blitz" to wdl(19, 31), "rapid" to wdl(5, 4)))) // under 10 games
        assertNull(slowerHint(listOf("blitz" to wdl(20, 30), "rapid" to wdl(12, 13)))) // gap under 10 points
        assertNull(slowerHint(listOf("rapid" to wdl(10, 20), "blitz" to wdl(30, 20)))) // slower class is worse: no hint
        assertNull(slowerHint(listOf("rapid" to wdl(13, 12)))) // nothing faster to compare
    }
}

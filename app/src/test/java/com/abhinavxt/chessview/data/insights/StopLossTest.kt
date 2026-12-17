package com.abhinavxt.chessview.data.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StopLossTest {
    private val now = 100_000L

    // Newest first; "L" = loss, "W" = win, each game ending 600 s apart, the newest [ago] seconds before now.
    private fun games(results: String, ago: Long = 600): List<MyGame> =
        entities(results, ago).toMyGames("2im2im")

    private fun entities(results: String, ago: Long) = results.mapIndexed { i, c ->
        entity("g$i", now - ago - i * 600L, wres = if (c == 'W') "win" else "resigned", bres = if (c == 'W') "resigned" else "win")
    }

    @Test fun threeLossesFire() = assertEquals(3, lossStreak(games("LLLW"), now, 0))
    @Test fun longerStreakReportsItsLength() = assertEquals(4, lossStreak(games("LLLLW"), now, 0))
    @Test fun twoLossesDoNot() = assertNull(lossStreak(games("LLW"), now, 0))
    @Test fun aWinResets() = assertNull(lossStreak(games("WLLL"), now, 0))
    @Test fun oldStreakDoesNot() = assertNull(lossStreak(games("LLL", ago = 3 * 3600L + 1), now, 0))
    @Test fun noGamesDoNot() = assertNull(lossStreak(emptyList(), now, 0))

    @Test fun onceForAStreak() {
        val start = games("LLL")[2].endTime
        assertNull(lossStreak(games("LLL"), now, start))
        assertNull(lossStreak(games("LLLL"), now, start)) // a fourth loss in the same streak stays quiet
    }
}

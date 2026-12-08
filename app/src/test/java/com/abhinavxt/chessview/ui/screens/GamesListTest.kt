package com.abhinavxt.chessview.ui.screens

import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.insights.toMyGames
import com.abhinavxt.chessview.ui.components.gameDescription
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesListTest {
    private fun entity(url: String, end: Long, white: String = "me", wr: String = "win", br: String = "resigned") = GameEntity(
        url = url, pgn = "", endTime = end, timeClass = "rapid", timeControl = "600", rules = "chess", rated = true,
        initialFen = "", finalFen = "", whiteUsername = white, whiteRating = 279, whiteResult = wr,
        blackUsername = "alkha099", blackRating = 100, blackResult = br,
        whiteAccuracy = 84.2, blackAccuracy = null, archiveUrl = "", importedAt = 0,
    )

    private val utc = ZoneId.of("UTC")

    @Test fun groupsByMonthKeepingOrderAndCounts() {
        // 2025-12-31, 2025-12-01, 2025-11-30 (UTC), newest first
        val games = listOf(
            entity("a", 1767139200), entity("b", 1764547200, wr = "checkmated", br = "win"), entity("c", 1764460800),
        ).toMyGames("me")
        val groups = groupByMonth(games, utc)
        assertEquals(listOf("m-202512", "m-202511"), groups.map { it.key })
        assertEquals(listOf(2, 1), groups.map { it.games.size })
        assertEquals(1, groups[0].wdl.wins)
        assertEquals(1, groups[0].wdl.losses)
    }

    @Test fun emptyGroupsForNoGames() = assertTrue(groupByMonth(emptyList(), utc).isEmpty())

    @Test fun descriptionIsOneSentenceWithKeyFacts() {
        val d = gameDescription(listOf(entity("a", 1767139200)).toMyGames("me").single())
        assertTrue(d, d.startsWith("Win as White against alkha099, rated 100."))
        assertTrue(d, "Accuracy 84 percent" in d)
    }
}

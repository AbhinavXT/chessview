package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.chesscom.ChessComJson
import org.junit.Assert.assertEquals
import org.junit.Test

/** The list query keeps only the PGN up to the first blank line; insights from it must equal insights from the full PGN. */
class HeaderSliceTest {
    private val full = ChessComJson.parseMonth(
        checkNotNull(javaClass.getResource("/chesscom/month-2025-12.json")).readText(),
    ).map {
        entity(
            it.url, it.endTime, it.white.username, it.black.username, it.white.rating, it.black.rating,
            it.white.result, it.black.result, it.timeClass, it.timeControl, it.rated, it.pgn.orEmpty(), rules = it.rules,
            wacc = it.accuracies?.white, bacc = it.accuracies?.black,
        )
    }
    private val light = full.map { e -> e.copy(pgn = e.pgn.let { p -> p.substring(0, p.indexOf("\n\n").takeIf { it > 0 } ?: p.length) }) }

    @Test fun headerOnlyPgnGivesSameInsights() {
        assertEquals(computeInsights(full, "2im2im").stats.copy(bestWin = null), computeInsights(light, "2im2im").stats.copy(bestWin = null))
        assertEquals(
            computeInsights(full, "2im2im").games.map { it.opening to it.termination },
            computeInsights(light, "2im2im").games.map { it.opening to it.termination },
        )
    }
}

package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.chesscom.ChessComJson
import org.junit.Assert.assertEquals
import org.junit.Test

/** The list query keeps only the ECO, ECOUrl and Termination tag lines (mirrored by [slice]); insights from it must equal insights from the full PGN. */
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
    /** Kotlin mirror of the SQL in GameDao.observeGames; keep both in step. */
    private fun slice(pgn: String) = listOf("ECO", "ECOUrl", "Termination").joinToString("") { tag ->
        val at = pgn.indexOf("[$tag \"")
        if (at < 0) "" else pgn.substring(at).substringBefore('\n').trimEnd('\r') + "\n"
    }
    private val light = full.map { e -> e.copy(pgn = slice(e.pgn)) }

    @Test fun sliceHandlesCrlfAndMissingBlankLine() {
        val crlf = "[Event \"x\"]\r\n[ECO \"B01\"]\r\n[ECOUrl \"https://www.chess.com/openings/Scandinavian-Defense\"]\r\n[Termination \"T\"]\r\n\r\n1. e4"
        assertEquals(mapOf("ECO" to "B01", "ECOUrl" to "https://www.chess.com/openings/Scandinavian-Defense", "Termination" to "T"), PgnParser.headers(slice(crlf)))
        assertEquals(mapOf("ECO" to "C20"), PgnParser.headers(slice("[ECO \"C20\"]")))
        assertEquals(emptyMap<String, String>(), PgnParser.headers(slice("1. e4 e5")))
    }

    @Test fun sliceKeepsValuesWithEscapedQuotesAndBrackets() {
        val pgn = "[ECO \"B01\"]\n[Termination \"a \\\"won]\\\" [x] by \\\\\"]\r\n\r\n1. e4"
        assertEquals(mapOf("ECO" to "B01", "Termination" to "a \"won]\" [x] by \\"), PgnParser.headers(slice(pgn)))
    }

    @Test fun headerOnlyPgnGivesSameInsights() {
        assertEquals(computeInsights(full, "2im2im").stats.copy(bestWin = null), computeInsights(light, "2im2im").stats.copy(bestWin = null))
        assertEquals(
            computeInsights(full, "2im2im").games.map { it.opening to it.termination },
            computeInsights(light, "2im2im").games.map { it.opening to it.termination },
        )
    }
}

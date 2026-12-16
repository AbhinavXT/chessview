package com.abhinavxt.chessview.data.chesscom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessComJsonTest {
    private fun res(name: String) =
        checkNotNull(javaClass.getResource("/chesscom/$name")) { name }.readText()

    @Test fun archivesParse() {
        val a = ChessComJson.parseArchives(res("archives.json"))
        assertEquals(9, a.size)
        assertEquals("https://api.chess.com/pub/player/2im2im/games/2025/12", a.first())
    }

    @Test fun monthParse() {
        val g = ChessComJson.parseMonth(res("month-2025-12.json"))
        assertEquals(3, g.size)
        assertEquals(
            listOf(
                "https://www.chess.com/game/live/147391025204",
                "https://www.chess.com/game/live/147391065060",
                "https://www.chess.com/game/live/147410967650",
            ),
            g.map { it.url },
        )
        assertEquals(listOf(279, 122, 305), g.map { it.white.rating })
        assertEquals(listOf(100, 379, 476), g.map { it.black.rating })
        assertEquals(listOf("win", "timeout", "resigned"), g.map { it.white.result })
        assertEquals(Accuracies(83.69, 38.01), g[0].accuracies)
        assertEquals(Accuracies(76.96, 64.77), g[1].accuracies)
        assertNull(g[2].accuracies)
    }

    @Test fun optionalFieldsAndUnknownKeys() {
        val s = """{"games":[{"url":"u","end_time":1,"time_class":"rapid","time_control":"600",
            "fen":"f","extra":{"x":1},"white":{"username":"a","rating":1,"result":"win","uuid":"z"},
            "black":{"username":"b","rating":2,"result":"resigned"}}]}"""
        val g = ChessComJson.parseMonth(s).single()
        assertNull(g.pgn)
        assertNull(g.accuracies)
        assertNull(g.initialSetup)
        assertEquals("chess", g.rules)
    }

    @Test fun parseMonthFromStreamMatchesString() {
        val text = res("month-2025-12.json")
        assertEquals(ChessComJson.parseMonth(text), ChessComJson.parseMonth(text.byteInputStream()))
    }
}

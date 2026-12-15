package com.abhinavxt.chessview.data.chesscom

import org.junit.Assert.assertEquals
import org.junit.Test

class ChessComClientTest {
    @Test fun plainNameIsLowercased() =
        assertEquals("https://api.chess.com/pub/player/me/games/archives", archivesUrl("Me"))

    @Test fun separatorsAreEncodedSoPathAndQueryStayFixed() {
        for (name in listOf("a/b", "x?y", "../x", "..", "a b")) {
            val rest = archivesUrl(name).removePrefix("https://api.chess.com/pub/player/").removeSuffix("/games/archives")
            assertEquals(name, false, rest.any { it == '/' || it == '?' || it == '#' || it == ' ' })
            assertEquals(name, 0, rest.count { it == '/' })
        }
        assertEquals("https://api.chess.com/pub/player/a%2Fb/games/archives", archivesUrl("a/b"))
        assertEquals("https://api.chess.com/pub/player/x%3Fy/games/archives", archivesUrl("x?y"))
    }
}

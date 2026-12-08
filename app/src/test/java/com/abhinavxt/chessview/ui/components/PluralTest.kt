package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.data.insights.Wdl
import org.junit.Assert.assertEquals
import org.junit.Test

class PluralTest {
    @Test fun plurals() {
        assertEquals("1 game", games(1))
        assertEquals("0 games", games(0))
        assertEquals("1 win", wins(1))
        assertEquals("6 losses", losses(6))
        assertEquals("1 loss", losses(1))
        assertEquals("2 draws", draws(2))
        assertEquals("1 win, 1 draw, 2 losses", wdlSpoken(Wdl(1, 1, 2)))
    }
}

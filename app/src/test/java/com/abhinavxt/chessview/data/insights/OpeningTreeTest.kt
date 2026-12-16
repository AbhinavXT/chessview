package com.abhinavxt.chessview.data.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningTreeTest {
    @Test fun countsAndSortsChildren() {
        val t = OpeningTree()
        t.add(1, 10, Outcome.Win, listOf("e4", "c5"))
        t.add(2, 20, Outcome.Loss, listOf("e4", "e5"))
        t.add(3, 30, Outcome.Draw, listOf("e4", "e5"))
        t.add(4, 40, Outcome.Win, listOf("d4"))
        assertEquals(Wdl(2, 1, 1), t.node(emptyList())!!.wdl)
        assertEquals(listOf("e4", "d4"), t.children(emptyList()).map { it.first })
        assertEquals(listOf("e5", "c5"), t.children(listOf("e4")).map { it.first })
        assertEquals(Wdl(0, 1, 1), t.node(listOf("e4", "e5"))!!.wdl)
        assertNull(t.node(listOf("e4", "Nf3")))
        assertTrue(t.children(listOf("e4", "c5")).isEmpty())
    }

    @Test fun outcomeIsPerPlayerPerSide() {
        val t = OpeningTree()
        t.add(1, 1, Outcome.Loss, listOf("e4")) // a Black player lost this one
        assertEquals(Wdl(0, 0, 1), t.node(listOf("e4"))!!.wdl)
    }

    @Test fun depthCap() {
        val t = OpeningTree(maxPlies = 2)
        t.add(1, 1, Outcome.Win, listOf("e4", "e5", "Nf3"))
        assertEquals(1, t.node(listOf("e4", "e5"))!!.wdl.total)
        assertNull(t.node(listOf("e4", "e5", "Nf3")))
    }

    @Test fun gameIdCapKeepsNewest() {
        val t = OpeningTree(idCap = 3)
        for (i in 1L..10L) t.add(i, i, Outcome.Win, listOf("e4"))
        val n = t.node(listOf("e4"))!!
        assertEquals(listOf(10L, 9L, 8L), n.gameIds)
        assertEquals(10, n.wdl.total)
    }

    @Test fun pgnParsedAndMalformedSkipped() {
        val t = OpeningTree()
        assertTrue(t.addPgn(1, 1, Outcome.Win, "[Event \"x\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0"))
        assertFalse(t.addPgn(2, 2, Outcome.Win, "[Event \"x\"]\n\n1. e4 e5 2. Qh9 1-0"))
        assertFalse(t.addPgn(3, 3, Outcome.Win, "[SetUp \"1\"]\n[FEN \"8/8/8/8/8/8/8/K6k w - - 0 1\"]\n\n1. Ka2 1-0"))
        assertEquals(1, t.node(emptyList())!!.wdl.total)
        assertEquals(1, t.node(listOf("e4", "e5", "Nf3", "Nc6"))!!.wdl.total)
    }

    @Test fun existingPrefixTrims() {
        val t = OpeningTree()
        t.add(1, 1, Outcome.Win, listOf("e4", "e5", "Nf3"))
        assertEquals(listOf("e4", "e5"), t.existingPrefix(listOf("e4", "e5", "Bc4", "Bc5")))
        assertEquals(listOf("e4", "e5", "Nf3"), t.existingPrefix(listOf("e4", "e5", "Nf3")))
        assertEquals(emptyList<String>(), t.existingPrefix(listOf("d4")))
    }

    @Test fun moveTextFormat() {
        assertEquals("1. e4 c5 2. Nf3", moveText(listOf("e4", "c5", "Nf3")))
        assertEquals("", moveText(emptyList()))
    }
}

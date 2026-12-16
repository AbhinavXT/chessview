package com.abhinavxt.chessview.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ThemesTest {
    @Test fun names() {
        assertEquals("Mate in 2", themeName("mateIn2"))
        assertEquals("X-Ray attack", themeName("xRayAttack"))
        assertEquals("Anastasia's mate", themeName("anastasiaMate"))
        assertEquals("Hanging piece", themeName("hangingPiece"))
        assertEquals("Fork", themeName("fork"))
        assertEquals("Back rank mate", themeName("backRankMate"))
    }

    @Test fun everyAssetThemeHasExplicitName() {
        val used = java.io.File("src/main/assets/lichess_puzzles.csv").readLines().drop(2)
            .flatMap { trainableThemes(it.substringAfterLast(',')) }.toSet()
        assertTrue(used.isNotEmpty())
        assertEquals(emptySet<String>(), used - NAMES.keys)
    }

    @Test fun weights() {
        assertEquals(0.5, weight(null), 1e-9)
        assertEquals(0.7, weight(ThemeStat(8, 6)), 1e-9)
        assertEquals(1.0 / 6, weight(ThemeStat(10, 1)), 1e-9)
    }

    @Test fun statsCountEachTrainableTagOnly() {
        val s = themeStats(listOf(Triple(" fork short middlegame ", 2, 1), Triple(" fork pin ", 1, 0)))
        assertEquals(ThemeStat(2, 1), s["fork"])
        assertEquals(ThemeStat(1, 0), s["pin"])
        assertNull(s["short"])
    }

    @Test fun metaTagsIgnoredAndRetriesDoNotChangeFirstAttemptResult() {
        val s = tacticsStats(listOf(Triple("fork pin short endgame master", 3, 1), Triple("fork", 1, 0)))
        assertEquals(2, s.attempts); assertEquals(1, s.failures) // 3 attempts with 2 failures is still one missed puzzle
        val fork = s.themes.first { it.tag == "fork" }
        assertEquals(2, fork.attempts); assertEquals(50, fork.successPct)
        assertEquals(1, s.themes.first { it.tag == "pin" }.attempts)
        assertTrue(s.themes.none { it.tag in META })
    }

    @Test fun pickFavoursWeakThemeAndNeverMeta() {
        val stats = mapOf("fork" to ThemeStat(10, 9), "pin" to ThemeStat(10, 1))
        val rnd = Random(42)
        val picks = List(1000) { pickTheme(stats, listOf("fork", "pin", "short"), rnd) }
        assertTrue(picks.count { it == "fork" } >= 600)
        assertTrue(picks.none { it == "short" })
        assertNull(pickTheme(stats, listOf("short", "opening"), rnd))
    }
}

class TacticsStatsTest {
    @Test fun weakestFirstThenUntriedAlphabetical() {
        val s = tacticsStats(listOf(Triple(" fork ", 10, 2), Triple(" fork ", 1, 0), Triple(" fork ", 1, 0), Triple(" pin ", 10, 8), Triple(" pin ", 1, 1), Triple(" skewer ", 4, 0)))
        val names = s.themes.map { it.tag }
        assertEquals(listOf("pin", "fork", "skewer"), names.take(3))
        val rest = s.themes.drop(3)
        assertTrue(rest.all { it.attempts == 0 })
        assertEquals(rest.map { it.name }.sorted(), rest.map { it.name })
        assertEquals(6, s.attempts); assertEquals(3, s.failures)
        assertEquals(66, s.themes.first { it.tag == "fork" }.successPct)
        assertNull(rest.first().successPct)
    }

    @Test fun cardStates() {
        assertEquals(TacticsCardState.Importing(3, 10), cardState(TacticsImportState.Importing(3, 10)))
        assertEquals(TacticsCardState.Error("x"), cardState(TacticsImportState.Error("x")))
        assertEquals(TacticsCardState.Ready, cardState(TacticsImportState.Idle))
        assertEquals(TacticsCardState.Ready, cardState(TacticsImportState.Done))
    }
}

package com.abhinavxt.chessview.ui.screens

import com.abhinavxt.chessview.data.insights.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {
    @Test fun routeRoundTrip() {
        val routes = listOf(
            Route.Game("https://www.chess.com/game/live/1"),
            Route.Game("https://www.chess.com/game/live/1", 12),
            Route.Game("a|b", 0),
            Route.PuzzleSession,
            Route.TacticsSession(null),
            Route.TacticsSession("fork"),
            Route.TacticsSession("fork", com.abhinavxt.chessview.ui.viewmodel.TacticsMode.REVIEW),
            Route.TacticsSession(null, com.abhinavxt.chessview.ui.viewmodel.TacticsMode.WOODPECKER, true),
            Route.Themes,
            Route.Settings,
            Route.OpeningExplorer,
            Route.OpeningReview,
            Route.OpeningGames("Sicilian Defense", Side.Black),
            Route.OpeningGames("a|b", Side.White),
            Route.Lesson(com.abhinavxt.chessview.data.learn.LessonId.CLOCK_RESERVE),
            Route.ThreatDrill,
        )
        routes.forEach { assertEquals(it, decodeRoute(it.encode())) }
    }

    @Test fun oldTacticsRouteStringsStillDecode() {
        assertEquals(Route.TacticsSession(null), decodeRoute("tactics|"))
        assertEquals(Route.TacticsSession("fork"), decodeRoute("tactics|fork"))
        assertEquals(Route.TacticsSession("fork"), decodeRoute("tactics|fork|BOGUS|x"))
    }

    @Test fun junkDecodesToNull() {
        listOf("", "x", "game", "gameat|x|u", "gameat|3", "opening|White", "opening|Purple|Foo").forEach { assertNull(it, decodeRoute(it)) }
    }

    @Test fun backOrder() {
        val nav = NavState(Tab.Stats, listOf(Route.Game("u1"), Route.Game("u2")))
        assertTrue(nav.back()); assertEquals(Route.Game("u1"), nav.current)
        assertTrue(nav.back()); assertNull(nav.current)
        assertEquals(Tab.Stats, nav.tab)
        assertTrue(nav.back()); assertEquals(Tab.Games, nav.tab)
        assertFalse(nav.back())
    }

    @Test fun selectClearsStack() {
        val nav = NavState(Tab.Games, listOf(Route.Game("u")))
        nav.select(Tab.Openings)
        assertEquals(Tab.Openings, nav.tab)
        assertTrue(nav.stack.isEmpty())
    }

    @Test fun saverRoundTrip() {
        val nav = NavState(Tab.Openings, listOf(Route.OpeningGames("Italian Game", Side.White)))
        val saved = NavState.Saver.run { with(androidx.compose.runtime.saveable.SaverScope { true }) { save(nav) } }!!
        val back = NavState.Saver.restore(saved)!!
        assertEquals(Tab.Openings, back.tab)
        assertEquals(nav.stack.toList(), back.stack.toList())
    }
}

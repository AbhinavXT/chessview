package com.abhinavxt.chessview.ui.screens

import com.abhinavxt.chessview.ui.viewmodel.TacticsMode
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.learn.LessonId

enum class Tab(val label: String, @DrawableRes val icon: Int) {
    Games("Games", R.drawable.ic_games),
    Stats("Stats", R.drawable.ic_stats),
    Openings("Openings", R.drawable.ic_openings),
    Puzzles("Puzzles", R.drawable.ic_puzzles),
    Learn("Learn", R.drawable.ic_learn),
}

sealed interface Route {
    /** [ply] = position index to open the review at; null = final position. */
    data class Game(val url: String, val ply: Int? = null) : Route
    data object PuzzleSession : Route
    /** A Lichess tactics session; [theme] null = weighted to the weakest themes. */
    data class TacticsSession(val theme: String? = null, val mode: TacticsMode = TacticsMode.NORMAL, val blind: Boolean = false) : Route
    data object Themes : Route
    data object Settings : Route
    data object OpeningExplorer : Route
    data object OpeningReview : Route
    data class OpeningGames(val family: String, val side: Side) : Route
    data class Lesson(val id: LessonId) : Route
    data object Drills : Route
    data class Drill(val id: String) : Route
    data object ThreatDrill : Route
}

internal fun Route.encode(): String = when (this) {
    is Route.Game -> if (ply == null) "game|$url" else "gameat|$ply|$url"
    Route.PuzzleSession -> "puzzles"
    Route.Themes -> "themes"
    Route.Settings -> "settings"
    is Route.TacticsSession -> "tactics|${theme.orEmpty()}|${mode.name}|${if (blind) 1 else 0}"
    Route.OpeningExplorer -> "explorer"
    Route.OpeningReview -> "openingreview"
    is Route.OpeningGames -> "opening|${side.name}|$family"
    is Route.Lesson -> "lesson|${id.name}"
    Route.Drills -> "drills"
    is Route.Drill -> "drill|$id"
    Route.ThreatDrill -> "threat"
}

internal fun decodeRoute(s: String): Route? {
    val p = s.split('|', limit = 3)
    return when (p[0]) {
        "game" -> if (p.size >= 2) Route.Game(p.drop(1).joinToString("|")) else null
        "gameat" -> if (p.size == 3) p[1].toIntOrNull()?.let { Route.Game(p[2], it) } else null
        "puzzles" -> Route.PuzzleSession
        "themes" -> Route.Themes
        "settings" -> Route.Settings
        "explorer" -> Route.OpeningExplorer
        "openingreview" -> Route.OpeningReview
        "tactics" -> s.split('|').let { q ->
            Route.TacticsSession(
                q.getOrNull(1)?.ifEmpty { null },
                TacticsMode.entries.firstOrNull { it.name == q.getOrNull(2) } ?: TacticsMode.NORMAL,
                q.getOrNull(3) == "1",
            )
        }
        "opening" -> if (p.size == 3) Side.entries.firstOrNull { it.name == p[1] }?.let { Route.OpeningGames(p[2], it) } else null
        "lesson" -> LessonId.entries.firstOrNull { it.name == p.getOrNull(1) }?.let { Route.Lesson(it) }
        "drills" -> Route.Drills
        "drill" -> p.getOrNull(1)?.let { Route.Drill(it) }
        "threat" -> Route.ThreatDrill
        else -> null
    }
}

@Stable
class NavState(tab: Tab, stack: List<Route>) {
    var tab by mutableStateOf(tab)
        private set
    val stack: SnapshotStateList<Route> = stack.toMutableStateList()
    val current: Route? get() = stack.lastOrNull()

    /** Switches tab and clears the stack; re-tapping the current tab also pops to its root. */
    fun select(t: Tab) {
        stack.clear()
        tab = t
    }

    fun push(r: Route) { stack.add(r) }

    /** Pops a route, else returns to Games, else false so the system can exit. */
    fun back(): Boolean = when {
        stack.isNotEmpty() -> { stack.removeAt(stack.lastIndex); true }
        tab != Tab.Games -> { tab = Tab.Games; true }
        else -> false
    }

    companion object {
        val Saver: Saver<NavState, List<String>> = Saver(
            save = { listOf(it.tab.name) + it.stack.map(Route::encode) },
            restore = { l ->
                NavState(
                    Tab.entries.firstOrNull { it.name == l[0] } ?: Tab.Games,
                    l.drop(1).mapNotNull(::decodeRoute),
                )
            },
        )
    }
}

@Composable
fun rememberNavState(): NavState = rememberSaveable(saver = NavState.Saver) { NavState(Tab.Games, emptyList()) }

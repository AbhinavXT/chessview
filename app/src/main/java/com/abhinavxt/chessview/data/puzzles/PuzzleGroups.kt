package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.analysis.ExplanationKind
import com.abhinavxt.chessview.data.analysis.Phase
import com.abhinavxt.chessview.data.database.PuzzleEntity

enum class GroupBy { THEME, PHASE, OPENING }

/** One tappable group of my puzzles. [solvedPct] counts the first answer (no failures), over puzzles tried; null if none tried. */
data class PuzzleGroup(val name: String, val puzzles: List<PuzzleEntity>, val due: Int, val solvedPct: Int?) {
    val total get() = puzzles.size
}

const val TOP_OPENINGS = 8
const val OTHER_OPENINGS = "Other openings"

val KIND_NAMES = mapOf(
    ExplanationKind.MISSED_MATE to "Missed mate",
    ExplanationKind.ALLOWS_MATE to "Allowed mate",
    ExplanationKind.HANGS_PIECE to "Hanging pieces",
    ExplanationKind.BAD_CAPTURE to "Bad captures",
    ExplanationKind.ALLOWS_FORK to "Allowed forks",
    ExplanationKind.MISSED_FORK to "Missed forks",
    ExplanationKind.MISSED_PIN to "Missed pins",
    ExplanationKind.ALLOWS_PIN to "Allowed pins",
    ExplanationKind.MISSED_MATERIAL to "Missed material",
    ExplanationKind.ALLOWS to "Allowed tactics",
)

private fun kindName(kind: String?) = KIND_NAMES[ExplanationKind.entries.firstOrNull { it.name == kind }] ?: "Other"
private fun phaseName(phase: String?) = Phase.entries.firstOrNull { it.name == phase }?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Other"

private fun group(name: String, ps: List<PuzzleEntity>, now: Long): PuzzleGroup {
    val tried = ps.filter { it.attempts > 0 }
    return PuzzleGroup(name, ps, ps.count { it.dueAt <= now }, if (tried.isEmpty()) null else 100 * tried.count { it.failures == 0 } / tried.size)
}

/**
 * Groups [puzzles] by theme (kind), phase or opening ([openingOf] maps a game id to its opening name). Biggest group
 * first; empty groups never appear; openings beyond the top [TOP_OPENINGS] are merged into [OTHER_OPENINGS].
 */
fun groupPuzzles(puzzles: List<PuzzleEntity>, by: GroupBy, now: Long, openingOf: (Long) -> String?): List<PuzzleGroup> {
    val named = when (by) {
        GroupBy.THEME -> puzzles.groupBy { kindName(it.kind) }
        GroupBy.PHASE -> puzzles.groupBy { phaseName(it.phase) }
        GroupBy.OPENING -> {
            val byName = puzzles.groupBy { openingOf(it.gameId) ?: OTHER_OPENINGS }
            val top = byName.filterKeys { it != OTHER_OPENINGS }.entries.sortedByDescending { it.value.size }.take(TOP_OPENINGS).map { it.key }.toSet()
            puzzles.groupBy { openingOf(it.gameId)?.takeIf { n -> n in top } ?: OTHER_OPENINGS }
        }
    }
    // "Other" sorts last so a big unknown bucket never hides the named groups.
    return named.map { (n, ps) -> group(n, ps, now) }
        .sortedWith(compareBy<PuzzleGroup> { it.name == "Other" || it.name == OTHER_OPENINGS }.thenByDescending { it.total }.thenBy { it.name })
}

/** Up to [size] puzzles: due ones first (box, then dueAt), then not-yet-due ones in the same order as practice. */
fun sessionFrom(puzzles: List<PuzzleEntity>, now: Long, size: Int): List<PuzzleEntity> {
    val order = compareBy<PuzzleEntity>({ it.box }, { it.dueAt })
    val (due, later) = puzzles.partition { it.dueAt <= now }
    return (due.sortedWith(order) + later.sortedWith(order)).take(size)
}

/** [theme] is the Lichess tag to train; [themes] are all tags that fit the mistake (boosted in normal sessions). */
data class Recommendation(val theme: String, val count: Int, val reason: String, val themes: List<String> = listOf(theme))

/** Which Lichess tags train each kind of mistake; the first is the one a "Train" button locks to. */
val KIND_THEMES = mapOf(
    ExplanationKind.MISSED_MATE to listOf("mateIn1", "mateIn2"),
    ExplanationKind.ALLOWS_MATE to listOf("defensiveMove", "backRankMate"),
    ExplanationKind.HANGS_PIECE to listOf("hangingPiece", "defensiveMove"),
    ExplanationKind.BAD_CAPTURE to listOf("trappedPiece", "intermezzo"),
    ExplanationKind.ALLOWS_FORK to listOf("fork", "defensiveMove"),
    ExplanationKind.MISSED_FORK to listOf("fork"),
    ExplanationKind.MISSED_PIN to listOf("pin"),
    ExplanationKind.ALLOWS_PIN to listOf("pin", "skewer"),
    ExplanationKind.MISSED_MATERIAL to listOf("hangingPiece", "capturingDefender"),
    ExplanationKind.ALLOWS to listOf("defensiveMove"),
)

private val PHASE_THEMES = mapOf(Phase.ENDGAME to "endgame", Phase.OPENING to "opening")

private fun reason(kind: ExplanationKind, n: Int): String {
    fun c(one: String, many: String) = "${if (n == 1) one else many} in your last $RECENT_GAMES games"
    return when (kind) {
        ExplanationKind.MISSED_MATE -> "You missed " + c("1 mate", "$n mates")
        ExplanationKind.ALLOWS_MATE -> "You allowed " + c("1 mate", "$n mates")
        ExplanationKind.HANGS_PIECE -> "You hung " + c("1 piece", "$n pieces")
        ExplanationKind.BAD_CAPTURE -> "You made " + c("1 bad capture", "$n bad captures")
        ExplanationKind.ALLOWS_FORK -> "You allowed " + c("1 fork", "$n forks")
        ExplanationKind.MISSED_FORK -> "You missed " + c("1 fork", "$n forks")
        ExplanationKind.MISSED_PIN -> "You missed " + c("1 pin", "$n pins")
        ExplanationKind.ALLOWS_PIN -> "You allowed " + c("1 pin", "$n pins")
        ExplanationKind.MISSED_MATERIAL -> "You missed free material " + c("once", "$n times")
        ExplanationKind.ALLOWS -> "You allowed " + c("1 tactic", "$n tactics")
    }
}

const val RECENT_GAMES = 50

/**
 * Top 3 recommendations from mistake counts per [ExplanationKind] name and per [Phase] name (ENDGAME and OPENING count).
 * Biggest count first, table order on ties; a theme already recommended by a bigger count is not repeated.
 */
fun recommend(kindCounts: Map<String, Int>, phaseCounts: Map<String, Int> = emptyMap()): List<Recommendation> {
    val all = KIND_THEMES.mapNotNull { (k, themes) ->
        val n = kindCounts[k.name] ?: 0
        if (n > 0) Recommendation(themes.first(), n, reason(k, n), themes) else null
    } + PHASE_THEMES.mapNotNull { (p, tag) ->
        val n = phaseCounts[p.name] ?: 0
        if (n > 0) Recommendation(tag, n, "You struggled in $n ${if (p == Phase.ENDGAME) (if (n == 1) "endgame" else "endgames") else (if (n == 1) "opening" else "openings")}") else null
    }
    return all.sortedByDescending { it.count }.distinctBy { it.theme }.take(3)
}

/** Theme tag to mistake count for [pickTheme], from the recommendations. */
fun boostsOf(recs: List<Recommendation>): Map<String, Int> {
    val m = HashMap<String, Int>()
    for (r in recs) for (t in r.themes) m[t] = maxOf(m[t] ?: 0, r.count)
    return m
}

package com.abhinavxt.chessview.data.puzzles

import kotlin.random.Random

/** Lichess tags that describe length, phase, source or outcome rather than a tactic; never weighted or offered. */
val META = setOf(
    "oneMove", "short", "long", "veryLong", "opening", "middlegame", "endgame",
    "master", "masterVsMaster", "superGM", "advantage", "crushing", "equality",
)

data class ThemeStat(val attempts: Int, val failures: Int)

fun trainableThemes(themes: String): List<String> = themes.trim().split(' ').filter { it.isNotEmpty() && it !in META }

/** Per trainable tag, from (themes, attempts, failures) rows of attempted puzzles. */
fun themeStats(rows: List<Triple<String, Int, Int>>): Map<String, ThemeStat> {
    val m = HashMap<String, ThemeStat>()
    for ((themes, attempts, failures) in rows) for (t in trainableThemes(themes)) {
        val s = m[t] ?: ThemeStat(0, 0)
        m[t] = ThemeStat(s.attempts + attempts, s.failures + failures)
    }
    return m
}

/** Laplace-smoothed failure rate: untried is 0.5. */
fun weight(s: ThemeStat?): Double = ((s?.failures ?: 0) + 1.0) / ((s?.attempts ?: 0) + 2.0)

/** Weighted random pick among [available] trainable themes (those with unattempted puzzles); null if none. */
fun pickTheme(stats: Map<String, ThemeStat>, available: Collection<String>, rnd: Random): String? {
    val c = available.filter { it !in META }
    if (c.isEmpty()) return null
    var x = rnd.nextDouble() * c.sumOf { weight(stats[it]) }
    for (t in c) { x -= weight(stats[t]); if (x < 0) return t }
    return c.last()
}

private val OVERRIDES = mapOf(
    "xRayAttack" to "X-ray attack", "enPassant" to "En passant", "doubleBishopMate" to "Double bishop mate",
    "vukovicMate" to "Vuković mate", "underPromotion" to "Underpromotion", "castling" to "Castling",
    "promotion" to "Promotion", "exposedKing" to "Exposed king", "kingsideAttack" to "Kingside attack",
    "queensideAttack" to "Queenside attack",
)

/** `hangingPiece` -> "Hanging piece", `mateIn2` -> "Mate in 2". */
fun themeName(tag: String): String = OVERRIDES[tag]
    ?: tag.replace(Regex("(?<=[a-z])(?=[A-Z0-9])|(?<=[0-9])(?=[A-Za-z])"), " ").lowercase().replaceFirstChar { it.uppercase() }

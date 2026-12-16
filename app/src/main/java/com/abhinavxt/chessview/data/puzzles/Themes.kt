package com.abhinavxt.chessview.data.puzzles

import kotlin.random.Random

/** Lichess tags that describe length, phase, source or outcome rather than a tactic; never weighted or offered. */
val META = setOf(
    "oneMove", "short", "long", "veryLong", "opening", "middlegame", "endgame",
    "master", "masterVsMaster", "superGM", "advantage", "crushing", "equality",
)

/** Counts distinct puzzles: [attempts] tried, [failures] of them missed on the first attempt. */
data class ThemeStat(val attempts: Int, val failures: Int)

fun trainableThemes(themes: String): List<String> = themes.trim().split(' ').filter { it.isNotEmpty() && it !in META }

/**
 * Per trainable tag, from (themes, attempts, failures) rows of attempted puzzles, one puzzle per row. Reviews are only
 * offered for puzzles with a failure, so a puzzle with none was solved on its first attempt and any failure means the
 * first attempt failed: each puzzle counts once, solved or not by its first answer.
 */
fun themeStats(rows: List<Triple<String, Int, Int>>): Map<String, ThemeStat> {
    val m = HashMap<String, ThemeStat>()
    for ((themes, _, failures) in rows) for (t in trainableThemes(themes)) {
        val s = m[t] ?: ThemeStat(0, 0)
        m[t] = ThemeStat(s.attempts + 1, s.failures + failures.coerceAtMost(1))
    }
    return m
}

/** Laplace-smoothed failure rate: untried is 0.5. */
fun weight(s: ThemeStat?): Double = ((s?.failures ?: 0) + 1.0) / ((s?.attempts ?: 0) + 2.0)

/** Weight of a recommended theme is multiplied by min(3, 1 + n/5), n being how often I made that kind of mistake. */
fun boostFactor(n: Int): Double = minOf(3.0, 1.0 + n / 5.0)

/**
 * Weighted random pick among [available] trainable themes (those with unattempted puzzles); null if none.
 * [boost] maps recommended themes to their mistake counts (see [boostFactor]).
 */
fun pickTheme(stats: Map<String, ThemeStat>, available: Collection<String>, rnd: Random, boost: Map<String, Int> = emptyMap()): String? {
    val c = available.filter { it !in META }
    if (c.isEmpty()) return null
    fun w(t: String) = weight(stats[t]) * (boost[t]?.let(::boostFactor) ?: 1.0)
    var x = rnd.nextDouble() * c.sumOf(::w)
    for (t in c) { x -= w(t); if (x < 0) return t }
    return c.last()
}

/** Lichess's English theme names (puzzleTheme.xml) for every non-meta tag in the bundled puzzle set. */
internal val NAMES = mapOf(
    "advancedPawn" to "Advanced pawn",
    "anastasiaMate" to "Anastasia's mate",
    "arabianMate" to "Arabian mate",
    "attackingF2F7" to "Attacking f2 or f7",
    "attraction" to "Attraction",
    "backRankMate" to "Back rank mate",
    "balestraMate" to "Balestra mate",
    "bishopEndgame" to "Bishop endgame",
    "blindSwineMate" to "Blind Swine mate",
    "bodenMate" to "Boden's mate",
    "capturingDefender" to "Capture the defender",
    "castling" to "Castling",
    "clearance" to "Clearance",
    "collinearMove" to "Collinear move",
    "cornerMate" to "Corner mate",
    "defensiveMove" to "Defensive move",
    "deflection" to "Deflection",
    "discoveredAttack" to "Discovered attack",
    "discoveredCheck" to "Discovered check",
    "doubleBishopMate" to "Double bishop mate",
    "doubleCheck" to "Double check",
    "dovetailMate" to "Dovetail mate",
    "enPassant" to "En passant",
    "epauletteMate" to "Epaulette mate",
    "exposedKing" to "Exposed king",
    "fork" to "Fork",
    "hangingPiece" to "Hanging piece",
    "hookMate" to "Hook mate",
    "interference" to "Interference",
    "intermezzo" to "Intermezzo",
    "killBoxMate" to "Kill box mate",
    "kingsideAttack" to "Kingside attack",
    "knightEndgame" to "Knight endgame",
    "mate" to "Checkmate",
    "mateIn1" to "Mate in 1",
    "mateIn2" to "Mate in 2",
    "mateIn3" to "Mate in 3",
    "mateIn4" to "Mate in 4",
    "mateIn5" to "Mate in 5 or more",
    "morphysMate" to "Morphy's mate",
    "operaMate" to "Opera mate",
    "pawnEndgame" to "Pawn endgame",
    "pillsburysMate" to "Pillsbury's mate",
    "pin" to "Pin",
    "promotion" to "Promotion",
    "queenEndgame" to "Queen endgame",
    "queenRookEndgame" to "Queen and Rook",
    "queensideAttack" to "Queenside attack",
    "quietMove" to "Quiet move",
    "rookEndgame" to "Rook endgame",
    "sacrifice" to "Sacrifice",
    "skewer" to "Skewer",
    "smotheredMate" to "Smothered mate",
    "swallowstailMate" to "Swallow's tail mate",
    "trappedPiece" to "Trapped piece",
    "triangleMate" to "Triangle mate",
    "underPromotion" to "Underpromotion",
    "vukovicMate" to "Vuković mate",
    "xRayAttack" to "X-Ray attack",
    "zugzwang" to "Zugzwang",
)

/** `hangingPiece` -> "Hanging piece", `mateIn2` -> "Mate in 2". */
fun themeName(tag: String): String = NAMES[tag]
    ?: tag.replace(Regex("(?<=[a-z])(?=[A-Z0-9])|(?<=[0-9])(?=[A-Za-z])"), " ").lowercase().replaceFirstChar { it.uppercase() }

data class ThemeLine(val tag: String, val name: String, val attempts: Int, val failures: Int) {
    /** Success percentage, null while untried. */
    val successPct get() = if (attempts == 0) null else 100 * (attempts - failures) / attempts
}

/** Distinct puzzles tried and how many of them were missed on the first attempt (see [themeStats]). */
data class TacticsStats(val attempts: Int, val failures: Int, val themes: List<ThemeLine>)

/** Tried themes weakest first (highest [weight], the ones the picker favours), then untried ones alphabetically. */
fun tacticsStats(rows: List<Triple<String, Int, Int>>): TacticsStats {
    val st = themeStats(rows)
    val lines = NAMES.keys.map { ThemeLine(it, themeName(it), st[it]?.attempts ?: 0, st[it]?.failures ?: 0) }
    val (tried, new) = lines.partition { it.attempts > 0 }
    return TacticsStats(
        rows.size, rows.count { it.third > 0 },
        tried.sortedWith(compareByDescending<ThemeLine> { weight(ThemeStat(it.attempts, it.failures)) }.thenBy { it.name }) + new.sortedBy { it.name },
    )
}

/** What the Tactics card on the Puzzles tab shows. */
sealed interface TacticsCardState {
    data class Importing(val read: Int, val total: Int) : TacticsCardState
    data class Error(val message: String) : TacticsCardState
    data object Ready : TacticsCardState
}

/** Idle and Done are both Ready: a session starts the import itself when the table is empty. */
fun cardState(s: TacticsImportState): TacticsCardState = when (s) {
    is TacticsImportState.Importing -> TacticsCardState.Importing(s.read, s.total)
    is TacticsImportState.Error -> TacticsCardState.Error(s.message)
    else -> TacticsCardState.Ready
}

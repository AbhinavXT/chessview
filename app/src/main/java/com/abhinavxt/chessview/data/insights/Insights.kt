package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.database.GameEntity
import kotlin.math.roundToInt

data class Wdl(val wins: Int = 0, val draws: Int = 0, val losses: Int = 0) {
    val total get() = wins + draws + losses
    val winRate: Double get() = if (total == 0) 0.0 else wins.toDouble() / total
    /** Points per game, a draw being half a win. */
    val score: Double get() = if (total == 0) 0.0 else (wins + draws / 2.0) / total
    operator fun plus(o: Outcome): Wdl = when (o) {
        Outcome.Win -> copy(wins = wins + 1)
        Outcome.Draw -> copy(draws = draws + 1)
        Outcome.Loss -> copy(losses = losses + 1)
    }
}

data class RatingPoint(val endTime: Long, val rating: Int)
data class Streaks(val longestWin: Int, val current: Int, val currentOutcome: Outcome?)
data class OpponentStat(val name: String, val wdl: Wdl)
data class OpeningStat(val family: String, val side: Side, val wdl: Wdl, val lastPlayed: Long)

data class Stats(
    val overall: Wdl, val bySide: Map<Side, Wdl>,
    val byTimeClass: List<Pair<String, Wdl>>,
    val ratingSeries: Map<String, List<RatingPoint>>,
    val peakRating: Map<String, RatingPoint>, val currentRating: Map<String, Int>,
    val streaks: Streaks,
    val averageAccuracy: Double?, val accuracyGames: Int,
    val winEndings: List<Pair<EndReason, Int>>, val lossEndings: List<Pair<EndReason, Int>>,
    val bestWin: MyGame?,
    val topOpponents: List<OpponentStat>,
)

data class Insights(val games: List<MyGame>, val stats: Stats, val openings: List<OpeningStat>) {
    val byUrl: Map<String, MyGame> = games.associateBy { it.url }
    val timeClasses: List<String> = games.groupingBy { it.timeClass }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
}

private val SPEED = listOf("bullet", "blitz", "rapid", "daily")

/** A hint to play slower when a slower class (>= 10 games) scores 10+ points above the most-played faster one. */
fun slowerHint(byTimeClass: List<Pair<String, Wdl>>): String? {
    val ranked = byTimeClass.filter { it.first in SPEED }
    return ranked.filter { it.second.total >= 10 }.mapNotNull { (slow, w) ->
        val (fast, fw) = ranked.filter { SPEED.indexOf(it.first) < SPEED.indexOf(slow) }.maxByOrNull { it.second.total } ?: return@mapNotNull null
        if (w.score - fw.score < 0.10) null else Triple(slow, fast, w.score - fw.score) to (w.score to fw.score)
    }.maxByOrNull { it.first.third }?.let { (t, s) ->
        "You score ${(s.first * 100).roundToInt()}% in ${t.first} but ${(s.second * 100).roundToInt()}% in ${t.second}. Slower games suit you; play more ${t.first}."
    }
}

data class GameFilter(
    val timeClass: String? = null, val outcome: Outcome? = null, val side: Side? = null,
    val query: String = "", val openingFamily: String? = null,
) {
    fun matches(g: MyGame): Boolean =
        (timeClass == null || g.timeClass == timeClass) &&
            (outcome == null || g.outcome == outcome) &&
            (side == null || g.side == side) &&
            (openingFamily == null || g.openingFamily == openingFamily) &&
            g.opponent.contains(query.trim(), ignoreCase = true)

    val isActive: Boolean
        get() = timeClass != null || outcome != null || side != null || query.isNotBlank() || openingFamily != null
}

/** The chart to show first: the time class among [classes] played most recently (the busiest one may have stopped months ago). */
fun latestRatingClass(series: Map<String, List<RatingPoint>>, classes: List<String>): String =
    classes.maxByOrNull { series.getValue(it).last().endTime } ?: classes.first()

private fun wdlOf(games: List<MyGame>) = games.fold(Wdl()) { w, g -> w + g.outcome }

fun openingStats(games: List<MyGame>): List<OpeningStat> =
    games.groupBy { it.openingFamily to it.side }.map { (k, gs) ->
        OpeningStat(k.first, k.second, wdlOf(gs), gs.maxOf { it.endTime })
    }.sortedByDescending { it.wdl.total }

fun computeInsights(entities: List<GameEntity>, username: String): Insights {
    val games = entities.toMyGames(username)
    val oldest = games.sortedWith(compareBy({ it.endTime }, { it.url }))
    val rated = oldest.filter { it.entity.rated && it.entity.rules == "chess" }

    val series = rated.groupBy { it.timeClass }
        .mapValues { (_, gs) -> gs.map { RatingPoint(it.endTime, it.myRating) } }

    var longest = 0
    var run = 0
    for (g in oldest) {
        run = if (g.outcome == Outcome.Win) run + 1 else 0
        longest = maxOf(longest, run)
    }
    val lastOutcome = oldest.lastOrNull()?.outcome
    val current = if (lastOutcome == null) 0 else oldest.asReversed().takeWhile { it.outcome == lastOutcome }.size

    val acc = games.mapNotNull { it.myAccuracy }
    val opponents = games.groupBy { it.opponent.lowercase() }.values
        .filter { it.size >= 2 }.sortedByDescending { it.size }.take(5)
        .map { OpponentStat(it.first().opponent, wdlOf(it)) }

    fun endings(o: Outcome) = games.filter { it.outcome == o }.groupingBy { it.endReason }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key to it.value }

    val stats = Stats(
        overall = wdlOf(games),
        bySide = Side.entries.associateWith { s -> wdlOf(games.filter { it.side == s }) },
        byTimeClass = games.groupBy { it.timeClass }.map { (tc, gs) -> tc to wdlOf(gs) }
            .sortedByDescending { it.second.total },
        ratingSeries = series,
        peakRating = series.mapValues { (_, pts) -> pts.maxBy { it.rating } },
        currentRating = series.mapValues { (_, pts) -> pts.last().rating },
        streaks = Streaks(longest, current, lastOutcome),
        averageAccuracy = acc.takeIf { it.isNotEmpty() }?.average(),
        accuracyGames = acc.size,
        winEndings = endings(Outcome.Win),
        lossEndings = endings(Outcome.Loss),
        bestWin = rated.filter { it.outcome == Outcome.Win }.maxByOrNull { it.opponentRating },
        topOpponents = opponents,
    )
    return Insights(games, stats, openingStats(games))
}

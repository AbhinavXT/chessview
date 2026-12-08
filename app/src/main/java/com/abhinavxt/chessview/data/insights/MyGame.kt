package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.data.database.GameEntity

enum class Side { White, Black }
enum class Outcome { Win, Draw, Loss }
enum class EndReason {
    Checkmate, Resignation, Timeout, Abandoned, Agreement, Repetition, Stalemate,
    Insufficient, FiftyMove, TimeoutVsInsufficient, Other,
}

data class MyGame(
    val entity: GameEntity,
    val side: Side, val outcome: Outcome, val endReason: EndReason,
    val termination: String?,
    val myRating: Int, val opponent: String, val opponentRating: Int,
    val myAccuracy: Double?, val opponentAccuracy: Double?,
    val ratingChange: Int?,
    val eco: String?, val opening: String, val openingFamily: String,
    val timeControlLabel: String,
) {
    val url get() = entity.url
    val endTime get() = entity.endTime
    val timeClass get() = entity.timeClass
}

val DRAW_CODES = setOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")

fun outcomeOf(myResult: String): Outcome = when {
    myResult == "win" -> Outcome.Win
    myResult in DRAW_CODES -> Outcome.Draw
    else -> Outcome.Loss
}

fun endReasonOf(white: String, black: String): EndReason =
    when (if (white != "win") white else black) {
        "checkmated" -> EndReason.Checkmate
        "resigned" -> EndReason.Resignation
        "timeout" -> EndReason.Timeout
        "abandoned" -> EndReason.Abandoned
        "agreed" -> EndReason.Agreement
        "repetition" -> EndReason.Repetition
        "stalemate" -> EndReason.Stalemate
        "insufficient" -> EndReason.Insufficient
        "50move" -> EndReason.FiftyMove
        "timevsinsufficient" -> EndReason.TimeoutVsInsufficient
        else -> EndReason.Other
    }

fun timeControlLabel(tc: String): String {
    if (tc.startsWith("1/")) {
        val secs = tc.substring(2).toLongOrNull() ?: return tc
        if (secs < 86400) {
            val h = secs / 3600
            return if (h < 1) tc else if (h == 1L) "1 hour" else "$h hours"
        }
        val days = secs / 86400
        return if (days == 1L) "1 day" else "$days days"
    }
    val parts = tc.split("+")
    if (parts.size > 2) return tc
    val base = parts[0].toIntOrNull() ?: return tc
    val inc = if (parts.size == 2) parts[1].toIntOrNull() ?: return tc else 0
    return when {
        base >= 60 && base % 60 == 0 -> "${base / 60}+$inc"
        inc == 0 -> "${base}s"
        else -> "${base}s+$inc"
    }
}

private val POSSESSIVES = mapOf(
    "Kings" to "King's", "Queens" to "Queen's", "Bishops" to "Bishop's", "Alekhines" to "Alekhine's",
    "Petrovs" to "Petrov's", "Philidors" to "Philidor's", "Owens" to "Owen's", "Birds" to "Bird's",
)
private val MOVE_TOKEN = Regex("""^\d+\..*""")

fun openingName(ecoUrl: String?, eco: String?): String {
    val slug = ecoUrl?.substringAfter("/openings/", "")?.substringBefore('?')?.trim('/').orEmpty()
    val tokens = slug.split('-').takeWhile { !MOVE_TOKEN.matches(it) }.filter { it.isNotEmpty() }
    if (tokens.isNotEmpty()) return tokens.joinToString(" ") { POSSESSIVES[it] ?: it }
    return if (!eco.isNullOrBlank()) "ECO $eco" else "Unknown opening"
}

private val FAMILY_END = setOf("Opening", "Defense", "Defence", "Game", "Gambit", "Attack", "System")

fun openingFamily(name: String): String {
    val words = name.split(' ')
    val i = words.indexOfFirst { it in FAMILY_END }
    return words.take(if (i < 0) 2 else i + 1).joinToString(" ")
}

private class Mine(
    val side: Side, val result: String, val rating: Int, val opponent: String, val opponentRating: Int,
    val accuracy: Double?, val opponentAccuracy: Double?,
)

private fun myEntry(e: GameEntity, u: String): Mine? = when {
    e.whiteUsername.equals(u, true) ->
        Mine(Side.White, e.whiteResult, e.whiteRating, e.blackUsername, e.blackRating, e.whiteAccuracy, e.blackAccuracy)
    e.blackUsername.equals(u, true) ->
        Mine(Side.Black, e.blackResult, e.blackRating, e.whiteUsername, e.whiteRating, e.blackAccuracy, e.whiteAccuracy)
    else -> null
}

fun List<GameEntity>.toMyGames(username: String): List<MyGame> {
    // Rating change: walk oldest -> newest per time class over rated games.
    val change = HashMap<String, Int>() // url -> delta
    val last = HashMap<String, Int>()
    for (e in sortedWith(compareBy({ it.endTime }, { it.url }))) {
        val mine = myEntry(e, username) ?: continue
        // variants (chess960 etc.) have separate rating pools
        if (!e.rated || e.rules != "chess") continue
        last[e.timeClass]?.let { change[e.url] = mine.rating - it }
        last[e.timeClass] = mine.rating
    }
    return mapNotNull { e ->
        val me = myEntry(e, username) ?: return@mapNotNull null
        val h = PgnParser.headers(e.pgn)
        val eco = h["ECO"]
        val name = openingName(h["ECOUrl"], eco)
        MyGame(
            entity = e,
            side = me.side,
            outcome = outcomeOf(me.result),
            endReason = endReasonOf(e.whiteResult, e.blackResult),
            termination = h["Termination"],
            myRating = me.rating, opponent = me.opponent, opponentRating = me.opponentRating,
            myAccuracy = me.accuracy, opponentAccuracy = me.opponentAccuracy,
            ratingChange = change[e.url],
            eco = eco, opening = name, openingFamily = openingFamily(name),
            timeControlLabel = timeControlLabel(e.timeControl),
        )
    }
}

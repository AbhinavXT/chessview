package com.abhinavxt.chessview.ui.components

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.Side
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun fmt(epochSec: Long, pattern: String) =
    DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(Instant.ofEpochSecond(epochSec).atZone(ZoneId.systemDefault()))

/** "31 Dec 2025" */
fun formatDate(epochSec: Long): String = fmt(epochSec, "d MMM yyyy")

/** "December 2025" */
fun formatMonth(epochSec: Long): String = fmt(epochSec, "MMMM yyyy")

/** "+8", "−6" (U+2212), "±0", "" when null */
fun formatDelta(d: Int?): String = when {
    d == null -> ""
    d > 0 -> "+$d"
    d < 0 -> "−${abs(d)}"
    else -> "±0"
}

/** "84%", "–" when null */
fun formatAccuracy(a: Double?): String = if (a == null || !a.isFinite()) "–" else "${a.roundToInt()}%"

/** "1 win", "2 wins", "1 loss", "2 losses". */
fun plural(n: Int, one: String, many: String = "${one}s"): String = "$n ${if (n == 1) one else many}"

fun games(n: Int) = plural(n, "game")
fun wins(n: Int) = plural(n, "win")
fun draws(n: Int) = plural(n, "draw")
fun losses(n: Int) = plural(n, "loss", "losses")

/** "1 win, 1 draw, 2 losses" */
fun wdlSpoken(w: com.abhinavxt.chessview.data.insights.Wdl) = "${wins(w.wins)}, ${draws(w.draws)}, ${losses(w.losses)}"

fun Side.label(): String = name

fun Outcome.label(): String = when (this) {
    Outcome.Win -> "Win"
    Outcome.Draw -> "Draw"
    Outcome.Loss -> "Loss"
}

fun EndReason.label(): String = when (this) {
    EndReason.Checkmate -> "Checkmate"
    EndReason.Resignation -> "Resignation"
    EndReason.Timeout -> "Timeout"
    EndReason.Abandoned -> "Abandoned"
    EndReason.Agreement -> "Agreement"
    EndReason.Repetition -> "Repetition"
    EndReason.Stalemate -> "Stalemate"
    EndReason.Insufficient -> "Insufficient material"
    EndReason.FiftyMove -> "50-move rule"
    EndReason.TimeoutVsInsufficient -> "Timeout vs insufficient material"
    EndReason.Other -> "Other"
}

/** The stored engine line as SAN, at most [max] moves; empty if it cannot be converted. */
internal fun bestLine(fen: String, pv: String, max: Int = 6): String = try {
    var pos = Position.fromFen(fen)
    pv.split(' ').filter { it.isNotEmpty() }.take(max).map { u -> pos.uciToSan(u).also { pos = pos.play(u) } }.joinToString(" ")
} catch (_: IllegalArgumentException) { "" }

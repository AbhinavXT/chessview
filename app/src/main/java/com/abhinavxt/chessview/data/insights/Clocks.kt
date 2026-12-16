package com.abhinavxt.chessview.data.insights

import kotlin.math.roundToInt

/** Seconds spent on a move, and whether it was more than a fifth of the time the player had left. */
data class Spent(val secs: Int, val long: Boolean)

private val CLK = Regex("""\[%clk\s+(\d+):(\d+):(\d+(?:\.\d+)?)]""")
private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
private val MOVE_NUMBER = Regex("""^\d+\.+""")
private const val LONG_THINK_SHARE = 0.2
private const val LONG_THINK_MIN_SECS = 10

/** The clock after each mainline move, in seconds, null where the comment is missing. Mirrors [PgnParser.parse]'s move tokens. */
private fun clocks(pgn: String): List<Double?> {
    val out = ArrayList<Double?>()
    // shortcut: a ';' inside a {} comment would cut it short; chess.com does not emit ';' comments
    val body = pgn.lineSequence().map { it.substringBefore(';') }.dropWhile { it.trim().startsWith("[") || it.isBlank() }.joinToString(" ")
    var i = 0; var depth = 0
    val tok = StringBuilder()
    fun flush() {
        val t = tok.toString(); tok.setLength(0)
        if (t.isNotEmpty() && t !in RESULTS && !t.startsWith("$") && t.replace(MOVE_NUMBER, "").isNotEmpty()) out.add(null)
    }
    while (i < body.length) {
        val c = body[i]
        when {
            c == '{' -> {
                flush()
                val end = body.indexOf('}', i).let { if (it < 0) body.length else it }
                if (depth == 0 && out.isNotEmpty()) CLK.find(body.substring(i, end))?.let { m ->
                    val (h, mi, s) = m.destructured
                    out[out.lastIndex] = h.toInt() * 3600 + mi.toInt() * 60 + s.toDouble()
                }
                i = end
            }
            c == '(' -> { flush(); depth++ }
            c == ')' -> { flush(); if (depth > 0) depth-- }
            depth > 0 -> {}
            c.isWhitespace() -> flush()
            else -> tok.append(c)
        }
        i++
    }
    flush()
    return out
}

/** Per move: time spent = own previous clock - this clock + increment. Null for Daily games, a missing clock or an unreadable time control. */
fun moveSpent(pgn: String, timeControl: String): List<Spent?> {
    val clk = clocks(pgn)
    val parts = timeControl.split('+')
    val base = parts[0].toDoubleOrNull()
    val inc = if (parts.size == 2) parts[1].toDoubleOrNull() else 0.0
    if (timeControl.startsWith("1/") || base == null || inc == null || parts.size > 2) return clk.map { null }
    val own = doubleArrayOf(base, base) // clock before the next move of White, Black
    val known = booleanArrayOf(true, true)
    return clk.mapIndexed { i, now ->
        val side = i % 2
        val before = own[side]; val ok = known[side]
        own[side] = now ?: 0.0; known[side] = now != null
        if (now == null || !ok) null else {
            val spent = (before - now + inc).coerceAtLeast(0.0)
            Spent(spent.roundToInt(), spent >= LONG_THINK_MIN_SECS && spent > LONG_THINK_SHARE * before)
        }
    }
}

/** Per move: the mover's own clock in whole seconds before it was played. Null for Daily games, a missing clock or an unreadable time control. */
fun clockBefore(pgn: String, timeControl: String): List<Int?> {
    val clk = clocks(pgn)
    val base = timeControl.split('+')[0].toDoubleOrNull()
    if (timeControl.startsWith("1/") || base == null || timeControl.count { it == '+' } > 1) return clk.map { null }
    val own = doubleArrayOf(base, base)
    return clk.mapIndexed { i, now -> val b = own[i % 2]; own[i % 2] = now ?: Double.NaN; if (b.isNaN()) null else b.roundToInt() }
}

fun moveTimes(pgn: String, timeControl: String): List<Int?> = moveSpent(pgn, timeControl).map { it?.secs }

/** "14s", "1m 05s". */
fun formatSpent(secs: Int) = if (secs < 60) "${secs}s" else "${secs / 60}m ${"%02d".format(secs % 60)}s"

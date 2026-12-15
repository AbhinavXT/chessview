package com.abhinavxt.chessview.engine

/** Score and line from an `info` line, still from the side to move's point of view. */
data class UciInfo(val cp: Int?, val mate: Int?, val depth: Int, val pv: List<String>, val multipv: Int?)

/** `move` is null for "(none)". */
data class UciBestMove(val move: String?)

object UciParser {
    private val whitespace = Regex("\\s+")

    /** Returns null unless the line is an `info` line carrying an exact score (bound lines are not final). */
    fun parseInfo(line: String): UciInfo? {
        val t = line.trim().split(whitespace)
        if (t.firstOrNull() != "info") return null
        var cp: Int? = null
        var mate: Int? = null
        var depth = 0
        var multipv: Int? = null
        var pv = emptyList<String>()
        var scored = false
        var bound = false
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull() ?: 0; i++ }
                "multipv" -> { multipv = t.getOrNull(i + 1)?.toIntOrNull(); i++ }
                "score" -> {
                    val v = t.getOrNull(i + 2)?.toIntOrNull()
                    when (t.getOrNull(i + 1)) {
                        "cp" -> if (v != null) { cp = v; scored = true }
                        "mate" -> if (v != null) { mate = v; scored = true }
                    }
                    i += 2
                }
                "upperbound", "lowerbound" -> bound = true
                "pv" -> { pv = t.drop(i + 1); i = t.size }
            }
            i++
        }
        return if (scored && !bound) UciInfo(cp, mate, depth, pv, multipv) else null
    }

    /** Returns null unless the line is a `bestmove` line. */
    fun parseBestMove(line: String): UciBestMove? {
        val t = line.trim().split(whitespace)
        if (t.firstOrNull() != "bestmove") return null
        val m = t.getOrNull(1)
        return UciBestMove(if (m == null || m == "(none)" || m == "0000") null else m)
    }
}

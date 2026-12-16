package com.abhinavxt.chessview.data.insights

data class Pgn(val headers: Map<String, String>, val sanMoves: List<String>)

object PgnParser {
    private val HEADER = Regex("""^\[(\w+)\s+"((?:[^"\\]|\\.)*)"\]\s*$""")
    private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
    private val UNESCAPE = Regex("""\\(["\\])""") // only \" and \\ are PGN escapes; one pass, so \\" is a backslash then a quote
    private val MOVE_NUMBER = Regex("""^\d+\.+""")

    fun headers(pgn: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in pgn.lineSequence()) {
            val t = line.trim()
            if (t.isEmpty() && out.isEmpty()) continue
            val m = HEADER.matchEntire(t) ?: break
            out[m.groupValues[1]] = UNESCAPE.replace(m.groupValues[2]) { it.value[1].toString() }
        }
        return out
    }

    fun parse(pgn: String): Pgn {
        val headers = headers(pgn)
        val body = pgn.lineSequence().dropWhile { HEADER.matches(it.trim()) || it.isBlank() }.joinToString(" ")
        val sb = StringBuilder()
        var inComment = false
        var depth = 0
        for (c in body) {
            when {
                inComment -> if (c == '}') inComment = false
                c == '{' -> { inComment = true; sb.append(' ') }
                c == '(' -> depth++
                c == ')' -> if (depth > 0) depth--
                depth > 0 -> {}
                else -> sb.append(c)
            }
        }
        val moves = sb.split(Regex("\\s+")).mapNotNull { tok ->
            if (tok in RESULTS || tok.startsWith("$")) null else tok.replace(MOVE_NUMBER, "").ifEmpty { null }
        }
        return Pgn(headers, moves)
    }
}

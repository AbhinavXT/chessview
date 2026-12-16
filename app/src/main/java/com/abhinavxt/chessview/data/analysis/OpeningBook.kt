package com.abhinavxt.chessview.data.analysis

import java.io.InputStream

data class Opening(val eco: String, val name: String)

/** Named opening positions (lichess chess-openings, CC0) keyed by EPD: the first four FEN fields. */
class OpeningBook(tsv: String) {
    /** Unnamed prefix positions map to null: they are book, but have no name. */
    private val byEpd: Map<String, Opening?> = tsv.lineSequence().drop(1).mapNotNull { line ->
        line.split('\t').takeIf { it.size == 3 }?.let { it[0] to if (it[1].isEmpty()) null else Opening(it[1], it[2]) }
    }.toMap()

    fun lookup(fen: String): Opening? = byEpd[epd(fen)]

    fun isBook(fen: String) = byEpd.containsKey(epd(fen))

    private fun epd(fen: String) = fen.trim().split(Regex("\\s+")).take(4).joinToString(" ")

    companion object {
        /** Reads the whole stream; call off the main thread. */
        fun load(open: () -> InputStream) = OpeningBook(open().use { it.readBytes().decodeToString() })
    }
}

/** Where the game left the book: [ply] is the board ply after the last book move; [name] the deepest named opening on the way. */
data class BookExit(val ply: Int, val name: String?)

/** [fens] are the positions 0..n of the mainline; null when not even the first move is book. */
fun bookExit(fens: List<String>, book: OpeningBook): BookExit? {
    var last = 0
    while (last + 1 < fens.size && book.isBook(fens[last + 1])) last++
    if (last == 0) return null
    return BookExit(last, (last downTo 1).firstNotNullOfOrNull { book.lookup(fens[it])?.name })
}

private fun normOpening(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

/** Games whose chess.com opening name is the book name's family (text before ':') or starts with it at a word boundary. */
fun gamesInOpening(bookName: String, openings: List<String>): Int {
    val family = normOpening(bookName.substringBefore(':'))
    return openings.count { normOpening(it).let { n -> n == family || n.startsWith("$family ") } }
}

fun ordinal(n: Int) = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

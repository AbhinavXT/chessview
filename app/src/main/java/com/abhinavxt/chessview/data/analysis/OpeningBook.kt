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

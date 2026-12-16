package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.replay

/**
 * Prefix tree of the first [maxPlies] plies of a player's games, keyed by SAN. Transpositions are not merged: two move
 * orders reaching the same position are separate nodes. Each node keeps its W/D/L and the newest [idCap] game ids.
 */
class OpeningTree(val maxPlies: Int = 20, val idCap: Int = 50) {
    class Node {
        internal val kids = HashMap<String, Node>()
        var wdl = Wdl(); internal set
        internal val games = ArrayList<Pair<Long, Long>>() // (endTime, id), at most idCap
        /** Newest first. */
        val gameIds: List<Long> get() = games.sortedByDescending { it.first }.map { it.second }
    }

    private val root = Node()

    fun add(gameId: Long, endTime: Long, outcome: Outcome, sans: List<String>) {
        var n = root
        record(n, gameId, endTime, outcome)
        for (san in sans.take(maxPlies)) {
            n = n.kids.getOrPut(san) { Node() }
            record(n, gameId, endTime, outcome)
        }
    }

    private fun record(n: Node, id: Long, t: Long, o: Outcome) {
        n.wdl += o
        n.games.add(t to id)
        if (n.games.size > idCap) n.games.remove(n.games.minBy { it.first })
    }

    /** Null when no game reached [path]. */
    fun node(path: List<String>): Node? = path.fold<String, Node?>(root) { n, san -> n?.kids?.get(san) }

    /** Next moves after [path], most played first. */
    fun children(path: List<String>): List<Pair<String, Node>> =
        node(path)?.kids?.entries?.sortedWith(compareByDescending<Map.Entry<String, Node>> { it.value.wdl.total }.thenBy { it.key })
            ?.map { it.key to it.value }.orEmpty()

    /** Adds one game from its PGN; false (and nothing added) for a variant, FEN-start or unreplayable game. */
    fun addPgn(gameId: Long, endTime: Long, outcome: Outcome, pgn: String): Boolean {
        val parsed = PgnParser.parse(pgn)
        if ("FEN" in parsed.headers || "SetUp" in parsed.headers) return false
        val sans = try {
            replay(START_FEN, parsed.sanMoves.take(maxPlies)).map { it.san }
        } catch (_: IllegalArgumentException) { return false }
        add(gameId, endTime, outcome, sans)
        return true
    }
}

/** "1. e4 c5 2. Nf3", or "" for no moves. */
fun moveText(sans: List<String>): String =
    sans.mapIndexed { i, s -> if (i % 2 == 0) "${i / 2 + 1}. $s" else s }.joinToString(" ")

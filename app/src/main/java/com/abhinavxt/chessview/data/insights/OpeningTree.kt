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
        // Parallel primitive arrays (endTime, id), at most idCap used: no boxing per game.
        internal var times = LongArray(2); internal var ids = LongArray(2); internal var size = 0
        /** Newest first. */
        val gameIds: List<Long> get() = (0 until size).sortedByDescending { times[it] }.map { ids[it] }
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
        if (n.size < idCap) {
            if (n.size == n.ids.size) { n.ids = n.ids.copyOf(n.size * 2); n.times = n.times.copyOf(n.size * 2) }
            n.ids[n.size] = id; n.times[n.size] = t; n.size++
        } else {
            var m = 0
            for (i in 1 until n.size) if (n.times[i] < n.times[m]) m = i
            if (t >= n.times[m]) { n.ids[m] = id; n.times[m] = t } // else the new game is the oldest: drop it
        }
    }

    /** Null when no game reached [path]. */
    fun node(path: List<String>): Node? = path.fold<String, Node?>(root) { n, san -> n?.kids?.get(san) }

    /** The longest leading part of [path] that exists in the tree. */
    fun existingPrefix(path: List<String>): List<String> {
        var n = root
        for ((i, san) in path.withIndex()) n = n.kids[san] ?: return path.take(i)
        return path
    }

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

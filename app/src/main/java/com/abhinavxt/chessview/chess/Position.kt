package com.abhinavxt.chessview.chess

import kotlin.math.abs

/** Internal move: squares are row*8+col with row 0 = rank 8, matching ChessBoard (index 0 = a8). */
internal data class Move(val from: Int, val to: Int, val promo: Char? = null) {
    val uci get() = sqName(from) + sqName(to) + (promo?.lowercaseChar() ?: "")
}

internal fun sqName(s: Int) = "${'a' + s % 8}${8 - s / 8}"
internal fun sqIndex(name: String) = (8 - (name[1] - '0')) * 8 + (name[0] - 'a')

private val KNIGHT = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
private val KING = listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)
private val DIAG = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
private val ORTHO = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
private val SLIDERS = listOf(DIAG, ORTHO)

/** Immutable chess position (standard chess only; no Chess960). */
class Position private constructor(
    private val b: CharArray, // ' ' = empty, uppercase = White
    val whiteToMove: Boolean,
    private val castling: String, // subset of "KQkq", or ""
    private val ep: Int, // en passant target square or -1
    private val half: Int,
    private val full: Int,
) {
    companion object {
        val START: Position by lazy { fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1") }

        fun fromFen(fen: String): Position {
            val f = fen.trim().split(Regex("\\s+"))
            require(f.size >= 2) { "Bad FEN: $fen" }
            val b = CharArray(64) { ' ' }
            val rows = f[0].split('/')
            require(rows.size == 8) { "Bad FEN placement: $fen" }
            rows.forEachIndexed { r, row ->
                var c = 0
                for (ch in row) {
                    if (ch in '1'..'8') c += ch - '0' else {
                        require(ch in "pnbrqkPNBRQK" && c < 8) { "Bad FEN placement: $fen" }
                        b[r * 8 + c++] = ch
                    }
                }
                require(c == 8) { "Bad FEN placement: $fen" }
            }
            require(b.indices.none { (it < 8 || it >= 56) && b[it].uppercaseChar() == 'P' }) { "Bad FEN: pawn on back rank: $fen" }
            require(b.count { it == 'K' } == 1 && b.count { it == 'k' } == 1) { "Bad FEN: need one king per side: $fen" }
            require(f[1] == "w" || f[1] == "b") { "Bad FEN side: $fen" }
            val ep = f.getOrNull(3)?.takeIf { it != "-" }
                ?.let { require(Regex("[a-h][36]").matches(it)) { "Bad FEN ep: $fen" }; sqIndex(it) } ?: -1
            return Position(
                b, f[1] == "w", f.getOrNull(2)?.filter { it in "KQkq" } ?: "", ep,
                f.getOrNull(4)?.toIntOrNull() ?: 0, f.getOrNull(5)?.toIntOrNull() ?: 1,
            )
        }
    }

    /** FEN with the en-passant square after every double pawn step (Stockfish/Lichess style, even if no capture exists); all stored FENs come from here, so string compares are safe. */
    val fen: String
        get() {
            val sb = StringBuilder()
            for (r in 0..7) {
                var empty = 0
                for (c in 0..7) {
                    val p = b[r * 8 + c]
                    if (p == ' ') empty++ else { if (empty > 0) sb.append(empty); empty = 0; sb.append(p) }
                }
                if (empty > 0) sb.append(empty)
                if (r < 7) sb.append('/')
            }
            return "$sb ${if (whiteToMove) 'w' else 'b'} ${castling.ifEmpty { "-" }} ${if (ep < 0) "-" else sqName(ep)} $half $full"
        }

    private fun isWhite(p: Char) = p.isUpperCase()

    /** Piece of the given colour at (r, c), or ' ' if off-board, empty or the other colour. */
    private fun colourAt(r: Int, c: Int, white: Boolean): Char {
        if (r !in 0..7 || c !in 0..7) return ' '
        val p = b[r * 8 + c]
        return if (p != ' ' && isWhite(p) == white) p.uppercaseChar() else ' '
    }

    private fun attacked(sq: Int, byWhite: Boolean): Boolean {
        val r = sq / 8; val c = sq % 8
        val pawnDr = if (byWhite) 1 else -1 // an attacking white pawn sits one row below (higher row index)
        if (colourAt(r + pawnDr, c - 1, byWhite) == 'P' || colourAt(r + pawnDr, c + 1, byWhite) == 'P') return true
        for ((dr, dc) in KNIGHT) if (colourAt(r + dr, c + dc, byWhite) == 'N') return true
        for ((dr, dc) in KING) if (colourAt(r + dr, c + dc, byWhite) == 'K') return true
        for (dirs in SLIDERS) for ((dr, dc) in dirs) {
            val kinds = if (dirs === DIAG) "BQ" else "RQ"
            var rr = r + dr; var cc = c + dc
            while (rr in 0..7 && cc in 0..7) {
                val p = b[rr * 8 + cc]
                if (p != ' ') { if (isWhite(p) == byWhite && p.uppercaseChar() in kinds) return true; break }
                rr += dr; cc += dc
            }
        }
        return false
    }

    /** FEN letter of the piece on [sq] (e.g. "e4"), or null when empty. */
    fun pieceAt(sq: String): Char? = b[sqIndex(sq)].takeIf { it != ' ' }

    /** Squares of [byWhite]'s pieces that attack [sq]; same geometry as [attacked], so pins are ignored. */
    fun attackersOf(sq: String, byWhite: Boolean): List<String> {
        val s = sqIndex(sq); val r = s / 8; val c = s % 8
        val out = ArrayList<String>()
        fun at(rr: Int, cc: Int, kind: Char) { if (colourAt(rr, cc, byWhite) == kind) out.add(sqName(rr * 8 + cc)) }
        val pawnDr = if (byWhite) 1 else -1
        at(r + pawnDr, c - 1, 'P'); at(r + pawnDr, c + 1, 'P')
        for ((dr, dc) in KNIGHT) at(r + dr, c + dc, 'N')
        for ((dr, dc) in KING) at(r + dr, c + dc, 'K')
        for (dirs in SLIDERS) for ((dr, dc) in dirs) {
            val kinds = if (dirs === DIAG) "BQ" else "RQ"
            var rr = r + dr; var cc = c + dc
            while (rr in 0..7 && cc in 0..7) {
                val p = b[rr * 8 + cc]
                if (p != ' ') { if (isWhite(p) == byWhite && p.uppercaseChar() in kinds) out.add(sqName(rr * 8 + cc)); break }
                rr += dr; cc += dc
            }
        }
        return out
    }

    private fun kingSq(white: Boolean) = b.indexOf(if (white) 'K' else 'k')

    fun isCheck(): Boolean = kingSq(whiteToMove).let { it >= 0 && attacked(it, !whiteToMove) }

    private fun pseudoMoves(): List<Move> {
        val out = ArrayList<Move>()
        for (s in 0..63) {
            val p = b[s]
            if (p == ' ' || isWhite(p) != whiteToMove) continue
            val r = s / 8; val c = s % 8
            when (p.uppercaseChar()) {
                'P' -> {
                    val dr = if (whiteToMove) -1 else 1
                    val startRow = if (whiteToMove) 6 else 1
                    val lastRow = if (whiteToMove) 0 else 7
                    fun add(to: Int) {
                        if (to / 8 == lastRow) "QRBN".forEach { out.add(Move(s, to, it)) } else out.add(Move(s, to))
                    }
                    val one = (r + dr) * 8 + c // pawns never stand on the last row, so this is on the board
                    if (b[one] == ' ') {
                        add(one)
                        val two = (r + 2 * dr) * 8 + c
                        if (r == startRow && b[two] == ' ') out.add(Move(s, two))
                    }
                    for (dc in intArrayOf(-1, 1)) {
                        if (c + dc !in 0..7) continue
                        val t = (r + dr) * 8 + c + dc
                        if ((b[t] != ' ' && isWhite(b[t]) != whiteToMove) || t == ep) add(t)
                    }
                }
                'N', 'K' -> {
                    for ((dr, dc) in if (p.uppercaseChar() == 'N') KNIGHT else KING) {
                        if (r + dr !in 0..7 || c + dc !in 0..7) continue
                        val t = (r + dr) * 8 + c + dc
                        if (b[t] == ' ' || isWhite(b[t]) != whiteToMove) out.add(Move(s, t))
                    }
                    if (p.uppercaseChar() == 'K') castleMoves(s, out)
                }
                else -> {
                    val dirs = when (p.uppercaseChar()) { 'B' -> DIAG; 'R' -> ORTHO; else -> DIAG + ORTHO }
                    for ((dr, dc) in dirs) {
                        var rr = r + dr; var cc = c + dc
                        while (rr in 0..7 && cc in 0..7) {
                            val t = rr * 8 + cc
                            if (b[t] == ' ') out.add(Move(s, t)) else { if (isWhite(b[t]) != whiteToMove) out.add(Move(s, t)); break }
                            rr += dr; cc += dc
                        }
                    }
                }
            }
        }
        return out
    }

    private fun castleMoves(k: Int, out: MutableList<Move>) {
        val home = if (whiteToMove) 60 else 4
        if (k != home || isCheck()) return
        val rook = if (whiteToMove) 'R' else 'r'
        val (ks, qs) = if (whiteToMove) 'K' to 'Q' else 'k' to 'q'
        // f/d must not be attacked here; the destination square is covered by the legality filter.
        if (ks in castling && b[home + 3] == rook && b[home + 1] == ' ' && b[home + 2] == ' ' && !attacked(home + 1, !whiteToMove)) out.add(Move(k, home + 2))
        if (qs in castling && b[home - 4] == rook && b[home - 1] == ' ' && b[home - 2] == ' ' && b[home - 3] == ' ' && !attacked(home - 1, !whiteToMove)) out.add(Move(k, home - 2))
    }

    internal fun apply(m: Move): Position {
        val nb = b.copyOf()
        val p = nb[m.from]
        val isPawn = p.uppercaseChar() == 'P'
        val capture = nb[m.to] != ' ' || (isPawn && m.to == ep)
        if (isPawn && m.to == ep) nb[m.from / 8 * 8 + m.to % 8] = ' '
        if (p.uppercaseChar() == 'K' && abs(m.to - m.from) == 2) {
            val rf = if (m.to > m.from) m.from + 3 else m.from - 4
            val rt = if (m.to > m.from) m.from + 1 else m.from - 1
            nb[rt] = nb[rf]; nb[rf] = ' '
        }
        nb[m.to] = m.promo?.let { if (whiteToMove) it.uppercaseChar() else it.lowercaseChar() } ?: p
        nb[m.from] = ' '
        var cr = castling
        for (s in intArrayOf(m.from, m.to)) cr = when (s) {
            60 -> cr.replace("K", "").replace("Q", "")
            4 -> cr.replace("k", "").replace("q", "")
            63 -> cr.replace("K", "")
            56 -> cr.replace("Q", "")
            7 -> cr.replace("k", "")
            0 -> cr.replace("q", "")
            else -> cr
        }
        val newEp = if (isPawn && abs(m.to - m.from) == 16) (m.from + m.to) / 2 else -1
        return Position(nb, !whiteToMove, cr, newEp, if (capture || isPawn) 0 else half + 1, if (whiteToMove) full else full + 1)
    }

    internal fun legalMoveObjs(): List<Move> = pseudoMoves().filter { m ->
        val n = apply(m)
        !n.attacked(n.kingSq(whiteToMove), !whiteToMove)
    }

    fun legalMoves(): List<String> = legalMoveObjs().map { it.uci }

    /** Throws IllegalArgumentException if [uci] is not legal here. */
    fun play(uci: String): Position {
        val m = legalMoveObjs().firstOrNull { it.uci == uci } ?: throw IllegalArgumentException("Illegal move $uci in $fen")
        return apply(m)
    }

    /** SAN without check/mate suffix. */
    private fun baseSan(m: Move, legal: List<Move>): String {
        val p = b[m.from].uppercaseChar()
        if (p == 'K' && abs(m.to - m.from) == 2) return if (m.to > m.from) "O-O" else "O-O-O"
        val capture = b[m.to] != ' ' || (p == 'P' && m.to == ep)
        val sb = StringBuilder()
        if (p == 'P') {
            if (capture) sb.append('a' + m.from % 8)
        } else {
            sb.append(p)
            val others = legal.filter { it != m && it.to == m.to && b[it.from] == b[m.from] }
            if (others.isNotEmpty()) {
                if (others.none { it.from % 8 == m.from % 8 }) sb.append('a' + m.from % 8)
                else if (others.none { it.from / 8 == m.from / 8 }) sb.append(8 - m.from / 8)
                else sb.append(sqName(m.from))
            }
        }
        if (capture) sb.append('x')
        sb.append(sqName(m.to))
        m.promo?.let { sb.append('=').append(it.uppercaseChar()) }
        return sb.toString()
    }

    internal fun sanOf(m: Move, legal: List<Move>): String {
        val n = apply(m)
        val suffix = if (!n.isCheck()) "" else if (n.legalMoveObjs().isEmpty()) "#" else "+"
        return baseSan(m, legal) + suffix
    }

    fun uciToSan(uci: String): String {
        val legal = legalMoveObjs()
        val m = legal.firstOrNull { it.uci == uci } ?: throw IllegalArgumentException("Illegal move $uci in $fen")
        return sanOf(m, legal)
    }

    /** Tolerant of check/mate suffixes, annotations (!?) and "0-0". Throws if illegal or ambiguous. */
    internal fun parseSan(san: String, legal: List<Move>): Move {
        val want = san.trim().replace('0', 'O').trimEnd('+', '#', '!', '?')
        // Only moves landing on a square named in the SAN (or castling) can match; skip SAN building for the rest.
        val hits = legal.filter { (want.startsWith("O") || want.contains(sqName(it.to))) && baseSan(it, legal) == want }
        require(hits.size == 1) { "${if (hits.isEmpty()) "Illegal" else "Ambiguous"} SAN '$san' in $fen" }
        return hits[0]
    }

    fun sanToUci(san: String): String = parseSan(san, legalMoveObjs()).uci
}

package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.chess.START_FEN
import com.abhinavxt.chessview.chess.replay
import com.abhinavxt.chessview.data.insights.PgnParser
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Regenerates app/src/main/assets/openings.tsv (columns epd, eco, name) with the app's own chess code, so EPDs match
 * Position.fen exactly (including its en-passant convention). Not a real test: it does nothing unless OPENINGS_SRC is set.
 *
 *   mkdir /tmp/ob && cd /tmp/ob && for f in a b c d e; do curl -sfLO https://raw.githubusercontent.com/lichess-org/chess-openings/master/$f.tsv; done
 *   OPENINGS_SRC=/tmp/ob ./gradlew :app:testDebugUnitTest --tests '*OpeningsGenerator'
 *
 * Source data: lichess-org/chess-openings (CC0). Every prefix position of a line is emitted too (empty eco/name when unnamed) so a chain of book moves stays unbroken;
 * a named row always wins over an unnamed prefix, and among named duplicates the first row is kept.
 */
class OpeningsGenerator {
    @Test fun generate() {
        val src = System.getenv("OPENINGS_SRC")
        assumeTrue(src != null)
        val rows = LinkedHashMap<String, String>()
        val out = StringBuilder("epd\teco\tname\n")
        for (f in "abcde") File(src, "$f.tsv").readLines().drop(1).filter { it.isNotBlank() }.forEach { line ->
            val (eco, name, pgn) = line.split('\t')
            val plies = replay(START_FEN, PgnParser.parse(pgn).sanMoves)
            plies.forEachIndexed { i, p ->
                val epd = p.fenAfter.split(' ').take(4).joinToString(" ")
                val named = i == plies.lastIndex
                if (named && rows[epd].let { it == null || it == "\t" }) rows[epd] = "$eco\t$name"
                else if (!named) rows.putIfAbsent(epd, "\t")
            }
        }
        rows.forEach { (epd, v) -> out.append("$epd\t$v\n") }
        File(System.getProperty("user.dir"), "src/main/assets/openings.tsv").writeText(out.toString())
    }
}

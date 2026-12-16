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
 * Source data: lichess-org/chess-openings (CC0). Transposed duplicates keep the first row.
 */
class OpeningsGenerator {
    @Test fun generate() {
        val src = System.getenv("OPENINGS_SRC")
        assumeTrue(src != null)
        val seen = HashSet<String>()
        val out = StringBuilder("epd\teco\tname\n")
        for (f in "abcde") File(src, "$f.tsv").readLines().drop(1).filter { it.isNotBlank() }.forEach { line ->
            val (eco, name, pgn) = line.split('\t')
            val fen = replay(START_FEN, PgnParser.parse(pgn).sanMoves).last().fenAfter
            val epd = fen.split(' ').take(4).joinToString(" ")
            if (seen.add(epd)) out.append("$epd\t$eco\t$name\n")
        }
        File(System.getProperty("user.dir"), "src/main/assets/openings.tsv").writeText(out.toString())
    }
}

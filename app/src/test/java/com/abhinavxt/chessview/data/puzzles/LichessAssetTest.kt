package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.chess.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the bundled puzzle set and, by replaying every line, the rules in chess/Position. */
class LichessAssetTest {
    private val lines = File("src/main/assets/lichess_puzzles.csv").readLines()

    @Test fun headerAndCount() {
        assertTrue(lines[0].startsWith("#lichess-puzzles "))
        assertEquals("id,fen,moves,rating,themes", lines[1])
        val rows = lines.drop(2)
        assertEquals(lines[0].substringAfterLast(' ').toInt(), rows.size)
        assertEquals(50_000, rows.size)
    }

    @Test fun everyLineReplaysLegally() {
        for (row in lines.drop(2)) {
            val c = row.split(',')
            assertEquals(row, 5, c.size)
            assertTrue(row, c[3].toInt() in 400..3000)
            var p = Position.fromFen(c[1])
            for (m in c[2].split(' ')) p = try { p.play(m) } catch (e: Exception) { throw AssertionError("$row: $m", e) }
        }
    }
}

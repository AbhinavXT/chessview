package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Streams the bundled puzzle CSV into Room in batches. INSERT OR IGNORE makes it idempotent: a re-run or an
 * interrupted run just skips what is already there (each batch is its own transaction, so no partial batches).
 */
class LichessImporter(
    private val dao: LichessPuzzleDao,
    private val open: () -> InputStream,
    private val batchSize: Int = 1000,
) {
    /** Returns the number of puzzles in the set. [onProgress] gets (read, total) after each batch. */
    suspend fun import(onProgress: (Int, Int) -> Unit = { _, _ -> }): Int = withContext(Dispatchers.IO) {
        open().bufferedReader().use { r ->
            val header = r.readLine().orEmpty()
            val total = header.trim().split(' ').lastOrNull()?.toIntOrNull() ?: 0
            if (total > 0 && dao.count() >= total) return@use total
            r.readLine() // column line
            val batch = ArrayList<LichessPuzzleEntity>(batchSize)
            var read = 0
            while (true) {
                val line = r.readLine()
                if (line == null || line.isBlank()) {
                    if (line == null) break else continue
                }
                parse(line)?.let { batch += it }
                if (batch.size >= batchSize) {
                    dao.insertNew(batch.toList()); read += batch.size; batch.clear(); onProgress(read, total)
                }
            }
            if (batch.isNotEmpty()) { dao.insertNew(batch.toList()); read += batch.size; onProgress(read, total) }
            if (total > 0) total else read
        }
    }

    internal fun parse(line: String): LichessPuzzleEntity? {
        val f = line.split(',')
        if (f.size < 5) return null
        val rating = f[3].toIntOrNull() ?: return null
        return LichessPuzzleEntity(f[0], f[1], f[2], rating, " ${f[4].trim()} ")
    }
}

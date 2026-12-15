package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Streams the bundled puzzle CSV into Room in batches. INSERT OR IGNORE makes it idempotent: a re-run or an
 * interrupted run just skips what is already there (each batch is its own transaction, so no partial batches).
 * The asset's header line is its version: the import is skipped only when [storedVersion] equals it, and the header
 * is saved via [saveVersion] after a complete run, so an interrupted run resumes and a refreshed asset adds new rows.
 */
class LichessImporter(
    private val dao: LichessPuzzleDao,
    private val open: () -> InputStream,
    private val storedVersion: () -> String?,
    private val saveVersion: (String) -> Unit,
    private val batchSize: Int = 1000,
) {
    /** Lines skipped as malformed (not exactly 5 fields or a non-numeric rating) in the last [import]. */
    var skipped = 0
        private set

    /**
     * Returns the number of puzzles in the set. [onProgress] gets (read, total) after each batch.
     * Runs on Dispatchers.IO and calls [onProgress] there, so callers must publish via a StateFlow, not touch UI.
     * Throws [IllegalStateException] if the asset does not start with a '#' header line.
     */
    suspend fun import(onProgress: (Int, Int) -> Unit = { _, _ -> }): Int = withContext(Dispatchers.IO) {
        open().bufferedReader().use { r ->
            skipped = 0
            val header = r.readLine().orEmpty().trim()
            check(header.startsWith("#")) { "Puzzle asset must start with a '#' header line" }
            val total = header.split(' ').lastOrNull()?.toIntOrNull() ?: 0
            if (storedVersion() == header) return@use total
            r.readLine() // column line
            val batch = ArrayList<LichessPuzzleEntity>(batchSize)
            var read = 0
            while (true) {
                val line = r.readLine()
                if (line == null || line.isBlank()) {
                    if (line == null) break else continue
                }
                parse(line)?.let { batch += it } ?: skipped++
                if (batch.size >= batchSize) {
                    dao.insertNew(batch.toList()); read += batch.size; batch.clear(); onProgress(read, total)
                }
            }
            if (batch.isNotEmpty()) { dao.insertNew(batch.toList()); read += batch.size; onProgress(read, total) }
            saveVersion(header)
            if (total > 0) total else read
        }
    }

    internal fun parse(line: String): LichessPuzzleEntity? {
        val f = line.split(',')
        if (f.size != 5) return null
        val rating = f[3].toIntOrNull() ?: return null
        return LichessPuzzleEntity(f[0], f[1], f[2], rating, " ${f[4].trim()} ")
    }
}

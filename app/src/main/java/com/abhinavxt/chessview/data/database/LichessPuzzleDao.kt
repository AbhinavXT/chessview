package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ThemeRow(val themes: String, val attempts: Int, val failures: Int)

@Dao
interface LichessPuzzleDao {
    /** IGNORE keeps progress on existing ids and makes re-imports idempotent. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(p: List<LichessPuzzleEntity>)

    @Query("SELECT COUNT(*) FROM lichess_puzzles")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM lichess_puzzles WHERE attempts = 0 AND themes LIKE '% ' || :theme || ' %'")
    suspend fun countUnattempted(theme: String): Int

    @Query("SELECT * FROM lichess_puzzles WHERE failures > 0 AND dueAt <= :now ORDER BY box, dueAt LIMIT :limit")
    suspend fun dueReviews(now: Long, limit: Int): List<LichessPuzzleEntity>

    @Query("SELECT COUNT(*) FROM lichess_puzzles WHERE failures > 0 AND dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT * FROM lichess_puzzles WHERE failures > 0 AND dueAt <= :now AND themes LIKE '% ' || :theme || ' %' ORDER BY box, dueAt LIMIT :limit")
    suspend fun dueReviewsIn(theme: String, now: Long, limit: Int): List<LichessPuzzleEntity>

    @Query(
        "SELECT * FROM lichess_puzzles WHERE attempts = 0 AND themes LIKE '% ' || :theme || ' %' " +
            "AND rating BETWEEN :lo AND :hi AND id NOT IN (:exclude) ORDER BY RANDOM() LIMIT 1",
    )
    suspend fun pickNew(theme: String, lo: Int, hi: Int, exclude: List<String>): LichessPuzzleEntity?

    /** A fresh Woodpecker set: [n] untried puzzles rated in [lo, hi], random order. */
    @Query("SELECT * FROM lichess_puzzles WHERE attempts = 0 AND rating BETWEEN :lo AND :hi ORDER BY RANDOM() LIMIT :n")
    suspend fun pickSet(lo: Int, hi: Int, n: Int): List<LichessPuzzleEntity>

    @Query("SELECT themes, attempts, failures FROM lichess_puzzles WHERE attempts > 0")
    fun observeAttempted(): Flow<List<ThemeRow>>

    @Query("SELECT * FROM lichess_puzzles WHERE id = :id")
    suspend fun byId(id: String): LichessPuzzleEntity?

    @Query(
        "UPDATE lichess_puzzles SET attempts = attempts + 1, failures = failures + :failed, lastResult = :result, " +
            "lastAttemptAt = :now, box = :box, dueAt = :dueAt WHERE id = :id",
    )
    suspend fun recordResult(id: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long)
}

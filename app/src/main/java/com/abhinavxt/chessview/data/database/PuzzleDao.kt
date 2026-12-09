package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PuzzleStats(val total: Int, val due: Int, val solved: Int, val failed: Int)

@Dao
interface PuzzleDao {
    @Query("SELECT * FROM puzzles WHERE dueAt <= :now ORDER BY box, dueAt LIMIT :limit")
    suspend fun due(now: Long, limit: Int): List<PuzzleEntity>

    @Query("SELECT * FROM puzzles WHERE gameId = :gameId")
    suspend fun forGame(gameId: Long): List<PuzzleEntity>

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(dueAt <= :now), 0) AS due, " +
            "COALESCE(SUM(lastResult = 'SOLVED'), 0) AS solved, COALESCE(SUM(lastResult = 'FAILED'), 0) AS failed FROM puzzles",
    )
    fun observeStats(now: Long): Flow<PuzzleStats>

    @Query(
        "UPDATE puzzles SET attempts = attempts + 1, failures = failures + :failed, lastResult = :result, " +
            "lastAttemptAt = :now, box = :box, dueAt = :dueAt WHERE gameId = :gameId AND ply = :ply",
    )
    suspend fun recordResult(gameId: Long, ply: Int, failed: Int, result: String, now: Long, box: Int, dueAt: Long)

    // Never REPLACE/@Upsert: they would overwrite the progress columns.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(puzzles: List<PuzzleEntity>)

    @Query(
        "UPDATE puzzles SET fen = :fen, played = :played, classification = :classification, winDrop = :winDrop, " +
            "solution = :solution, accepted = :accepted, pv = :pv WHERE gameId = :gameId AND ply = :ply",
    )
    suspend fun updateContent(
        gameId: Long, ply: Int, fen: String, played: String, classification: String,
        winDrop: Double, solution: String, accepted: String, pv: String,
    )

    @Query("DELETE FROM puzzles WHERE gameId = :gameId AND attempts = 0 AND ply NOT IN (:keep)")
    suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>)

    @Transaction
    suspend fun replaceForGame(gameId: Long, fresh: List<PuzzleEntity>) {
        require(fresh.all { it.gameId == gameId })
        insertNew(fresh)
        fresh.forEach { updateContent(gameId, it.ply, it.fen, it.played, it.classification, it.winDrop, it.solution, it.accepted, it.pv) }
        deleteStaleUnattempted(gameId, fresh.map { it.ply })
    }
}

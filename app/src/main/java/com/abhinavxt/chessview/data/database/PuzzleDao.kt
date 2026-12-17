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
    // Puzzles of a player: the mover is the side to move in the FEN, matched to that game's white/black name.
    @Query(
        "SELECT p.* FROM puzzles p JOIN games g ON g.id = p.gameId WHERE p.dueAt <= :now AND (" +
            "(substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :username COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :username COLLATE NOCASE)) " +
            "ORDER BY p.box, p.dueAt LIMIT :limit",
    )
    suspend fun due(now: Long, limit: Int, username: String): List<PuzzleEntity>

    // Puzzles already tried and due again: the review queue (never-tried ones are not reviews).
    @Query(
        "SELECT p.* FROM puzzles p JOIN games g ON g.id = p.gameId WHERE p.attempts > 0 AND p.dueAt <= :now AND (" +
            "(substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :username COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :username COLLATE NOCASE)) " +
            "ORDER BY p.box, p.dueAt LIMIT :limit",
    )
    suspend fun dueReviews(now: Long, limit: Int, username: String): List<PuzzleEntity>

    @Query(
        "SELECT COUNT(*) FROM puzzles p JOIN games g ON g.id = p.gameId WHERE p.attempts > 0 AND p.dueAt <= :now AND (" +
            "(substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :username COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :username COLLATE NOCASE))",
    )
    fun observeDueReviewCount(now: Long, username: String): Flow<Int>

    // Every puzzle of a player (same side-to-move join as [due]), for the grouped views.
    @Query(
        "SELECT p.* FROM puzzles p JOIN games g ON g.id = p.gameId WHERE (" +
            "(substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :username COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :username COLLATE NOCASE))",
    )
    suspend fun mine(username: String): List<PuzzleEntity>

    @Query("SELECT * FROM puzzles WHERE gameId = :gameId")
    suspend fun forGame(gameId: Long): List<PuzzleEntity>

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(p.dueAt <= :now), 0) AS due, " +
            "COALESCE(SUM(p.lastResult = 'SOLVED'), 0) AS solved, COALESCE(SUM(p.lastResult = 'FAILED'), 0) AS failed " +
            "FROM puzzles p JOIN games g ON g.id = p.gameId WHERE " +
            "(substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :username COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :username COLLATE NOCASE)",
    )
    fun observeStats(now: Long, username: String): Flow<PuzzleStats>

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
            "solution = :solution, accepted = :accepted, pv = :pv, " +
            "kind = :kind, phase = :phase, cause = :cause WHERE gameId = :gameId AND ply = :ply",
    )
    suspend fun updateContent(
        gameId: Long, ply: Int, fen: String, played: String, classification: String,
        winDrop: Double, solution: String, accepted: String, pv: String, kind: String?, phase: String?, cause: String?,
    )

    @Query("UPDATE puzzles SET myReason = :reason WHERE gameId = :gameId AND ply = :ply")
    suspend fun setReason(gameId: Long, ply: Int, reason: String?)

    @Query("DELETE FROM puzzles WHERE gameId = :gameId AND attempts = 0 AND myReason IS NULL AND ply NOT IN (:keep)")
    suspend fun deleteStaleUnattempted(gameId: Long, keep: List<Int>)

    @Transaction
    suspend fun replaceForGame(gameId: Long, fresh: List<PuzzleEntity>) {
        require(fresh.all { it.gameId == gameId })
        insertNew(fresh)
        fresh.forEach { updateContent(gameId, it.ply, it.fen, it.played, it.classification, it.winDrop, it.solution, it.accepted, it.pv, it.kind, it.phase, it.cause) }
        deleteStaleUnattempted(gameId, fresh.map { it.ply })
    }
}

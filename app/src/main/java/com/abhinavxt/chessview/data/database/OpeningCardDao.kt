package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OpeningCardDao {
    @Query("SELECT * FROM opening_cards WHERE username = :username AND dueAt <= :now ORDER BY box, dueAt LIMIT :limit")
    suspend fun due(now: Long, username: String, limit: Int): List<OpeningCardEntity>

    @Query("SELECT COUNT(*) FROM opening_cards WHERE username = :username AND dueAt <= :now")
    fun observeDueCount(now: Long, username: String): Flow<Int>

    @Query(
        "UPDATE opening_cards SET attempts = attempts + 1, failures = failures + :failed, lastResult = :result, " +
            "lastAttemptAt = :now, box = :box, dueAt = :dueAt WHERE username = :username AND fen = :fen",
    )
    suspend fun recordResult(username: String, fen: String, failed: Int, result: String, now: Long, box: Int, dueAt: Long)

    // Never REPLACE/@Upsert: they would overwrite the progress columns.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(cards: List<OpeningCardEntity>)

    @Query(
        "UPDATE opening_cards SET path = :path, played = :played, accepted = :accepted, classification = :classification, " +
            "gameId = :gameId, ply = :ply WHERE username = :username AND fen = :fen " +
            "AND COALESCE((SELECT endTime FROM games WHERE id = opening_cards.gameId), 0) <= :endTime", // newest game wins
    )
    suspend fun updateContent(username: String, fen: String, path: String, played: String, accepted: String, classification: String, gameId: Long, ply: Int, endTime: Long)
}

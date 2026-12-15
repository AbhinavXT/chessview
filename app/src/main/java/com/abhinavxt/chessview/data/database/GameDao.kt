package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query(
        "SELECT * FROM games WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE " +
            "ORDER BY endTime DESC",
    )
    fun observeGames(username: String): Flow<List<GameEntity>>
    @Query(
        "SELECT * FROM games WHERE rules = 'chess' AND (whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE) " +
            "AND id NOT IN (SELECT gameId FROM game_analysis WHERE completedAt IS NOT NULL) ORDER BY endTime DESC LIMIT :limit",
    )
    suspend fun unanalysed(username: String, limit: Int): List<GameEntity>
    @Query("SELECT COUNT(*) FROM games") fun observeCount(): Flow<Int>
    @Query("SELECT * FROM archives") suspend fun archives(): List<ArchiveEntity>
    // Must stay IGNORE (or @Upsert): REPLACE deletes the game row and CASCADE would wipe its analysis.
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertGames(games: List<GameEntity>): List<Long> // -1 = already there
    @Upsert suspend fun upsertArchive(archive: ArchiveEntity)

    /** Games and ETag in one transaction: the ETag is only saved if its games are. */
    @Transaction suspend fun saveMonth(archive: ArchiveEntity, games: List<GameEntity>): Int =
        insertGames(games).count { it != -1L }.also { upsertArchive(archive) }
}

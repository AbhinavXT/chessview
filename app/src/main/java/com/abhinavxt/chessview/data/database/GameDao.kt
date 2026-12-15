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
    /**
     * Light rows for lists, insights and openings: [GameEntity.pgn] holds only the header block (up to the blank line),
     * never the moves, so thousands of games fit in memory. Use [pgn] for the full text of one game.
     */
    @Query(
        "SELECT id, url, substr(pgn, 1, COALESCE(NULLIF(instr(pgn, char(10) || char(10)), 0), 3000)) AS pgn, endTime, timeClass, " +
            "timeControl, rules, rated, initialFen, finalFen, whiteUsername, whiteRating, whiteResult, blackUsername, blackRating, " +
            "blackResult, whiteAccuracy, blackAccuracy, archiveUrl, importedAt FROM games " +
            "WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE ORDER BY endTime DESC",
    )
    fun observeGames(username: String): Flow<List<GameEntity>>
    @Query("SELECT pgn FROM games WHERE id = :id") suspend fun pgn(id: Long): String?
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

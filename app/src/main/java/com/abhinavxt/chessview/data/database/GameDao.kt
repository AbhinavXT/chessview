package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// SQL for one PGN tag line, e.g. [ECO "B01"] plus a newline, or '' when the tag is absent.
private const val ECO_LINE =
    "CASE WHEN instr(pgn, '[ECO \"') > 0 THEN substr(pgn, instr(pgn, '[ECO \"'), instr(substr(pgn, instr(pgn, '[ECO \"')), '\"]') + 1) || char(10) ELSE '' END"
private const val ECO_URL_LINE =
    "CASE WHEN instr(pgn, '[ECOUrl \"') > 0 THEN substr(pgn, instr(pgn, '[ECOUrl \"'), instr(substr(pgn, instr(pgn, '[ECOUrl \"')), '\"]') + 1) || char(10) ELSE '' END"
private const val TERMINATION_LINE =
    "CASE WHEN instr(pgn, '[Termination \"') > 0 THEN substr(pgn, instr(pgn, '[Termination \"'), instr(substr(pgn, instr(pgn, '[Termination \"')), '\"]') + 1) || char(10) ELSE '' END"

/** A game as the opening explorer reads it; [result] is the chess.com result code of the player. */
data class ExplorerRow(val id: Long, val endTime: Long, val pgn: String, val result: String)

@Dao
interface GameDao {
    /**
     * Light rows for lists, insights and openings: [GameEntity.pgn] holds only the ECO, ECOUrl and Termination tag lines
     * (the only header values the app reads from a list row), never the moves, so 100k games fit in memory. Each tag
     * ends at its closing quote-bracket, so line endings and a missing blank line do not matter. Use [pgn] for the
     * full text of one game.
     */
    @Query(
        "SELECT id, url, $ECO_LINE || $ECO_URL_LINE || $TERMINATION_LINE AS pgn, endTime, timeClass, " +
            "timeControl, rules, rated, initialFen, finalFen, whiteUsername, whiteRating, whiteResult, blackUsername, blackRating, " +
            "blackResult, whiteAccuracy, blackAccuracy, archiveUrl, importedAt FROM games " +
            "WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE ORDER BY endTime DESC",
    )
    fun observeGames(username: String): Flow<List<GameEntity>>
    @Query("SELECT pgn FROM games WHERE id = :id") suspend fun pgn(id: Long): String?

    /** One page of full PGNs (standard chess, the player on the given colour) after [afterId], so callers never hold them all. */
    @Query(
        "SELECT id, endTime, pgn, CASE WHEN :white = 1 THEN whiteResult ELSE blackResult END AS result FROM games " +
            "WHERE rules = 'chess' AND id > :afterId AND ((:white = 1 AND whiteUsername = :username COLLATE NOCASE) " +
            "OR (:white = 0 AND blackUsername = :username COLLATE NOCASE)) ORDER BY id LIMIT :limit",
    )
    suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int): List<ExplorerRow>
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

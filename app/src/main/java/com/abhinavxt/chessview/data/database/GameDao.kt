package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// SQL for one PGN tag line, e.g. [ECO "B01"] plus a newline, or '' when the tag is absent. The line runs to its
// newline (CR dropped), not to the first quote-bracket, because a value may hold an escaped quote or a bracket.
private const val ECO_START = "instr(pgn, '[ECO \"')"
private const val ECO_TAIL = "substr(pgn, $ECO_START)"
private const val ECO_LINE =
    "CASE WHEN $ECO_START > 0 THEN rtrim(substr($ECO_TAIL, 1, CASE WHEN instr($ECO_TAIL, char(10)) > 0 THEN instr($ECO_TAIL, char(10)) - 1 ELSE length($ECO_TAIL) END), char(13)) || char(10) ELSE '' END"
private const val ECO_URL_START = "instr(pgn, '[ECOUrl \"')"
private const val ECO_URL_TAIL = "substr(pgn, $ECO_URL_START)"
private const val ECO_URL_LINE =
    "CASE WHEN $ECO_URL_START > 0 THEN rtrim(substr($ECO_URL_TAIL, 1, CASE WHEN instr($ECO_URL_TAIL, char(10)) > 0 THEN instr($ECO_URL_TAIL, char(10)) - 1 ELSE length($ECO_URL_TAIL) END), char(13)) || char(10) ELSE '' END"
private const val TERMINATION_START = "instr(pgn, '[Termination \"')"
private const val TERMINATION_TAIL = "substr(pgn, $TERMINATION_START)"
private const val TERMINATION_LINE =
    "CASE WHEN $TERMINATION_START > 0 THEN rtrim(substr($TERMINATION_TAIL, 1, CASE WHEN instr($TERMINATION_TAIL, char(10)) > 0 THEN instr($TERMINATION_TAIL, char(10)) - 1 ELSE length($TERMINATION_TAIL) END), char(13)) || char(10) ELSE '' END"

/** A game as the opening explorer reads it; [result] is the chess.com result code of the player. */
data class ExplorerRow(val id: Long, val endTime: Long, val pgn: String, val result: String)

@Dao
interface GameDao {
    /**
     * Light rows for lists, insights and openings: [GameEntity.pgn] holds only the ECO, ECOUrl and Termination tag lines
     * (the only header values the app reads from a list row), never the moves, so 100k games fit in memory. Each tag
     * runs to its line end, so values holding quotes or brackets survive and a missing blank line does not matter. Use [pgn] for the
     * full text of one game.
     */
    @Query(
        "SELECT id, url, $ECO_LINE || $ECO_URL_LINE || $TERMINATION_LINE AS pgn, endTime, timeClass, " +
            "timeControl, rules, rated, initialFen, finalFen, whiteUsername, whiteRating, whiteResult, blackUsername, blackRating, " +
            "blackResult, whiteAccuracy, blackAccuracy, archiveUrl, importedAt FROM games " +
            "WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE ORDER BY endTime DESC",
    )
    fun observeGames(username: String): Flow<List<GameEntity>>
    @Query("SELECT * FROM games WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE ORDER BY endTime DESC LIMIT :n")
    suspend fun recent(username: String, n: Int): List<GameEntity>
    @Query("SELECT pgn FROM games WHERE id = :id") suspend fun pgn(id: Long): String?

    /** One page of full PGNs (standard chess, the player on the given colour) after [afterId], so callers never hold them all. */
    @Query(
        "SELECT id, endTime, pgn, CASE WHEN :white = 1 THEN whiteResult ELSE blackResult END AS result FROM games " +
            "WHERE rules = 'chess' AND id > :afterId AND ((:white = 1 AND whiteUsername = :username COLLATE NOCASE) " +
            "OR (:white = 0 AND blackUsername = :username COLLATE NOCASE)) ORDER BY id LIMIT :limit",
    )
    suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int): List<ExplorerRow>

    /** Games of [username] on one colour strictly between the cursors (endTime, id), oldest first: the lesson repertoire's source. */
    @Query(
        "SELECT id, endTime, pgn, CASE WHEN :white = 1 THEN whiteResult ELSE blackResult END AS result FROM games " +
            "WHERE rules = 'chess' AND (endTime > :afterTime OR (endTime = :afterTime AND id > :afterId)) " +
            "AND (endTime < :beforeTime OR (endTime = :beforeTime AND id < :beforeId)) " +
            "AND ((:white = 1 AND whiteUsername = :username COLLATE NOCASE) OR (:white = 0 AND blackUsername = :username COLLATE NOCASE)) " +
            "ORDER BY endTime, id LIMIT :limit",
    )
    suspend fun gamesBetween(username: String, white: Boolean, afterTime: Long, afterId: Long, beforeTime: Long, beforeId: Long, limit: Int): List<ExplorerRow>
    @Query(
        "SELECT * FROM games WHERE rules = 'chess' AND (whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE) " +
            "AND id NOT IN (SELECT gameId FROM game_analysis WHERE completedAt IS NOT NULL) ORDER BY endTime DESC LIMIT :limit",
    )
    suspend fun unanalysed(username: String, limit: Int): List<GameEntity>
    /** Standard games that ended after [since], were imported at or after [importedFrom] (ms) and have no completed analysis, newest first. */
    @Query(
        "SELECT * FROM games WHERE rules = 'chess' AND endTime > :since AND importedAt >= :importedFrom AND (whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE) " +
            "AND id NOT IN (SELECT gameId FROM game_analysis WHERE completedAt IS NOT NULL) ORDER BY endTime DESC LIMIT :limit",
    )
    suspend fun unanalysedSince(username: String, since: Long, importedFrom: Long, limit: Int): List<GameEntity>
    /** Changes on any insert or delete of the player's games, even when the count stays equal (delete + insert). */
    @Query(
        "SELECT COUNT(*) || ':' || COALESCE(SUM(id), 0) FROM games " +
            "WHERE whiteUsername = :username COLLATE NOCASE OR blackUsername = :username COLLATE NOCASE",
    )
    fun observeSignature(username: String): Flow<String>
    @Query("SELECT * FROM archives") suspend fun archives(): List<ArchiveEntity>
    // Must stay IGNORE (or @Upsert): REPLACE deletes the game row and CASCADE would wipe its analysis.
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertGames(games: List<GameEntity>): List<Long> // -1 = already there
    @Upsert suspend fun upsertArchive(archive: ArchiveEntity)

    /** Games and ETag in one transaction: the ETag is only saved if its games are. */
    @Transaction suspend fun saveMonth(archive: ArchiveEntity, games: List<GameEntity>): Int =
        insertGames(games).count { it != -1L }.also { upsertArchive(archive) }
}

package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerDao {
    @Query("SELECT * FROM players ORDER BY addedAt, username") fun observeAll(): Flow<List<PlayerEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(player: PlayerEntity): Long // -1 = already tracked

    /**
     * Removes [username] and the data only they own, in one transaction. [keep] = every other tracked
     * player including the owner, lowercase; a game with any of them on it, its analysis and their puzzles stay.
     * Does nothing if [username] is not a row in `players` (the owner is implicit, never in the table, so is protected).
     * Only games with [username] on them are deleted, never unrelated games.
     */
    @Transaction suspend fun removePlayer(username: String, keep: List<String>) {
        val u = username.lowercase()
        if (!isTracked(u)) return
        val others = keep.map { it.lowercase() }.filter { it != u }.ifEmpty { listOf("") } // empty IN list is awkward; "" matches no game
        deletePuzzlesOf(u)
        deletePuzzlesOfGamesNotIn(u, others)
        deleteGamesNotIn(u, others)
        deleteArchivesOf(u)
        deleteFocusOf(u)
        deletePlayer(u)
    }

    // Puzzles whose mover (side to move in the FEN) is this player.
    @Query(
        "DELETE FROM puzzles WHERE rowid IN (SELECT p.rowid FROM puzzles p JOIN games g ON g.id = p.gameId " +
            "WHERE (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'w' AND g.whiteUsername = :u COLLATE NOCASE) " +
            "OR (substr(p.fen, instr(p.fen, ' ') + 1, 1) = 'b' AND g.blackUsername = :u COLLATE NOCASE))",
    )
    suspend fun deletePuzzlesOf(u: String)

    // Analysis rows CASCADE from games.
    @Query(
        "DELETE FROM games WHERE (lower(whiteUsername) = :u OR lower(blackUsername) = :u) " +
            "AND lower(whiteUsername) NOT IN (:keep) AND lower(blackUsername) NOT IN (:keep)",
    )
    suspend fun deleteGamesNotIn(u: String, keep: List<String>)

    // Same WHERE as deleteGamesNotIn; must run before it.
    @Query(
        "DELETE FROM puzzles WHERE gameId IN (SELECT id FROM games WHERE (lower(whiteUsername) = :u OR lower(blackUsername) = :u) " +
            "AND lower(whiteUsername) NOT IN (:keep) AND lower(blackUsername) NOT IN (:keep))",
    )
    suspend fun deletePuzzlesOfGamesNotIn(u: String, keep: List<String>)

    @Query("SELECT EXISTS(SELECT 1 FROM players WHERE username = :u)") suspend fun isTracked(u: String): Boolean

    // instr, not LIKE: '_' is legal in usernames and is a LIKE wildcard.
    @Query("DELETE FROM archives WHERE instr(url, '/player/' || :u || '/games/') > 0")
    suspend fun deleteArchivesOf(u: String)

    @Query("DELETE FROM lesson_focus WHERE username = :u") suspend fun deleteFocusOf(u: String)

    @Query("DELETE FROM players WHERE username = :u") suspend fun deletePlayer(u: String)
}

package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class GamePlayers(val id: Long, val white: String, val black: String)

@Dao
interface LessonDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertFocus(focus: LessonFocusEntity)

    // Targeted edits: a stale entity copy must never overwrite learnedAt.
    @Query("UPDATE lesson_focus SET active = 0, learnedAt = :at WHERE username = lower(:u) AND lessonId = :lessonId AND learnedAt IS NULL")
    suspend fun markLearned(u: String, lessonId: String, at: Long): Int

    @Query("UPDATE lesson_focus SET active = :active WHERE username = lower(:u) AND lessonId = :lessonId AND learnedAt IS NULL")
    suspend fun setActive(u: String, lessonId: String, active: Boolean): Int

    @Query("SELECT * FROM lesson_focus WHERE username = lower(:u) ORDER BY activatedAt") fun observeFocus(u: String): Flow<List<LessonFocusEntity>>

    // Re-focus: restarts the streak window but never touches learnedAt (the WHERE keeps learned rows out).
    @Query("UPDATE lesson_focus SET active = 1, activatedAt = :at WHERE username = lower(:u) AND lessonId = :lessonId AND learnedAt IS NULL")
    suspend fun activate(u: String, lessonId: String, at: Long): Int

    @Query("SELECT id, whiteUsername AS white, blackUsername AS black FROM games WHERE id IN (:ids)")
    suspend fun players(ids: List<Long>): List<GamePlayers>

    @Query("SELECT url FROM games WHERE id = :gameId") suspend fun gameUrl(gameId: Long): String?

    @Query("SELECT * FROM lesson_focus WHERE username = lower(:u)") suspend fun focusOf(u: String): List<LessonFocusEntity>

    @Query("DELETE FROM lesson_focus WHERE username = lower(:u)") suspend fun deleteFocusOf(u: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertResults(results: List<LessonResultEntity>)

    @Query("DELETE FROM lesson_results WHERE gameId = :gameId") suspend fun deleteResultsOfGame(gameId: Long)

    @Query("SELECT * FROM lesson_results WHERE gameId = :gameId") fun observeResultsOfGame(gameId: Long): Flow<List<LessonResultEntity>>

    // Results of the games [u] played, for the side [u] played, newest first.
    @Query(
        "SELECT r.* FROM lesson_results r JOIN games g ON g.id = r.gameId WHERE r.lessonId = :lessonId " +
            "AND ((r.white = 1 AND lower(g.whiteUsername) = lower(:u)) OR (r.white = 0 AND lower(g.blackUsername) = lower(:u))) " +
            "ORDER BY r.endTime DESC, r.gameId DESC",
    )
    fun observeResults(u: String, lessonId: String): Flow<List<LessonResultEntity>>

    @Query(
        "SELECT r.* FROM lesson_results r JOIN games g ON g.id = r.gameId " +
            "WHERE (r.white = 1 AND lower(g.whiteUsername) = lower(:u)) OR (r.white = 0 AND lower(g.blackUsername) = lower(:u)) " +
            "ORDER BY r.endTime DESC, r.gameId DESC",
    )
    fun observeResultsOf(u: String): Flow<List<LessonResultEntity>>

    @Query("SELECT * FROM lesson_results WHERE gameId = :gameId") suspend fun resultsOfGame(gameId: Long): List<LessonResultEntity>

    @Query(
        "SELECT r.* FROM lesson_results r JOIN games g ON g.id = r.gameId WHERE r.lessonId = :lessonId " +
            "AND ((r.white = 1 AND lower(g.whiteUsername) = lower(:u)) OR (r.white = 0 AND lower(g.blackUsername) = lower(:u)))",
    )
    suspend fun resultsFor(u: String, lessonId: String): List<LessonResultEntity>

    /**
     * Next batch for the backfill: standard games analysed before [before] (later ones belong to the post-analysis hook), after the
     * cursor (endTime, id), with no result at [version] or newer, or a side with fewer than [perSide] such results (a checker threw).
     */
    @Query(
        "SELECT g.* FROM games g JOIN game_analysis a ON a.gameId = g.id WHERE a.completedAt IS NOT NULL AND a.completedAt < :before AND g.rules = 'chess' " +
            "AND (g.endTime > :afterTime OR (g.endTime = :afterTime AND g.id > :afterId)) " +
            "AND (NOT EXISTS (SELECT 1 FROM lesson_results r WHERE r.gameId = g.id AND r.version >= :version) " +
            "OR EXISTS (SELECT 1 FROM lesson_results r WHERE r.gameId = g.id AND r.version >= :version GROUP BY r.white HAVING COUNT(*) < :perSide)) " +
            "ORDER BY g.endTime, g.id LIMIT :limit",
    )
    suspend fun gamesToEvaluate(version: Int, before: Long, perSide: Int, afterTime: Long, afterId: Long, limit: Int): List<GameEntity>
}

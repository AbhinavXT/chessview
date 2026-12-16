package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertFocus(focus: LessonFocusEntity)

    @Query("SELECT * FROM lesson_focus WHERE username = lower(:u) ORDER BY activatedAt") fun observeFocus(u: String): Flow<List<LessonFocusEntity>>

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

    /** Next batch for the backfill: analysed standard games after the cursor (endTime, id) with no result at [version] or newer. */
    @Query(
        "SELECT g.* FROM games g JOIN game_analysis a ON a.gameId = g.id WHERE a.completedAt IS NOT NULL AND g.rules = 'chess' " +
            "AND (g.endTime > :afterTime OR (g.endTime = :afterTime AND g.id > :afterId)) " +
            "AND NOT EXISTS (SELECT 1 FROM lesson_results r WHERE r.gameId = g.id AND r.version >= :version) " +
            "ORDER BY g.endTime, g.id LIMIT :limit",
    )
    suspend fun gamesToEvaluate(version: Int, afterTime: Long, afterId: Long, limit: Int): List<GameEntity>
}

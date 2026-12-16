package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM ply_analysis WHERE gameId = :gameId ORDER BY ply")
    fun observePlies(gameId: Long): Flow<List<PlyAnalysisEntity>>

    @Query("SELECT * FROM ply_analysis WHERE gameId = :gameId ORDER BY ply")
    suspend fun plies(gameId: Long): List<PlyAnalysisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPly(ply: PlyAnalysisEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlies(plies: List<PlyAnalysisEntity>)

    @Query("SELECT * FROM game_analysis WHERE gameId = :gameId")
    fun observeGameAnalysis(gameId: Long): Flow<GameAnalysisEntity?>

    @Query("SELECT * FROM game_analysis WHERE gameId = :gameId")
    suspend fun gameAnalysis(gameId: Long): GameAnalysisEntity?

    @Query("SELECT gameId FROM game_analysis WHERE completedAt IS NOT NULL")
    suspend fun completedGameIds(): List<Long>

    @Query("SELECT gameId FROM game_analysis WHERE completedAt IS NOT NULL AND classifierVersion < :version")
    suspend fun completedGameIdsBelow(version: Int): List<Long>

    @Query("UPDATE game_analysis SET classifierVersion = :version WHERE gameId = :gameId")
    suspend fun setClassifierVersion(gameId: Long, version: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameAnalysis(analysis: GameAnalysisEntity)

    @Transaction
    suspend fun completeGame(gameId: Long, classified: List<PlyAnalysisEntity>, done: GameAnalysisEntity) {
        require(done.gameId == gameId && classified.all { it.gameId == gameId })
        upsertPlies(classified)
        upsertGameAnalysis(done)
    }
}

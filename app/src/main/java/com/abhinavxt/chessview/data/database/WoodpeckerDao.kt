package com.abhinavxt.chessview.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WoodpeckerDao {
    @Query("SELECT * FROM woodpecker_cycles ORDER BY setId DESC, cycle DESC LIMIT 1")
    suspend fun latest(): WoodpeckerCycleEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(cycle: WoodpeckerCycleEntity)

    @Update
    suspend fun update(cycle: WoodpeckerCycleEntity)

    @Query("SELECT * FROM woodpecker_cycles WHERE setId = (SELECT MAX(setId) FROM woodpecker_cycles) ORDER BY cycle")
    fun observeLatestSet(): Flow<List<WoodpeckerCycleEntity>>

    @Query("SELECT * FROM woodpecker_cycles WHERE setId = :setId ORDER BY cycle")
    fun observeSet(setId: Long): Flow<List<WoodpeckerCycleEntity>>
}

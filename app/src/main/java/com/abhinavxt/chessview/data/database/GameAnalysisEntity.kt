package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "game_analysis",
    foreignKeys = [ForeignKey(GameEntity::class, ["id"], ["gameId"], onDelete = ForeignKey.CASCADE)],
)
data class GameAnalysisEntity(
    @PrimaryKey val gameId: Long,
    val engine: String, // from `id name`
    val depth: Int,
    val completedAt: Long?, // null while in progress
)

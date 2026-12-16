package com.abhinavxt.chessview.data.database

import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "1") val classifierVersion: Int = 1, // which classification rules produced the stored labels
)

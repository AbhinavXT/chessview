package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "games", indices = [Index(value = ["url"], unique = true), Index("endTime")])
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val pgn: String,
    val endTime: Long, // epoch seconds (chess.com end_time)
    val timeClass: String,
    val timeControl: String,
    val rules: String,
    val rated: Boolean,
    val initialFen: String,
    val finalFen: String,
    val whiteUsername: String,
    val whiteRating: Int,
    val whiteResult: String,
    val blackUsername: String,
    val blackRating: Int,
    val blackResult: String,
    val whiteAccuracy: Double?,
    val blackAccuracy: Double?,
    val archiveUrl: String,
    val importedAt: Long,
)

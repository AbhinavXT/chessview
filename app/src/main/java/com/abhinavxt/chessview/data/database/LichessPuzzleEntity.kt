package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A bundled Lichess puzzle. [themes] is space-padded (" fork short ") so LIKE '% fork %' matches whole tags. */
@Entity(tableName = "lichess_puzzles", indices = [Index("rating"), Index("dueAt")])
data class LichessPuzzleEntity(
    @PrimaryKey val id: String,
    val fen: String,
    val moves: String,
    val rating: Int,
    val themes: String,
    val attempts: Int = 0,
    val failures: Int = 0,
    val lastResult: String? = null,
    val lastAttemptAt: Long? = null,
    val box: Int = 0,
    val dueAt: Long = 0,
)

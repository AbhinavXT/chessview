package com.abhinavxt.chessview.data.database

import androidx.room.Entity

// One row per cycle; a new set = new setId, cycle 1. puzzleIds repeated per cycle (tiny) to avoid a second table.
@Entity(tableName = "woodpecker_cycles", primaryKeys = ["setId", "cycle"])
data class WoodpeckerCycleEntity(
    val setId: Long,
    val cycle: Int,
    val puzzleIds: String, // Lichess ids, space-separated, fixed order
    val startedAt: Long,
    val finishedAt: Long?,
    val done: Int, // next index
    val solved: Int,
    val elapsedMs: Long, // sum of think time
)

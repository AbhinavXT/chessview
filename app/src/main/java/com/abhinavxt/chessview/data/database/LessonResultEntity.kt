package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "lesson_results",
    primaryKeys = ["gameId", "lessonId", "white"],
    foreignKeys = [ForeignKey(GameEntity::class, ["id"], ["gameId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("lessonId")],
)
data class LessonResultEntity(
    val gameId: Long,
    val lessonId: String, // LessonId name
    val white: Boolean, // which side of the game was checked
    val applicable: Boolean,
    val success: Boolean,
    val evidence: String, // "ply|g|note" lines (g = 1 good, 0 bad); notes never contain '|' or newline
    val message: String,
    val version: Int, // LESSONS_VERSION it was computed with
    val endTime: Long, // copied from the game so progress queries need no join
)

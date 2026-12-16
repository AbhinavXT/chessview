package com.abhinavxt.chessview.data.database

import androidx.room.Entity

/** A lesson a tracked player works on. [username] is lowercase. */
@Entity(tableName = "lesson_focus", primaryKeys = ["username", "lessonId"])
data class LessonFocusEntity(
    val username: String,
    val lessonId: String, // LessonId name
    val activatedAt: Long, // epoch s; games that ended after this count toward "learned"
    val active: Boolean, // in the 1-3 focus slots
    val learnedAt: Long?, // set once the streak reaches the learn threshold; active becomes false
) {
    init { require(username == username.lowercase()) { "username must be lowercase" } }
}

package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A tracked chess.com player besides the owner (who is implicit). [username] is always lowercase. */
@Entity(tableName = "players")
data class PlayerEntity(@PrimaryKey val username: String, val addedAt: Long)

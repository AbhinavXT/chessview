package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "archives")
data class ArchiveEntity(@PrimaryKey val url: String, val etag: String?, val fetchedAt: Long)

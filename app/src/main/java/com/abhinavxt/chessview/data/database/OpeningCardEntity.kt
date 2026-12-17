package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.Index

// Keyed by position: the same opening slip in many games is one card. No FK: re-import must not wipe progress.
@Entity(tableName = "opening_cards", primaryKeys = ["username", "fen"], indices = [Index("dueAt")])
data class OpeningCardEntity(
    val username: String, // lowercase mover (side to move in fen)
    val fen: String, // position before my slip
    val path: String, // SAN from start to fen, space-separated (lead-in replay)
    val played: String, // my UCI move in the latest game that reached fen
    val accepted: String, // UCI, best first, excludes played
    val classification: String,
    val gameId: Long,
    val ply: Int, // latest game, for "Open game"
    val createdAt: Long,
    val attempts: Int = 0,
    val failures: Int = 0,
    val lastResult: String? = null,
    val lastAttemptAt: Long? = null,
    val box: Int = 0,
    val dueAt: Long = 0,
)

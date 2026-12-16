package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.Index

// No foreign key to games on purpose: a re-import must never be able to delete puzzle history.
@Entity(tableName = "puzzles", primaryKeys = ["gameId", "ply"], indices = [Index("dueAt")])
data class PuzzleEntity(
    val gameId: Long,
    val ply: Int,
    // content: rewritten by regeneration
    val fen: String,
    val played: String,
    val classification: String,
    val winDrop: Double,
    val solution: String,
    val accepted: String, // space-separated UCI, includes solution
    val pv: String,
    val createdAt: Long,
    // progress: never touched by regeneration
    val attempts: Int = 0,
    val failures: Int = 0,
    val lastResult: String? = null, // SOLVED | FAILED
    val lastAttemptAt: Long? = null,
    val box: Int = 0,
    val dueAt: Long = 0,
    val kind: String? = null, // ExplanationKind name; content, retagged on regeneration
    val phase: String? = null, // Phase name
    val cause: String? = null, // Cause name; content. Null: not computed. UNKNOWN: a flaw with no reply line
    val myReason: String? = null, // the user's own pick (MissReason name); progress, never touched by regeneration
)

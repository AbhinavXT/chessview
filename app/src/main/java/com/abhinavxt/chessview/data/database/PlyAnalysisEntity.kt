package com.abhinavxt.chessview.data.database

import androidx.room.Entity
import androidx.room.ForeignKey

@Entity(
    tableName = "ply_analysis",
    primaryKeys = ["gameId", "ply"],
    foreignKeys = [ForeignKey(GameEntity::class, ["id"], ["gameId"], onDelete = ForeignKey.CASCADE)],
)
data class PlyAnalysisEntity(
    val gameId: Long,
    val ply: Int, // 0 = initial position; row N = position after N half-moves
    val fen: String, // position at this ply (before `move`)
    val move: String?, // UCI move played from this position; null at the final position
    val san: String?,
    val cp: Int?, // White POV centipawns; null when mate
    val mate: Int?, // White POV mate distance; 0 = side to move is mated
    val bestMove: String?, // engine best (UCI); null when no legal moves
    val pv: String, // space-separated UCI
    val depth: Int,
    val classification: String?, // Classification.name for `move`; null until game completes, null at final ply
    val cp2: Int? = null, // second-best line, White POV; null when mate or not searched
    val mate2: Int? = null,
    val secondMove: String? = null, // UCI first move of the second-best line
)

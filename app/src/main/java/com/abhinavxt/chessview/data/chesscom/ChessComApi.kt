package com.abhinavxt.chessview.data.chesscom

import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable data class ArchivesResponse(val archives: List<String>)
@Serializable data class MonthResponse(val games: List<ChessComGame>)
@Serializable data class ChessComGame(
    val url: String, val pgn: String? = null,
    @SerialName("end_time") val endTime: Long,
    @SerialName("time_class") val timeClass: String, @SerialName("time_control") val timeControl: String,
    val rules: String = "chess", val rated: Boolean = false,
    @SerialName("initial_setup") val initialSetup: String? = null, val fen: String,
    val white: ChessComPlayer, val black: ChessComPlayer, val accuracies: Accuracies? = null,
)
@Serializable data class ChessComPlayer(val username: String, val rating: Int, val result: String)
@Serializable data class Accuracies(val white: Double, val black: Double)

sealed interface Fetched<out T> {
    data class Fresh<T>(val body: T, val etag: String?) : Fetched<T>
    data object NotModified : Fetched<Nothing>
}

class ChessComHttpException(val code: Int, url: String) : IOException("HTTP $code for $url")

interface ChessComApi {
    suspend fun archiveUrls(username: String): List<String>
    suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>>
}

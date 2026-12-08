package com.abhinavxt.chessview.data.chesscom

import kotlinx.serialization.json.Json

object ChessComJson {
    val json = Json { ignoreUnknownKeys = true }
    fun parseArchives(s: String): List<String> = json.decodeFromString<ArchivesResponse>(s).archives
    fun parseMonth(s: String): List<ChessComGame> = json.decodeFromString<MonthResponse>(s).games
}

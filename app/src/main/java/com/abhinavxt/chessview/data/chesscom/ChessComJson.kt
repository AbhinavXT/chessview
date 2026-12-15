package com.abhinavxt.chessview.data.chesscom

import java.io.InputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

object ChessComJson {
    val json = Json { ignoreUnknownKeys = true }
    @OptIn(ExperimentalSerializationApi::class)
    fun parseArchives(s: InputStream): List<String> = json.decodeFromStream<ArchivesResponse>(s).archives
    @OptIn(ExperimentalSerializationApi::class)
    fun parseMonth(s: InputStream): List<ChessComGame> = json.decodeFromStream<MonthResponse>(s).games
    fun parseArchives(s: String): List<String> = json.decodeFromString<ArchivesResponse>(s).archives
    fun parseMonth(s: String): List<ChessComGame> = json.decodeFromString<MonthResponse>(s).games
}

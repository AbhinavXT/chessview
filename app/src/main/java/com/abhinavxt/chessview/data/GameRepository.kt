package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerializationException

data class ImportProgress(val monthsDone: Int, val monthsTotal: Int, val newGames: Int)

private const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

class GameRepository(
    private val api: ChessComApi,
    private val dao: GameDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun games(): Flow<List<GameEntity>> = dao.observeGames()

    /**
     * Returns the number of new games. Any failure surfaces as IOException (parse errors are wrapped);
     * months already saved stay saved. Network I/O runs on the client's IO dispatcher, Room suspends off-main.
     */
    suspend fun importGames(username: String, onProgress: (ImportProgress) -> Unit = {}): Int {
        try {
            val urls = api.archiveUrls(username)
            val etags = dao.archives().associate { it.url to it.etag }
            var added = 0
            urls.forEachIndexed { i, url ->
                val fetched = api.monthGames(url, etags[url])
                if (fetched is Fetched.Fresh) {
                    val now = clock()
                    val entities = fetched.body.mapNotNull { it.toEntity(url, now) }
                    added += dao.saveMonth(ArchiveEntity(url, fetched.etag, now), entities)
                }
                onProgress(ImportProgress(i + 1, urls.size, added))
            }
            return added
        } catch (e: SerializationException) {
            throw IOException("Could not read chess.com response: ${e.message}", e)
        }
    }
}

internal fun ChessComGame.toEntity(archiveUrl: String, importedAt: Long): GameEntity? {
    val pgn = pgn ?: return null
    return GameEntity(
        url = url, pgn = pgn, endTime = endTime, timeClass = timeClass, timeControl = timeControl,
        rules = rules, rated = rated, initialFen = initialSetup ?: START_FEN, finalFen = fen,
        whiteUsername = white.username, whiteRating = white.rating, whiteResult = white.result,
        blackUsername = black.username, blackRating = black.rating, blackResult = black.result,
        whiteAccuracy = accuracies?.white, blackAccuracy = accuracies?.black,
        archiveUrl = archiveUrl, importedAt = importedAt,
    )
}

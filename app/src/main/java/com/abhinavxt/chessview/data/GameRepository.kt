package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComGame
import com.abhinavxt.chessview.data.chesscom.Fetched
import com.abhinavxt.chessview.data.database.ArchiveEntity
import com.abhinavxt.chessview.data.database.GameDao
import com.abhinavxt.chessview.data.database.GameEntity
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

data class ImportProgress(val monthsDone: Int, val monthsTotal: Int, val newGames: Int)

private const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

class GameRepository(
    private val api: ChessComApi,
    private val dao: GameDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun pgn(id: Long): String? = dao.pgn(id)

    /** Cheap trigger for list refreshes: changes whenever the player's games are added or removed, even with an equal count. */
    fun gameSignature(username: String): Flow<String> = dao.observeSignature(username)

    suspend fun explorerPage(username: String, white: Boolean, afterId: Long, limit: Int) = dao.explorerPage(username, white, afterId, limit)

    /** One-shot light rows (see [GameDao.observeGames]). */
    suspend fun games(username: String): List<GameEntity> = dao.observeGames(username).first()

    /**
     * Returns the number of new games. The name is normalised (callers validate with isValid before adding a
     * player); an unknown or closed account surfaces as ChessComHttpException (404/410) with nothing saved.
     * A ChessComHttpException may also come from a month URL (for example 429), not only the player lookup.
     * Any failure surfaces as IOException (other exceptions are wrapped, cause kept; cancellation passes
     * through); months already saved stay saved. Network I/O runs on the client's IO dispatcher, Room
     * suspends off-main.
     */
    suspend fun importGames(username: String, onProgress: (ImportProgress) -> Unit = {}): Int {
        try {
            val urls = api.archiveUrls(normalise(username))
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Import failed: ${e.message}", e)
        }
    }
}

internal fun ChessComGame.toEntity(archiveUrl: String, importedAt: Long): GameEntity? {
    // shortcut: a game without pgn is skipped for good once its month's ETag is stored; clear the archive ETag if chess.com backfills pgn
    val pgn = pgn ?: return null
    if (initialSetup == null && rules != "chess") return null // no known start position
    return GameEntity(
        url = url, pgn = pgn, endTime = endTime, timeClass = timeClass, timeControl = timeControl,
        rules = rules, rated = rated, initialFen = initialSetup ?: START_FEN, finalFen = fen,
        whiteUsername = white.username, whiteRating = white.rating, whiteResult = white.result,
        blackUsername = black.username, blackRating = black.rating, blackResult = black.result,
        whiteAccuracy = accuracies?.white, blackAccuracy = accuracies?.black,
        archiveUrl = archiveUrl, importedAt = importedAt,
    )
}

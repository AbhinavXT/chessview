package com.abhinavxt.chessview.data

import com.abhinavxt.chessview.data.chesscom.ChessComApi
import com.abhinavxt.chessview.data.chesscom.ChessComHttpException
import com.abhinavxt.chessview.data.database.PlayerDao
import com.abhinavxt.chessview.data.database.PlayerEntity
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

const val NOT_FOUND_MESSAGE = "No chess.com player with that name, or the account is closed."
const val RATE_LIMIT_MESSAGE = "chess.com is rate limiting, try again in a minute."

/** [message] is ready to show in the add dialog. */
class PlayerException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The tracked players: [owner] (implicit, never a row, cannot be removed) plus the `players` table, and which
 * of them is active. [initialActive] is the stored name and [saveActive] persists changes (SharedPreferences in the app).
 */
class PlayerRepository(
    val owner: String,
    private val dao: PlayerDao,
    private val api: ChessComApi,
    initialActive: String?,
    private val saveActive: (String) -> Unit,
    scope: CoroutineScope,
) {
    private val _active = MutableStateFlow(initialActive?.let(::normalise)?.takeIf { it.isNotEmpty() } ?: owner)
    val active: StateFlow<String> = _active

    /** Owner first, then the others by when they were added. */
    fun players(): Flow<List<String>> = dao.observeAll().map { rows -> listOf(owner) + rows.map { it.username }.filter { it != owner } }

    init {
        // A stored or removed name that is no longer tracked falls back to the owner. Asks the table, not the emission, so a just-added player is not undone.
        scope.launch { players().collect { if (_active.value != owner && !dao.isTracked(_active.value)) select(owner) } }
    }

    /** Ignores a name that is not tracked (the owner always is). */
    suspend fun select(username: String) {
        val u = normalise(username)
        if (u != owner && !dao.isTracked(u)) return
        _active.value = u
        saveActive(u)
    }

    /**
     * Checks the name, that the player exists on chess.com (the archives call the import needs anyway), then saves it.
     * Does not make the player active; call [select]. Returns the normalised name; failures are [PlayerException].
     */
    suspend fun add(raw: String): String {
        val u = normalise(raw)
        if (!isValid(u)) throw PlayerException("Usernames are 3 to 25 letters, digits, _ or -.")
        if (u == owner || u in dao.observeAll().first().map { it.username }) throw PlayerException("Already in your list.")
        try {
            api.archiveUrls(u)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ChessComHttpException) {
            throw PlayerException(
                when (e.code) { 404, 410 -> NOT_FOUND_MESSAGE; 429 -> RATE_LIMIT_MESSAGE; else -> "chess.com answered with an error (${e.code})." }, e,
            )
        } catch (e: IOException) {
            throw PlayerException("Couldn't reach chess.com. Check your connection and try again.", e)
        }
        if (dao.insert(PlayerEntity(u, System.currentTimeMillis())) == -1L) throw PlayerException("Already in your list.")
        return u
    }

    /** Deletes the player and the data only they own. The owner is ignored; removing the active player switches to the owner first. */
    suspend fun remove(raw: String) {
        val u = normalise(raw)
        if (u == owner) return
        if (_active.value == u) select(owner)
        val keep = players().first().filter { it != u }
        dao.removePlayer(u, keep)
    }
}

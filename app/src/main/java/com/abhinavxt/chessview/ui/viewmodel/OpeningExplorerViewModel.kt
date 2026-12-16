package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.GameRepository
import com.abhinavxt.chessview.data.insights.OpeningTree
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.data.insights.outcomeOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

private const val PAGE = 500

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningExplorerViewModel(
    private val repo: GameRepository,
    activePlayer: StateFlow<String>,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _side = MutableStateFlow(Side.White)
    val side: StateFlow<Side> = _side
    private val _path = MutableStateFlow(emptyList<String>())
    /** SAN moves played from the start position. */
    val path: StateFlow<List<String>> = _path

    fun setSide(s: Side) { _side.value = s }
    fun play(san: String) { _path.value = _path.value + san }
    fun up() { _path.value = _path.value.dropLast(1) }
    fun reset() { _path.value = emptyList() }

    private var shown: Pair<String, Side>? = null
    private val cache = HashMap<Triple<String, Side, String>, OpeningTree>() // keyed by the games' change signature so an import invalidates it

    /** null while building. */
    val tree: StateFlow<OpeningTree?> =
        activePlayer.flatMapLatest { u -> combine(_side, repo.gameSignature(u).distinctUntilChanged()) { s, n -> Triple(u, s, n) } }.flatMapLatest { (u, s, n) ->
            flow {
                val key = Triple(u, s, n)
                if (u to s != shown) { // another player or side: start over; a count change keeps the position and the old tree on screen
                    shown = u to s
                    _path.value = emptyList()
                    if (cache[key] == null) emit(null)
                }
                val tree = cache[key] ?: build(u, s).also {
                    cache[key] = it // only a finished build is cached
                    cache.keys.retainAll { k -> k.first == u && k.third == n } // both sides of this player, this count
                }
                _path.value = tree.existingPrefix(_path.value)
                emit(tree)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pages of [PAGE] PGNs, each parsed to the first plies and dropped before the next page loads. */
    private suspend fun build(user: String, side: Side): OpeningTree = withContext(compute) {
        val t = OpeningTree()
        var after = 0L
        while (true) {
            val rows = repo.explorerPage(user, side == Side.White, after, PAGE)
            if (rows.isEmpty()) break
            rows.forEach { t.addPgn(it.id, it.endTime, outcomeOf(it.result), it.pgn) }
            after = rows.last().id
            ensureActive()
        }
        t
    }
}

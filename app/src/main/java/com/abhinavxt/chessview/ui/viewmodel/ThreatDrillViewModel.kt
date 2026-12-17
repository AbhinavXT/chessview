package com.abhinavxt.chessview.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleDao
import com.abhinavxt.chessview.data.database.PuzzleEntity
import com.abhinavxt.chessview.data.puzzles.ThreatItem
import com.abhinavxt.chessview.data.puzzles.judgeThreatTap
import com.abhinavxt.chessview.data.puzzles.lichessThreatItem
import com.abhinavxt.chessview.data.puzzles.ownThreatItem
import com.abhinavxt.chessview.data.analysis.Cause
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

const val THREAT_SESSION_SIZE = 10
private const val MAX_OWN = 7
private const val MAX_TRIES = 40 // Lichess picks that may fail to build before giving up
private val THEMES = listOf("hangingPiece", "fork")
private val WINDOWS = listOf(150, 400, 5000)

/** [correct] is the verdict of the first tap on the current item (null before a tap); later taps are ignored. */
data class ThreatUi(
    val loading: Boolean = true, val items: List<ThreatItem> = emptyList(), val index: Int = 0,
    val tapped: String? = null, val correct: Boolean? = null, val score: Int = 0, val done: Boolean = false,
) { val item get() = items.getOrNull(index) }

/** Session of [THREAT_SESSION_SIZE]: up to 7 positions from the user's own ignored threats (newest games first), the rest from Lichess puzzles. No persistence. */
class ThreatDrillViewModel(
    private val puzzles: PuzzleDao,
    private val lichess: LichessPuzzleDao,
    private val active: StateFlow<String>,
    private val rating: () -> Int,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _ui = MutableStateFlow(ThreatUi())
    val ui: StateFlow<ThreatUi> = _ui
    private var started = false

    /** Builds a session unless one is already there (rotation); [again] always builds a new one. */
    fun start(again: Boolean = false) {
        if (started && !again) return
        started = true
        _ui.value = ThreatUi()
        viewModelScope.launch {
            val items = try { build() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
            _ui.value = ThreatUi(loading = false, items = items)
        }
    }

    private suspend fun build(): List<ThreatItem> {
        val mine = puzzles.mine(active.value)
        val own = withContext(compute) {
            mine.asSequence()
                .filter { it.cause == Cause.IGNORED_THREAT.name || it.cause == Cause.LAST_MOVE_BLINDNESS.name }
                .sortedWith(compareByDescending<PuzzleEntity> { it.gameId }.thenByDescending { it.ply })
                .mapNotNull(::ownThreatItem).distinctBy { it.fen }.take(MAX_OWN).toList()
        }
        val items = own.toMutableList()
        val used = ArrayList<String>()
        var tries = 0
        while (items.size < THREAT_SESSION_SIZE && tries < MAX_TRIES) {
            val theme = THEMES[tries++ % THEMES.size]
            val p = WINDOWS.firstNotNullOfOrNull { lichess.pickNew(theme, rating() - it, rating() + it, used) } ?: continue
            used += p.id
            withContext(compute) { lichessThreatItem(p) }?.let { items += it }
        }
        return items
    }

    /** The first tap on an item decides; it is judged and the answer is revealed. */
    fun tap(sq: String) {
        val s = _ui.value
        val item = s.item ?: return
        if (s.tapped != null) return
        val ok = judgeThreatTap(item, sq)
        _ui.value = s.copy(tapped = sq, correct = ok, score = s.score + if (ok) 1 else 0)
    }

    fun next() {
        val s = _ui.value
        if (s.tapped == null) return
        _ui.value = if (s.index + 1 >= s.items.size) s.copy(done = true) else s.copy(index = s.index + 1, tapped = null, correct = null)
    }
}

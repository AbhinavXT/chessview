package com.abhinavxt.chessview.data.analysis

import com.abhinavxt.chessview.ui.viewmodel.BatchProgress

/** What the ongoing notification shows; [total] is 0 for a single game (indeterminate). */
data class AnalysisNotice(val title: String, val text: String, val done: Int = 0, val total: Int = 0)

/** Null means nothing is running: the keep-alive service is not needed (start it when non-null, stop it on null). */
fun analysisNotice(running: Set<Long>, batch: BatchProgress?): AnalysisNotice? = when {
    batch != null && !batch.finished ->
        AnalysisNotice("Analysing recent games", "Game ${(batch.done + 1).coerceAtMost(batch.total)} of ${batch.total}", batch.done, batch.total)
    running.isNotEmpty() -> AnalysisNotice("Analysing game", if (running.size == 1) "Stockfish is reviewing your game" else "${running.size} games")
    else -> null
}

package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.WoodpeckerCycleEntity

/** 83_000 ms -> "1:23"; hours roll into minutes ("75:00"). */
fun mmss(ms: Long): String = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/** Puzzles-card line for the latest set: "Cycle 2: 41/50 · 18:20 (cycle 1: 32:05)". */
fun woodpeckerSummary(cycles: List<WoodpeckerCycleEntity>): String? {
    val c = cycles.lastOrNull() ?: return null
    val prev = cycles.getOrNull(cycles.size - 2)?.let { " (cycle ${it.cycle}: ${mmss(it.elapsedMs)})" }.orEmpty()
    return "Cycle ${c.cycle}: ${c.done}/${c.puzzleIds.split(' ').size} · ${mmss(c.elapsedMs)}$prev"
}

package com.abhinavxt.chessview.data.insights

import com.abhinavxt.chessview.chess.replay
import kotlin.random.Random

/** Pure logic of the repertoire drill. [kids] is `OpeningTree.children(path)`: most played first, ties by SAN. */
typealias DrillKids = List<Pair<String, OpeningTree.Node>>

sealed interface DrillJudgement {
    /** The player's most-played move. */
    data object Usual : DrillJudgement
    /** A move the player has played here before, but not the usual one. */
    data class Other(val usualSan: String, val usualGames: Int, val totalGames: Int) : DrillJudgement
    /** Never played here. */
    data object Unseen : DrillJudgement
}

/** The most-played move; a tie goes to the alphabetically first SAN (the order of [DrillKids]). */
fun usualMove(kids: DrillKids): String? = kids.firstOrNull()?.first

/** Opponent reply drawn at random, weighted by games played; null when there are none. */
fun pickReply(kids: DrillKids, random: Random): String? {
    val total = kids.sumOf { it.second.wdl.total }
    if (total == 0) return null
    var r = random.nextInt(total)
    for ((san, n) in kids) { r -= n.wdl.total; if (r < 0) return san }
    return null
}

/** Judges [uci] played in [fen] against the player's own moves in [kids]. */
fun judgeMove(fen: String, kids: DrillKids, uci: String): DrillJudgement {
    val usual = kids.firstOrNull() ?: return DrillJudgement.Unseen
    val played = kids.firstOrNull { (san, _) -> replay(fen, listOf(san)).first().uci == uci } ?: return DrillJudgement.Unseen
    return if (played.first == usual.first) DrillJudgement.Usual
    else DrillJudgement.Other(usual.first, usual.second.wdl.total, kids.sumOf { it.second.wdl.total })
}

/** Score in whole percent when it is weak (under 40% over at least 5 games), else null. */
fun weakScorePercent(wdl: Wdl): Int? {
    if (wdl.total < 5) return null
    val score = (wdl.wins + wdl.draws / 2.0) / wdl.total
    return if (score < 0.4) Math.round(score * 100).toInt() else null
}

/** The drill ends when no game continues from [path] or the explorer's ply cap is reached. */
fun drillOver(tree: OpeningTree, path: List<String>): Boolean = path.size >= tree.maxPlies || tree.children(path).isEmpty()

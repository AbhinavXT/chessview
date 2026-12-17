package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.chess.Position
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.analysis.GameSummary
import com.abhinavxt.chessview.data.analysis.Insight
import com.abhinavxt.chessview.data.analysis.insight
import com.abhinavxt.chessview.data.analysis.isFlaw
import com.abhinavxt.chessview.data.analysis.parseClassification
import com.abhinavxt.chessview.data.analysis.summarise
import com.abhinavxt.chessview.data.analysis.winPercent
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.PlyAnalysisEntity
import com.abhinavxt.chessview.data.insights.EndReason
import com.abhinavxt.chessview.data.insights.Outcome
import com.abhinavxt.chessview.data.insights.OpeningTree
import com.abhinavxt.chessview.data.insights.Spent
import com.abhinavxt.chessview.data.insights.clockBefore
import com.abhinavxt.chessview.data.insights.moveSpent
import com.abhinavxt.chessview.data.learn.checks.ENDGAME_CHECKS
import com.abhinavxt.chessview.data.learn.checks.MIDDLEGAME_CHECKS
import com.abhinavxt.chessview.data.learn.checks.OPENING_CHECKS
import com.abhinavxt.chessview.data.learn.checks.TACTICS_CHECKS

/** Bump when any checker or message changes: the backfill re-evaluates older results. */
const val LESSONS_VERSION = 4

/** [ply] is the row of the position before my move; [note] never contains '|' or a newline. */
data class Evidence(val ply: Int, val good: Boolean, val note: String)

data class Verdict(val applicable: Boolean, val success: Boolean, val evidence: List<Evidence>, val message: String)

fun interface LessonCheck { fun check(i: LessonInput): Verdict }

fun notApplicable(why: String) = Verdict(false, false, emptyList(), why)

/** Bad evidence first, at most [LessonRules.MAX_EVIDENCE]. */
fun verdict(success: Boolean, evidence: List<Evidence>, message: String) =
    Verdict(true, success, evidence.sortedBy { it.good }.take(LessonRules.MAX_EVIDENCE), message)

val CHECKS: Map<LessonId, LessonCheck> = OPENING_CHECKS + MIDDLEGAME_CHECKS + ENDGAME_CHECKS + TACTICS_CHECKS

/** "ply|g|note" per line, g = 1 for good, 0 for bad. */
fun encodeEvidence(e: List<Evidence>): String =
    e.joinToString("\n") { "${it.ply}|${if (it.good) 1 else 0}|${it.note.replace('|', '/').replace('\n', ' ')}" }

fun decodeEvidence(s: String): List<Evidence> = s.lineSequence().mapNotNull { line ->
    val p = line.split('|', limit = 3)
    val ply = p.getOrNull(0)?.toIntOrNull()
    if (p.size == 3 && ply != null) Evidence(ply, p[1] == "1", p[2]) else null
}.toList()

/** What a checker may read about one game from one side. Build it with [from]. */
class LessonInput(
    val game: GameEntity, val rows: List<PlyAnalysisEntity>, val white: Boolean,
    val outcome: Outcome, val endReason: EndReason, val summary: GameSummary, val cls: List<Classification?>,
    val clocks: List<Int?>, val spent: List<Spent?>, val baseSecs: Int?,
    val repertoire: OpeningTree? = null, // REPERTOIRE only: my games of this colour that ended before this one
) {
    fun isMine(ply: Int) = (rows[ply].fen.split(' ')[1] == "w") == white

    /** Row indices where I am to move and a move was played. */
    val myPlies: List<Int> = rows.indices.filter { isMine(it) && rows[it].move != null }

    /** [insight] for my flawed moves only, by row. */
    val insights: Map<Int, Insight> by lazy {
        myPlies.filter { it + 1 < rows.size && cls.getOrNull(it)?.isFlaw == true }.associateWith {
            insight(rows.getOrNull(it - 1), rows[it], rows[it + 1], cls[it], spent.getOrNull(it), clocks.getOrNull(it), baseSecs)
        }
    }

    fun myWin(ply: Int): Double {
        val r = rows[ply]
        val w = winPercent(r.cp, r.mate, r.fen.split(' ')[1] == "w")
        return if (white) w else 100 - w
    }

    fun isBad(ply: Int) = cls.getOrNull(ply).let { it == Classification.MISTAKE || it == Classification.MISS || it == Classification.BLUNDER }

    fun san(ply: Int): String = rows[ply].san ?: Position.fromFen(rows[ply].fen).uciToSan(rows[ply].move!!)

    fun moveNumber(ply: Int) = ply / 2 + 1

    /** "23. Rd3??", or "23... Rd3?" for Black. */
    fun label(ply: Int, marked: Boolean = true): String {
        val mark = if (!marked) "" else when (cls.getOrNull(ply)) {
            Classification.BLUNDER -> "??"; Classification.MISTAKE, Classification.MISS -> "?"; Classification.INACCURACY -> "?!"; else -> ""
        }
        return "${moveNumber(ply)}${if (rows[ply].fen.split(' ')[1] == "w") "." else "..."} ${san(ply)}$mark"
    }

    companion object {
        /** Null unless the analysis is complete ([summarise] succeeds). */
        fun from(game: GameEntity, rows: List<PlyAnalysisEntity>, white: Boolean, outcome: Outcome, endReason: EndReason, repertoire: OpeningTree? = null): LessonInput? {
            val sorted = rows.sortedBy { it.ply }
            val summary = summarise(sorted) ?: return null
            val tc = game.timeControl
            return LessonInput(
                game, sorted, white, outcome, endReason, summary, sorted.map { parseClassification(it.classification) },
                clockBefore(game.pgn, tc), moveSpent(game.pgn, tc),
                if (tc.startsWith("1/")) null else tc.split('+')[0].toIntOrNull(), repertoire,
            )
        }
    }
}

internal fun clockText(secs: Int) = "%d:%02d".format(secs / 60, secs % 60)

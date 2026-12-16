package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.database.ExplorerRow
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.database.LessonDao
import com.abhinavxt.chessview.data.database.LessonFocusEntity
import com.abhinavxt.chessview.data.database.LessonResultEntity
import com.abhinavxt.chessview.data.insights.OpeningTree
import com.abhinavxt.chessview.data.insights.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge cases for CLEAN_OPENING, REPERTOIRE, ANSWER_THREATS, TAKE_CHANCES and the repertoire cache, from M14-DESIGN §2, §10. */
class K9aEdgeCasesTest {
    private val clean = CHECKS.getValue(LessonId.CLEAN_OPENING)
    private val rep = CHECKS.getValue(LessonId.REPERTOIRE)
    private val threat = CHECKS.getValue(LessonId.ANSWER_THREATS)
    private val chance = CHECKS.getValue(LessonId.TAKE_CHANCES)

    private val twelve = DEVELOPED + "Nc3 Bb8 Na4 Ba7".split(' ') // 12 moves each, 24 plies

    private fun tree(vararg games: String, times: Int = 3) = OpeningTree().also { t ->
        games.forEach { g -> repeat(times) { t.add(it + 1L, it.toLong(), Outcome.Win, g.split(' ')) } }
    }

    private fun withTree(i: LessonInput, t: OpeningTree?) =
        LessonInput(i.game, i.rows, i.white, i.outcome, i.endReason, i.summary, i.cls, i.clocks, i.spent, i.baseSecs, t)

    // ---- CLEAN_OPENING ----

    @Test fun cleanBadOnMyTwelfthMoveCountsForBothColours() {
        // White's 12th move is row 22 (eval at row 23); Black's 12th is row 23 (eval at row 24).
        val w = clean.check(inputOf(twelve, white = true, cp = { if (it >= 23) -500 else 0 })!!)
        assertTrue(w.toString(), w.applicable && !w.success)
        assertEquals(listOf(22), w.evidence.map { it.ply })
        val b = clean.check(inputOf(twelve, white = false, cp = { if (it >= 24) 500 else 0 })!!)
        assertTrue(b.toString(), b.applicable && !b.success)
        assertEquals(listOf(23), b.evidence.map { it.ply })
    }

    @Test fun cleanGameOfExactlyTwelveMovesIsApplicableElevenIsNot() {
        assertTrue(clean.check(inputOf(twelve)!!).applicable)
        assertFalse(clean.check(inputOf(twelve.take(22))!!).applicable) // White made 11
        assertFalse(clean.check(inputOf(twelve.take(23), white = false)!!).applicable) // Black only 11 moves
        assertTrue(clean.check(inputOf(twelve.take(23), white = true)!!).applicable) // but White has 12
    }

    @Test fun cleanShortGameWithABadMoveAsBlackIsWrong() {
        val v = clean.check(inputOf(DEVELOPED.take(12), white = false, cp = { if (it >= 6) 500 else 0 })!!)
        assertTrue(v.toString(), v.applicable && !v.success)
        assertTrue(v.message, v.message.startsWith("✗ "))
    }

    // ---- REPERTOIRE ----

    private val eight = "e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bh4 Bg4"

    @Test fun repertoireDeviationAtMoveEightIsWrongAtMoveNineIsIgnored() {
        val g = inputOf(DEVELOPED)!! // my 8th move is Bh4 (ply 14), my 9th is a3 (ply 16)
        val atEight = tree("e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bd2")
        val v8 = rep.check(withTree(g, atEight))
        assertTrue(v8.toString(), v8.applicable && !v8.success)
        assertEquals(listOf(14), v8.evidence.map { it.ply })
        val atNine = tree("$eight b3")
        val v9 = rep.check(withTree(g, atNine))
        assertTrue(v9.toString(), v9.applicable && v9.success)
    }

    @Test fun repertoireDeviationAtMoveEightAsBlack() {
        // Black's 8th move is ply 15 (Bg4).
        val t = tree("e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 Nc3 O-O Bg5 h6 Bh4 Bd7")
        val v = rep.check(withTree(inputOf(DEVELOPED, white = false)!!, t))
        assertTrue(v.toString(), v.applicable && !v.success)
        assertEquals(listOf(15), v.evidence.map { it.ply })
        assertTrue(v.message, v.message.startsWith("✗ 8... Bg4 instead of your usual Bd7"))
    }

    @Test fun repertoireNotMyFaultWhenOpponentDeviatesFirstAsBlack() {
        // White opened 1.e4 but my Black games only ever met 1.d4: nothing known to judge.
        val v = rep.check(withTree(inputOf(DEVELOPED, white = false)!!, tree("d4 d5 c4 e6")))
        assertFalse(v.toString(), v.applicable)
    }

    @Test fun repertoireTopShareBoundarySixtyPercent() {
        val g = inputOf(DEVELOPED)!!
        val t = OpeningTree().also {
            repeat(3) { n -> it.add(n + 1L, 1, Outcome.Win, "e4 e5".split(' ')) }
            repeat(2) { n -> it.add(n + 10L, 1, Outcome.Win, "d4 d5".split(' ')) }
        } // e4 in 3 of 5 = 60%: a settled move
        val v = rep.check(withTree(g, t))
        assertTrue(v.toString(), v.applicable && v.success)
        val off = rep.check(withTree(inputOf("d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7".split(' '))!!, t))
        assertTrue(off.toString(), off.applicable && !off.success) // 2.... d4 is the minority move
    }

    @Test fun repertoireTwoGamesIsTooFewThreeIsEnough() {
        val g = inputOf(DEVELOPED)!!
        assertFalse(rep.check(withTree(g, tree("e4 e5 Nf3 Nc6", times = 2))).applicable)
        assertTrue(rep.check(withTree(g, tree("e4 e5 Nf3 Nc6", times = 3))).applicable)
    }

    // ---- ANSWER_THREATS ----

    @Test fun threatsNotApplicableInAShortQuietGameAsBlack() {
        assertFalse(threat.check(inputOf(SHUFFLED.take(6), white = false)!!).applicable)
    }

    // ---- TAKE_CHANCES ----

    @Test fun consecutiveOpponentBlundersAreTwoChances() {
        // Black (opponent) loses ground on plies 1 and 3; White's reply rows are 2 and 4.
        val v = chance.check(inputOf(DEVELOPED, cp = { when (it) { 0, 1 -> 0; 2, 3 -> 300; else -> 900 } })!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ 2 of 2 chances taken.", v.message)
    }

    @Test fun myOwnBlunderIsNotAChanceAndTheOpponentsLastMoveHasNoReply() {
        val mine = chance.check(inputOf(DEVELOPED, cp = { if (it >= 3) -800 else 0 })!!) // only my ply 2 is a blunder
        assertFalse(mine.toString(), mine.applicable)
        val last = chance.check(inputOf("e4 e5 Nf3 Nc6 Bc4 Bc5".split(' '), cp = { if (it >= 6) 800 else 0 })!!) // opp's final move: no reply
        assertFalse(last.toString(), last.applicable)
    }

    @Test fun chanceAsBlackWhenWhiteBlundersOnMoveOne() {
        val v = chance.check(inputOf(DEVELOPED, white = false, cp = { if (it >= 1) -800 else 0 })!!)
        assertTrue(v.toString(), v.applicable && v.success)
        assertEquals("✓ 1 of 1 chances taken.", v.message)
    }

    // ---- LessonEvaluator repertoire cache ----

    private class FakeDao(val games: MutableList<GameEntity>) : LessonDao {
        val results = mutableListOf<LessonResultEntity>()
        override suspend fun upsertFocus(focus: LessonFocusEntity) = TODO()
        override suspend fun activate(u: String, lessonId: String, at: Long) = TODO()
        override suspend fun players(ids: List<Long>) = TODO()
        override suspend fun gameUrl(gameId: Long) = null
        override fun observeFocus(u: String): Flow<List<LessonFocusEntity>> = emptyFlow()
        override suspend fun focusOf(u: String) = emptyList<LessonFocusEntity>()
        override suspend fun markLearned(u: String, lessonId: String, at: Long) = 0
        override suspend fun setActive(u: String, lessonId: String, active: Boolean) = TODO()
        override suspend fun deleteFocusOf(u: String) = TODO()
        override suspend fun upsertResults(results: List<LessonResultEntity>) { this.results += results }
        override suspend fun deleteResultsOfGame(gameId: Long) { results.removeAll { it.gameId == gameId } }
        override fun observeResultsOfGame(gameId: Long): Flow<List<LessonResultEntity>> = emptyFlow()
        override fun observeResults(u: String, lessonId: String): Flow<List<LessonResultEntity>> = emptyFlow()
        override fun observeResultsOf(u: String): Flow<List<LessonResultEntity>> = emptyFlow()
        override suspend fun resultsOfGame(gameId: Long) = results.filter { it.gameId == gameId }
        override suspend fun resultsFor(u: String, lessonId: String) = emptyList<LessonResultEntity>()
        override suspend fun gamesToEvaluate(version: Int, before: Long, perSide: Int, afterTime: Long, afterId: Long, limit: Int) = emptyList<GameEntity>()
    }

    private fun game(id: Long, end: Long, meWhite: Boolean = true) =
        inputOf(DEVELOPED)!!.game.copy(id = id, endTime = end,
            whiteUsername = if (meWhite) "me" else "opp", blackUsername = if (meWhite) "opp" else "me")

    /** Evaluates [order] and returns (colour, games in the repertoire) as the checker saw them. */
    private suspend fun run(games: List<GameEntity>, order: List<Int>): List<Pair<Boolean, Int>> {
        val dao = FakeDao(games.toMutableList())
        val rows = rowsOf(DEVELOPED)
        val seen = mutableListOf<Pair<Boolean, Int>>()
        val check = LessonCheck { seen += it.white to it.repertoire!!.node(emptyList())!!.wdl.total; verdict(true, emptyList(), "ok") }
        val all = games.map { g -> ExplorerRow(g.id, g.endTime, "1. e4 e5", "win") to (g.whiteUsername == "me") }
        val e = LessonEvaluator(dao, { rows }, { setOf("me") }, checks = mapOf(LessonId.REPERTOIRE to check),
            earlierGames = { _, white, at, ai, bt, bi, _ ->
                all.filter { (r, w) -> w == white && (r.endTime > at || r.endTime == at && r.id > ai) && (r.endTime < bt || r.endTime == bt && r.id < bi) }
                    .map { it.first }.sortedWith(compareBy({ it.endTime }, { it.id }))
            })
        order.forEach { e.evaluate(games[it]) }
        return seen
    }

    @Test fun repertoireExcludesOtherColourAndLaterGames() = runTest {
        val games = listOf(game(1, 10, true), game(2, 20, false), game(3, 30, false), game(4, 40, true))
        // game 2 as Black sees no earlier Black game; game 3 sees game 2 only; game 4 (White) sees game 1 only.
        assertEquals(listOf(false to 0, false to 1, true to 1), run(games, listOf(1, 2, 3)))
    }

    @Test fun repertoireRebuildsWhenGamesAreEvaluatedOutOfOrder() = runTest {
        val games = List(3) { game(it + 1L, 10L * (it + 1)) }
        assertEquals(listOf(2, 0, 1, 2), run(games, listOf(2, 0, 1, 2)).map { it.second })
    }

    @Test fun repertoireNeverIncludesTheGameItselfOnReEvaluationAndBreaksTiesById() = runTest {
        val games = listOf(game(1, 10), game(2, 10), game(3, 10))
        assertEquals(listOf(1, 1, 0, 2), run(games, listOf(1, 1, 0, 2)).map { it.second })
    }

    @Test fun firstGameOfAColourHasAnEmptyRepertoireNotNull() = runTest {
        assertEquals(listOf(true to 0), run(listOf(game(1, 10)), listOf(0)))
    }
}

package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LessonDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: LessonDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.lessonDao()
    }

    @After fun tearDown() = db.close()

    private fun game(url: String, white: String, black: String, end: Long) = GameEntity(
        url = url, pgn = "1. e4 e5", endTime = end, timeClass = "rapid", timeControl = "600", rules = "chess",
        rated = true, initialFen = "start", finalFen = "end",
        whiteUsername = white, whiteRating = 1000, whiteResult = "win",
        blackUsername = black, blackRating = 1000, blackResult = "resigned",
        whiteAccuracy = null, blackAccuracy = null, archiveUrl = "arch", importedAt = 0,
    )

    private fun result(gameId: Long, white: Boolean, end: Long, lesson: String = "NO_HANGING", ok: Boolean = true) =
        LessonResultEntity(gameId, lesson, white, true, ok, "", "m", 1, end)

    @Test fun focusUpsertReplacesAndDeleteOfRemovesAll() = runBlocking {
        dao.upsertFocus(LessonFocusEntity("a", "NO_HANGING", 1, true, null))
        dao.upsertFocus(LessonFocusEntity("a", "NO_HANGING", 1, false, 9))
        dao.upsertFocus(LessonFocusEntity("b", "NO_HANGING", 1, true, null))
        assertEquals(listOf(false), dao.observeFocus("a").first().map { it.active })
        dao.deleteFocusOf("a")
        assertEquals(emptyList<LessonFocusEntity>(), dao.focusOf("a"))
        assertEquals(1, dao.focusOf("b").size)
    }

    @Test fun resultsAreNewestFirstPerPlayerAndSide() = runBlocking {
        val ids = db.gameDao().insertGames(listOf(game("g1", "a", "b", 10), game("g2", "b", "a", 20), game("g3", "a", "b", 30)))
        dao.upsertResults(
            listOf(
                result(ids[0], true, 10), result(ids[1], false, 20), result(ids[2], true, 30),
                result(ids[1], true, 20), // b's side of g2: not a's
            ),
        )
        assertEquals(listOf(30L, 20L, 10L), dao.observeResults("a", "NO_HANGING").first().map { it.endTime })
        assertEquals(listOf(20L), dao.observeResults("b", "NO_HANGING").first().filter { it.gameId == ids[1] }.map { it.endTime })
        assertEquals(0, dao.observeResults("a", "CLOCK_RESERVE").first().size)
    }

    @Test fun resultsCascadeWithTheirGameAndUpsertReplaces() = runBlocking {
        val ids = db.gameDao().insertGames(listOf(game("g1", "a", "b", 10)))
        dao.upsertResults(listOf(result(ids[0], true, 10, ok = false)))
        dao.upsertResults(listOf(result(ids[0], true, 10, ok = true)))
        assertEquals(listOf(true), dao.observeResultsOfGame(ids[0]).first().map { it.success })
        db.openHelper.writableDatabase.execSQL("DELETE FROM games WHERE id = ${ids[0]}")
        assertEquals(0, dao.observeResultsOfGame(ids[0]).first().size)
    }

    @Test fun removePlayerDeletesTheirFocus() = runBlocking {
        db.playerDao().insert(PlayerEntity("b", 1))
        dao.upsertFocus(LessonFocusEntity("b", "NO_HANGING", 1, true, null))
        dao.upsertFocus(LessonFocusEntity("2im2im", "NO_HANGING", 1, true, null))
        db.playerDao().removePlayer("b", keep = listOf("2im2im"))
        assertEquals(emptyList<LessonFocusEntity>(), dao.focusOf("b"))
        assertEquals(1, dao.focusOf("2im2im").size)
    }
}

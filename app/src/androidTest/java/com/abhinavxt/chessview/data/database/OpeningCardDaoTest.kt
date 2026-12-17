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
class OpeningCardDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: OpeningCardDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.openingCardDao()
    }

    @After fun tearDown() = db.close()

    private fun card(fen: String, user: String = "me", box: Int = 0, dueAt: Long = 0) = OpeningCardEntity(
        username = user, fen = fen, path = "e4 e5", played = "a2a3", accepted = "d2d4", classification = "MISTAKE",
        gameId = 1, ply = 4, createdAt = 1, box = box, dueAt = dueAt,
    )

    @Test fun insertNewKeepsProgressAndUpdateContentKeepsIt() = runBlocking {
        dao.insertNew(listOf(card("f1")))
        dao.recordResult("me", "f1", failed = 1, result = "FAILED", now = 50, box = 2, dueAt = 99)
        dao.insertNew(listOf(card("f1")))
        dao.updateContent("me", "f1", "d4 d5", "b2b3", "e2e4", "BLUNDER", 7, 6, 0)
        val c = dao.due(1000, "me", 10).single()
        assertEquals(1, c.attempts); assertEquals(1, c.failures); assertEquals("FAILED", c.lastResult)
        assertEquals(2, c.box); assertEquals(99L, c.dueAt)
        assertEquals("d4 d5", c.path); assertEquals(7L, c.gameId); assertEquals(6, c.ply)
    }

    @Test fun dueOrdersByBoxThenDueAtAndFiltersUserAndTime() = runBlocking {
        dao.insertNew(listOf(card("a", box = 1, dueAt = 5), card("b", box = 0, dueAt = 9), card("c", box = 0, dueAt = 3), card("d", dueAt = 500), card("e", user = "other")))
        assertEquals(listOf("c", "b", "a"), dao.due(100, "me", 10).map { it.fen })
        assertEquals(2, dao.due(100, "me", 2).size)
        assertEquals(3, dao.observeDueCount(100, "me").first())
    }
}

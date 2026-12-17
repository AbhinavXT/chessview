package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WoodpeckerDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: WoodpeckerDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.woodpeckerDao()
    }

    @After fun tearDown() = db.close()

    private fun c(set: Long, cycle: Int, done: Int = 0) = WoodpeckerCycleEntity(set, cycle, "a b c", 0, null, done, done, 0)

    @Test fun latestIsNewestSetThenNewestCycleAndUpdateKeepsOthers() = runBlocking {
        assertNull(dao.latest())
        dao.insert(c(1, 1)); dao.insert(c(1, 2)); dao.insert(c(2, 1))
        dao.insert(c(2, 1, done = 2)) // IGNORE: no overwrite
        assertEquals(0, dao.latest()!!.done)
        assertEquals(2L to 1, dao.latest()!!.let { it.setId to it.cycle })
        dao.update(c(2, 1, done = 3).copy(solved = 2, elapsedMs = 900, finishedAt = 5))
        val l = dao.latest()!!
        assertEquals(3, l.done); assertEquals(2, l.solved); assertEquals(900L, l.elapsedMs); assertEquals(5L, l.finishedAt)
        assertEquals(listOf(1), dao.observeLatestSet().first().map { it.cycle })
        assertEquals(listOf(1, 2), dao.observeSet(1).first().map { it.cycle })
    }

    @Test fun pickSetTakesUntriedPuzzlesInRatingRange() = runBlocking {
        val p = { id: String, r: Int -> LichessPuzzleEntity(id, "fen", "e2e4 e7e5", r, " fork ") }
        db.lichessPuzzleDao().insertNew(listOf(p("a", 1000), p("b", 1100), p("c", 1200), p("d", 2000)))
        db.lichessPuzzleDao().recordResult("b", 0, "SOLVED", 1, 1, 2)
        assertEquals(setOf("a", "c"), db.lichessPuzzleDao().pickSet(900, 1500, 50).map { it.id }.toSet())
        assertEquals(1, db.lichessPuzzleDao().pickSet(900, 1500, 1).size)
    }
}

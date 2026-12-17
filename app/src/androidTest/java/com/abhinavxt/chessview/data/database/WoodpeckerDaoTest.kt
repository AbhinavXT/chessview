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

    private fun cycle(set: Long, n: Int, done: Int = 0) = WoodpeckerCycleEntity(set, n, "a b c", 1, null, done, 0, 0)

    @Test fun latestIsNewestSetThenCycleAndUpdatePersists() = runBlocking {
        assertNull(dao.latest())
        dao.insert(cycle(1, 1)); dao.insert(cycle(1, 2)); dao.insert(cycle(2, 1))
        assertEquals(2L to 1, dao.latest()!!.let { it.setId to it.cycle })
        dao.update(cycle(2, 1, done = 2).copy(solved = 2, elapsedMs = 900, finishedAt = 5))
        val l = dao.latest()!!
        assertEquals(2, l.done); assertEquals(2, l.solved); assertEquals(900L, l.elapsedMs); assertEquals(5L, l.finishedAt)
        assertEquals(listOf(1, 2), dao.observeSet(1).first().map { it.cycle })
    }
}

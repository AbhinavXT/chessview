package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhinavxt.chessview.data.puzzles.LichessImporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LichessPuzzleDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: LichessPuzzleDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        dao = db.lichessPuzzleDao()
    }

    @After fun tearDown() = db.close()

    private fun p(id: String, rating: Int, themes: String) = LichessPuzzleEntity(id, "fen", "e2e4 e7e5", rating, " $themes ")

    @Test fun insertIgnoresDuplicatesAndKeepsProgress() = runBlocking {
        dao.insertNew(listOf(p("a", 1000, "fork"), p("b", 1100, "pin")))
        dao.recordResult("a", 1, "fail", 5, 0, 10)
        dao.insertNew(listOf(p("a", 1000, "fork"), p("c", 1200, "forkAttack")))
        assertEquals(3, dao.count())
        assertEquals(1, dao.byId("a")!!.attempts)
    }

    @Test fun pickNewMatchesWholeThemeTagRatingWindowAndExclusions() = runBlocking {
        dao.insertNew(listOf(p("a", 1000, "fork short"), p("b", 1100, "forkAttack"), p("c", 2000, "fork")))
        assertEquals("a", dao.pickNew("fork", 900, 1500, listOf("zzz"))!!.id)
        assertNull(dao.pickNew("fork", 900, 1500, listOf("a")))
        assertEquals("c", dao.pickNew("fork", 0, 3000, listOf("a"))!!.id)
        assertEquals(2, dao.countUnattempted("fork"))
        assertNotNull(dao.pickNew("fork", 900, 1500, emptyList()))
    }

    @Test fun resultsDueReviewsAndThemeRows() = runBlocking {
        dao.insertNew(listOf(p("a", 1000, "fork"), p("b", 1000, "pin"), p("c", 1000, "pin")))
        dao.recordResult("a", 1, "fail", 5, 0, 100)
        dao.recordResult("b", 0, "solved", 5, 1, 100)
        assertEquals(emptyList<String>(), dao.dueReviews(50, 5).map { it.id })
        assertEquals(listOf("a"), dao.dueReviews(100, 5).map { it.id }) // solved-first-time never returns
        assertEquals(0, dao.observeDueCount(50).first())
        assertEquals(1, dao.observeDueCount(100).first()) // same rule as dueReviews
        assertNull(dao.pickNew("fork", 0, 3000, emptyList()))
        val rows = dao.observeAttempted().first()
        assertEquals(setOf(ThemeRow(" fork ", 1, 1), ThemeRow(" pin ", 1, 0)), rows.toSet())
    }

    @Test fun importsBundledAssetFast() = runBlocking {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val t0 = System.nanoTime()
        var ver: String? = null
        fun importer() = LichessImporter(dao, { ctx.assets.open("lichess_puzzles.csv") }, { ver }, { ver = it })
        val n = importer().import()
        val ms = (System.nanoTime() - t0) / 1_000_000
        android.util.Log.i("LichessImporterTest", "imported $n in $ms ms")
        assertTrue("import took $ms ms", ms < 10_000)
        assertEquals(n, dao.count())
        assertEquals(n, importer().import())
        assertEquals(n, dao.count())
    }
}

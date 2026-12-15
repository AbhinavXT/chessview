package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class LichessImporterTest {
    private val csv = """
        #lichess-puzzles 2026-12-02 5
        id,fen,moves,rating,themes
        a,f1,e2e4 e7e5,400,fork short
        b,f2,e2e4 e7e5,500,mate
        c,f3,e2e4 e7e5,600,pin long

        d,f4,e2e4 e7e5,700,skewer
        e,f5,e2e4 e7e5,800,fork middlegame
    """.trimIndent()

    private val store = LinkedHashMap<String, LichessPuzzleEntity>()
    private var inserts = 0

    @Suppress("UNCHECKED_CAST")
    private val dao: LichessPuzzleDao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(LichessPuzzleDao::class.java)) { _, m, args ->
        when (m.name) {
            "insertNew" -> { inserts++; (args[0] as List<LichessPuzzleEntity>).forEach { store.putIfAbsent(it.id, it) }; null }
            "count" -> store.size
            else -> error(m.name)
        }
    } as LichessPuzzleDao

    @Test fun importsInBatchesPadsThemesAndIsIdempotent() = runBlocking {
        val progress = ArrayList<Int>()
        val imp = LichessImporter(dao, { csv.byteInputStream() }, batchSize = 2)
        assertEquals(5, imp.import { r, _ -> progress += r })
        assertEquals(listOf(2, 4, 5), progress)
        assertEquals(" fork short ", store["a"]!!.themes)
        assertEquals(800, store["e"]!!.rating)
        val n = inserts
        assertEquals(5, imp.import())
        assertEquals(n, inserts) // already complete: nothing re-read
        store.remove("c") // interrupted: resumes without duplicates
        assertEquals(5, imp.import())
        assertEquals(5, store.size)
    }
}

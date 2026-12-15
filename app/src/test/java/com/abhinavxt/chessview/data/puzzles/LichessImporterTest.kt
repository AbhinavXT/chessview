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
    private var ver: String? = null
    private fun importer(text: String = csv, batch: Int = 2) =
        LichessImporter(dao, { text.byteInputStream() }, { ver }, { ver = it }, batchSize = batch)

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
        val imp = importer()
        assertEquals(5, imp.import { r, _ -> progress += r })
        assertEquals(listOf(2, 4, 5), progress)
        assertEquals(" fork short ", store["a"]!!.themes)
        assertEquals(800, store["e"]!!.rating)
        val n = inserts
        assertEquals(5, imp.import())
        assertEquals(n, inserts) // same version: nothing re-read
        ver = null; store.remove("c") // interrupted (no version saved): resumes without duplicates
        assertEquals(5, imp.import())
        assertEquals(5, store.size)
    }

    @Test fun newVersionAddsRowsAndKeepsOldOnes() = runBlocking {
        importer().import()
        val v2 = csv.replace("2026-12-02", "2026-12-09").replace("e,f5", "z,f9")
        assertEquals(5, importer(v2).import())
        assertEquals(6, store.size)
        assertEquals("#lichess-puzzles 2026-12-09 5", ver)
    }

    @Test fun skipsMalformedLines() = runBlocking {
        val text = "#h 3\ncols\na,f,m,400,t\nshort,f,m,400\nb,f,m,xx,t\nc,f,m,500,t,extra\nd,f,m,600,t"
        val imp = importer(text)
        imp.import()
        assertEquals(setOf("a", "d"), store.keys)
        assertEquals(3, imp.skipped)
    }

    @Test(expected = IllegalStateException::class) fun missingHeaderFailsFast() {
        runBlocking { importer("a,f,m,400,t\nb,f,m,500,t").import() }
    }
}

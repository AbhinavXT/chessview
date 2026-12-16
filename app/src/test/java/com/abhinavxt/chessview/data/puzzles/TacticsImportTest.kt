package com.abhinavxt.chessview.data.puzzles

import com.abhinavxt.chessview.data.database.LichessPuzzleDao
import com.abhinavxt.chessview.data.database.LichessPuzzleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class TacticsImportTest {
    @Test fun runsTheImporterOncePerInstance() = runBlocking {
        var opened = 0
        val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(LichessPuzzleDao::class.java)) { _, m, _ ->
            if (m.name == "insertNew") null else error(m.name)
        } as LichessPuzzleDao
        val csv = "#lichess-puzzles 2026-12-02 1\nid,fen,moves,rating,themes\na,f,e2e4 e7e5,400,fork\n"
        val imp = TacticsImport(LichessImporter(dao, { opened++; csv.byteInputStream() }, { null }, {}), CoroutineScope(Dispatchers.IO))
        imp.start(); imp.start()
        imp.state.first { it is TacticsImportState.Done }
        imp.start()
        assertEquals(1, opened)
    }

    @Test fun cancellationResetsToARetryableState() = runBlocking {
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(LichessPuzzleDao::class.java)) { _, m, _ -> error(m.name) } as LichessPuzzleDao
        val imp0 = LichessImporter(dao, { started.complete(Unit); kotlinx.coroutines.runBlocking { kotlinx.coroutines.awaitCancellation() } }, { null }, {})
        val job = kotlinx.coroutines.SupervisorJob()
        val imp = TacticsImport(imp0, CoroutineScope(Dispatchers.IO + job))
        imp.start(); started.await()
        job.cancel(); job.join()
        imp.state.first { it == TacticsImportState.Idle }
        Unit
    }
}

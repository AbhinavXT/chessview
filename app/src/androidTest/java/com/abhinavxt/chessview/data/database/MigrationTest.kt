package com.abhinavxt.chessview.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun migrate2To3KeepsDataAndAddsPuzzles() {
        helper.createDatabase("migration-test", 2).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1','8/8/8/8/8/8/8/K6k w - - 0 1'," +
                    "'2im2im',1200,'win','opp',1180,'checkmated',85.5,NULL,'https://api.chess.com/pub/player/2im2im/games/2023/11',1700000100)",
            )
            execSQL(
                "INSERT INTO ply_analysis VALUES (1,1,'rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1','e2e4','e4',30,NULL,'e7e5','e7e5 g1f3',18,'best')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate("migration-test", 3, true)
        db.query("SELECT whiteUsername, whiteAccuracy FROM games WHERE id = 1").use {
            it.moveToFirst(); assertEquals("2im2im", it.getString(0)); assertEquals(85.5, it.getDouble(1), 0.0)
        }
        db.query("SELECT move, cp, depth, classification FROM ply_analysis WHERE gameId = 1 AND ply = 1").use {
            it.moveToFirst(); assertEquals("e2e4", it.getString(0)); assertEquals(30, it.getInt(1))
            assertEquals(18, it.getInt(2)); assertEquals("best", it.getString(3))
        }
        db.execSQL(
            "INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,0,0,NULL,NULL,0,1700000200)",
        )
        db.query("SELECT COUNT(*) FROM puzzles").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test fun migrate3To4KeepsDataAndAddsPlayers() {
        helper.createDatabase("migration-test-4", 3).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL(
                "INSERT INTO ply_analysis VALUES (1,1,'fen','e2e4','e4',30,NULL,'e7e5','e7e5 g1f3',18,'best')",
            )
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,0,0,NULL,NULL,0,1700000200)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-4", 4, true)
        for (t in listOf("games", "ply_analysis", "puzzles")) {
            db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst(); assertEquals(t, 1, it.getInt(0)) }
        }
        db.query("SELECT COUNT(*) FROM players").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.execSQL("INSERT INTO players VALUES ('hikaru', 1)")
        db.query("SELECT COUNT(*) FROM players").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test fun migrate4To5KeepsDataAndAddsLichessPuzzles() {
        helper.createDatabase("migration-test-5", 4).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,0,0,NULL,NULL,0,1700000200)")
            execSQL("INSERT INTO players VALUES ('hikaru', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-5", 5, true)
        for (t in listOf("games", "puzzles", "players")) {
            db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst(); assertEquals(t, 1, it.getInt(0)) }
        }
        db.query("SELECT COUNT(*) FROM lichess_puzzles").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.execSQL("INSERT INTO lichess_puzzles VALUES ('a','fen','e2e4 e7e5',400,' fork ',0,0,NULL,NULL,0,0)")
        db.query("SELECT COUNT(*) FROM lichess_puzzles").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test fun migrate5To6KeepsDataAndAddsColumnsWithDefaults() {
        helper.createDatabase("migration-test-6", 5).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL("INSERT INTO ply_analysis VALUES (1,1,'fen','e2e4','e4',30,NULL,'e7e5','e7e5 g1f3',18,'BEST')")
            execSQL("INSERT INTO game_analysis VALUES (1,'Stockfish',16,1700000300)")
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,3,2,'FAILED',1700000250,2,1700000900)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-6", 6, true)
        db.query("SELECT cp, depth, classification, cp2, mate2, secondMove FROM ply_analysis").use {
            it.moveToFirst(); assertEquals(30, it.getInt(0)); assertEquals(18, it.getInt(1)); assertEquals("BEST", it.getString(2))
            for (c in 3..5) assertEquals(true, it.isNull(c))
        }
        db.query("SELECT depth, completedAt, classifierVersion FROM game_analysis").use {
            it.moveToFirst(); assertEquals(16, it.getInt(0)); assertEquals(1700000300L, it.getLong(1)); assertEquals(1, it.getInt(2))
        }
        db.query("SELECT attempts, failures, lastResult, box, dueAt, kind, phase FROM puzzles").use {
            it.moveToFirst(); assertEquals(3, it.getInt(0)); assertEquals(2, it.getInt(1)); assertEquals("FAILED", it.getString(2))
            assertEquals(2, it.getInt(3)); assertEquals(1700000900L, it.getLong(4)); assertEquals(true, it.isNull(5)); assertEquals(true, it.isNull(6))
        }
    }

    @Test fun migrate6To7KeepsPuzzlesAndAddsNullCauseAndReason() {
        helper.createDatabase("migration-test-7", 6).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,3,2,'FAILED',1700000250,2,1700000900,'FORK','MIDDLEGAME')")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-7", 7, true)
        db.query("SELECT attempts, failures, lastResult, box, dueAt, kind, phase, cause, myReason FROM puzzles").use {
            it.moveToFirst(); assertEquals(3, it.getInt(0)); assertEquals(2, it.getInt(1)); assertEquals("FAILED", it.getString(2))
            assertEquals(2, it.getInt(3)); assertEquals(1700000900L, it.getLong(4)); assertEquals("FORK", it.getString(5)); assertEquals("MIDDLEGAME", it.getString(6))
            assertEquals(true, it.isNull(7)); assertEquals(true, it.isNull(8))
        }
    }

    @Test fun migrate7To8KeepsDataAndAddsLessonTables() {
        helper.createDatabase("migration-test-8", 7).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,3,2,'FAILED',1700000250,2,1700000900,'FORK','MIDDLEGAME','HUNG_PIECE','CARELESS')")
            execSQL("INSERT INTO players VALUES ('hikaru', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-8", 8, true)
        for (t in listOf("games", "puzzles", "players")) {
            db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst(); assertEquals(t, 1, it.getInt(0)) }
        }
        for (t in listOf("lesson_focus", "lesson_results")) {
            db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst(); assertEquals(t, 0, it.getInt(0)) }
        }
        db.execSQL("INSERT INTO lesson_focus VALUES ('2im2im','NO_HANGING',1700000000,1,NULL)")
        db.execSQL("INSERT INTO lesson_results VALUES (1,'NO_HANGING',1,1,0,'23|0|Rd3 hung','msg',1,1700000000)")
        db.execSQL("DELETE FROM games WHERE id = 1")
        db.query("SELECT COUNT(*) FROM lesson_results").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test fun migrate8To9KeepsPuzzleProgressAndAddsM16Tables() {
        helper.createDatabase("migration-test-9", 8).apply {
            execSQL(
                "INSERT INTO games VALUES (1,'https://www.chess.com/game/live/1','1. e4 e5',1700000000,'rapid','600','chess',1," +
                    "'start','end','2im2im',1200,'win','opp',1180,'checkmated',NULL,NULL,'arch',1700000100)",
            )
            execSQL("INSERT INTO puzzles VALUES (1,1,'fen','e2e4','blunder',0.3,'d2d4','d2d4','d2d4 d7d5',1700000200,3,2,'FAILED',1700000250,2,1700000900,'FORK','MIDDLEGAME','HUNG_PIECE','CARELESS')")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-9", 9, true)
        db.query("SELECT attempts, failures, lastResult, box, dueAt FROM puzzles").use {
            it.moveToFirst(); assertEquals(3, it.getInt(0)); assertEquals(2, it.getInt(1)); assertEquals("FAILED", it.getString(2))
            assertEquals(2, it.getInt(3)); assertEquals(1700000900L, it.getLong(4))
        }
        for (t in listOf("opening_cards", "woodpecker_cycles")) {
            db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst(); assertEquals(t, 0, it.getInt(0)) }
        }
    }
}

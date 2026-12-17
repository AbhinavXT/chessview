package com.abhinavxt.chessview.data.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [GameEntity::class, ArchiveEntity::class, PlyAnalysisEntity::class, GameAnalysisEntity::class, PuzzleEntity::class, PlayerEntity::class, LichessPuzzleEntity::class, LessonFocusEntity::class, LessonResultEntity::class, OpeningCardEntity::class, WoodpeckerCycleEntity::class],
    version = 9,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun analysisDao(): AnalysisDao
    abstract fun puzzleDao(): PuzzleDao
    abstract fun playerDao(): PlayerDao
    abstract fun lichessPuzzleDao(): LichessPuzzleDao
    abstract fun lessonDao(): LessonDao
    abstract fun openingCardDao(): OpeningCardDao
    abstract fun woodpeckerDao(): WoodpeckerDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "chessview.db").build()
    }
}

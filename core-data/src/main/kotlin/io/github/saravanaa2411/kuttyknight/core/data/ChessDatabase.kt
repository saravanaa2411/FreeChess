package io.github.saravanaa2411.kuttyknight.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGameDao
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGameEntity
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgressDao
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgressEntity
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzlePlayerEntity
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleProgressDao
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleProgressEntity
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleSessionEntity
import io.github.saravanaa2411.kuttyknight.core.data.review.GameReviewDao
import io.github.saravanaa2411.kuttyknight.core.data.review.GameReviewEntity
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPlyEntity

/**
 * The local database. It never leaves the phone.
 *
 * The schema of every version is in `core-data/schemas`, so a later version can migrate.
 * Add a migration before you raise [VERSION].
 */
@Database(
    entities = [
        SavedGameEntity::class,
        GameReviewEntity::class,
        ReviewPlyEntity::class,
        PuzzlePlayerEntity::class,
        PuzzleProgressEntity::class,
        PuzzleSessionEntity::class,
        OpeningProgressEntity::class,
    ],
    version = ChessDatabase.VERSION,
)
abstract class ChessDatabase : RoomDatabase() {

    abstract fun savedGameDao(): SavedGameDao

    abstract fun gameReviewDao(): GameReviewDao

    abstract fun puzzleProgressDao(): PuzzleProgressDao

    abstract fun openingProgressDao(): OpeningProgressDao

    companion object {
        /** The schema version. Raise it together with a migration. */
        const val VERSION: Int = 9

        private const val NAME = "chessteacher.db"

        /** Opens the database of this app. */
        fun create(context: Context): ChessDatabase =
            Room.databaseBuilder(context.applicationContext, ChessDatabase::class.java, NAME)
                .addMigrations(*ChessMigrations.ALL)
                .build()
    }
}

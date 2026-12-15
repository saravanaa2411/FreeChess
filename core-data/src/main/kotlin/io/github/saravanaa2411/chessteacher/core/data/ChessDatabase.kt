package io.github.saravanaa2411.chessteacher.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGameDao
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGameEntity

/**
 * The local database. It never leaves the phone.
 *
 * The schema of every version is in `core-data/schemas`, so a later version can migrate.
 * Add a migration before you raise [VERSION].
 */
@Database(entities = [SavedGameEntity::class], version = ChessDatabase.VERSION)
abstract class ChessDatabase : RoomDatabase() {

    abstract fun savedGameDao(): SavedGameDao

    companion object {
        /** The schema version. Raise it together with a migration. */
        const val VERSION: Int = 2

        private const val NAME = "chessteacher.db"

        /** Opens the database of this app. */
        fun create(context: Context): ChessDatabase =
            Room.databaseBuilder(context.applicationContext, ChessDatabase::class.java, NAME)
                .addMigrations(*ChessMigrations.ALL)
                .build()
    }
}

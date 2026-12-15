package io.github.saravanaa2411.chessteacher.core.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** The database migrations, one for each version step. */
object ChessMigrations {

    /** Version 2 adds the bot id to a saved game. Old games keep a null bot id. */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE saved_games ADD COLUMN bot_id TEXT")
        }
    }

    /** Every migration, in order. */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}

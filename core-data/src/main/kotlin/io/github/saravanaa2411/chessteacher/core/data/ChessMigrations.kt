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

    /** Version 3 adds game reviews and their plies. Old saved games stay as they are. */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `game_reviews` (" +
                    "`game_id` INTEGER NOT NULL, `speed` TEXT NOT NULL, " +
                    "`move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                    "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, " +
                    "`completed` INTEGER NOT NULL, PRIMARY KEY(`game_id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `review_plies` (" +
                    "`game_id` INTEGER NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                    "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                    "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `ply`))",
            )
        }
    }

    /** Every migration, in order. */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}

package io.github.saravanaa2411.kuttyknight.core.data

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

    /**
     * Version 4 stores one review per game and speed, so a game can have a Quick, a Normal
     * and a Deep review. A review made before keeps its own speed.
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `game_reviews_new` (" +
                    "`game_id` INTEGER NOT NULL, `speed` TEXT NOT NULL, " +
                    "`move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                    "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, " +
                    "`completed` INTEGER NOT NULL, PRIMARY KEY(`game_id`, `speed`))",
            )
            db.execSQL(
                "INSERT INTO `game_reviews_new` (`game_id`, `speed`, `move_count`, `plies_done`, " +
                    "`nodes_per_second`, `updated_at`, `completed`) SELECT `game_id`, `speed`, " +
                    "`move_count`, `plies_done`, `nodes_per_second`, `updated_at`, `completed` " +
                    "FROM `game_reviews`",
            )
            db.execSQL("DROP TABLE `game_reviews`")
            db.execSQL("ALTER TABLE `game_reviews_new` RENAME TO `game_reviews`")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `review_plies_new` (" +
                    "`game_id` INTEGER NOT NULL, `speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, " +
                    "`fen` TEXT NOT NULL, `played_move` TEXT NOT NULL, `best_move` TEXT, " +
                    "`score_before` TEXT, `score_after` TEXT, `label` TEXT, " +
                    "PRIMARY KEY(`game_id`, `speed`, `ply`))",
            )
            db.execSQL(
                "INSERT INTO `review_plies_new` (`game_id`, `speed`, `ply`, `fen`, `played_move`, " +
                    "`best_move`, `score_before`, `score_after`, `label`) SELECT p.`game_id`, " +
                    "COALESCE(r.`speed`, 'normal'), p.`ply`, p.`fen`, p.`played_move`, " +
                    "p.`best_move`, p.`score_before`, p.`score_after`, p.`label` " +
                    "FROM `review_plies` p LEFT JOIN `game_reviews` r ON r.`game_id` = p.`game_id`",
            )
            db.execSQL("DROP TABLE `review_plies`")
            db.execSQL("ALTER TABLE `review_plies_new` RENAME TO `review_plies`")
        }
    }

    /**
     * Version 5 adds imported games: the human color and the level can be empty, and the
     * imported flag marks a game that came from a file. Old games keep their values.
     */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `saved_games_new` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                    "`pgn` TEXT NOT NULL, `fen` TEXT NOT NULL, `human_color` TEXT, " +
                    "`level` INTEGER, `result` TEXT NOT NULL, `title` TEXT, `bot_id` TEXT, " +
                    "`imported` INTEGER NOT NULL DEFAULT 0)",
            )
            db.execSQL(
                "INSERT INTO `saved_games_new` (`id`, `started_at`, `updated_at`, `pgn`, `fen`, " +
                    "`human_color`, `level`, `result`, `title`, `bot_id`, `imported`) " +
                    "SELECT `id`, `started_at`, `updated_at`, `pgn`, `fen`, `human_color`, " +
                    "`level`, `result`, `title`, `bot_id`, 0 FROM `saved_games`",
            )
            db.execSQL("DROP TABLE `saved_games`")
            db.execSQL("ALTER TABLE `saved_games_new` RENAME TO `saved_games`")
        }
    }

    /**
     * Version 6 adds the puzzle rating and puzzle progress tables. The tables live in the
     * main database, so a puzzle data update keeps them. Saved games and reviews stay.
     */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `puzzle_player` (" +
                    "`id` INTEGER NOT NULL, `rating` INTEGER NOT NULL, " +
                    "`rated_attempts` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `puzzle_progress` (" +
                    "`puzzle_id` TEXT NOT NULL, `attempts` INTEGER NOT NULL, " +
                    "`solved` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                    "`streak` INTEGER NOT NULL, `last_attempt_at` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`puzzle_id`))",
            )
        }
    }

    /**
     * Version 7 adds the global solve streak and the current puzzle attempt. Old puzzle
     * players keep their rating and attempts, with streak 0. Games and reviews stay.
     */
    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `puzzle_player` ADD COLUMN `streak` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `puzzle_player` ADD COLUMN `best_streak` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `puzzle_session` (" +
                    "`id` INTEGER NOT NULL, `puzzle_id` TEXT NOT NULL, " +
                    "`failed` INTEGER NOT NULL, `hinted` INTEGER NOT NULL, " +
                    "`finished` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

    /**
     * Version 8 adds the daily streak to the player and keys the puzzle attempts by mode, so
     * normal, theme and daily puzzles keep separate unfinished state. An old attempt becomes
     * the normal mode attempt with its failed and hinted flags. Old ratings, streaks,
     * games and reviews stay.
     */
    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `puzzle_player` ADD COLUMN `daily_streak` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `puzzle_player` ADD COLUMN `daily_best_streak` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `puzzle_player` ADD COLUMN `daily_last_day` INTEGER")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `puzzle_session_new` (" +
                    "`mode` TEXT NOT NULL, `puzzle_id` TEXT NOT NULL, `theme` TEXT, " +
                    "`failed` INTEGER NOT NULL, `hinted` INTEGER NOT NULL, " +
                    "`finished` INTEGER NOT NULL, `solved` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`mode`))",
            )
            db.execSQL(
                "INSERT INTO `puzzle_session_new` (`mode`, `puzzle_id`, `theme`, `failed`, " +
                    "`hinted`, `finished`, `solved`) SELECT 'normal', `puzzle_id`, NULL, " +
                    "`failed`, `hinted`, `finished`, 0 FROM `puzzle_session`",
            )
            db.execSQL("DROP TABLE `puzzle_session`")
            db.execSQL("ALTER TABLE `puzzle_session_new` RENAME TO `puzzle_session`")
        }
    }

    /**
     * Version 9 adds the opening trainer progress table. Old games, reviews and puzzle
     * progress stay as they are.
     */
    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `opening_progress` (" +
                    "`line_id` TEXT NOT NULL, `stage` INTEGER NOT NULL, " +
                    "`due_day` INTEGER NOT NULL, `last_day` INTEGER NOT NULL, " +
                    "`remembered_count` INTEGER NOT NULL, `missed_count` INTEGER NOT NULL, " +
                    "`learned` INTEGER NOT NULL, PRIMARY KEY(`line_id`))",
            )
        }
    }

    /**
     * Version 10 adds mistake puzzles from my own reviewed games and their progress.
     * Old games, reviews, puzzle progress and opening progress stay as they are.
     */
    val MIGRATION_9_10: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `mistake_puzzles` (" +
                    "`id` TEXT NOT NULL, `game_id` INTEGER NOT NULL, `ply` INTEGER NOT NULL, " +
                    "`fen` TEXT NOT NULL, `played_move` TEXT NOT NULL, `played_san` TEXT NOT NULL, " +
                    "`best_move` TEXT, `accepted_moves` TEXT NOT NULL, `check_state` TEXT NOT NULL, " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`game_id`) REFERENCES `saved_games`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_mistake_puzzles_game_id` " +
                    "ON `mistake_puzzles` (`game_id`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `mistake_progress` (" +
                    "`mistake_id` TEXT NOT NULL, `stage` INTEGER NOT NULL, " +
                    "`due_day` INTEGER NOT NULL, `last_day` INTEGER NOT NULL, " +
                    "`solved_count` INTEGER NOT NULL, `missed_count` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`mistake_id`), FOREIGN KEY(`mistake_id`) REFERENCES `mistake_puzzles`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }

    /** Every migration, in order. */
    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
    )
}

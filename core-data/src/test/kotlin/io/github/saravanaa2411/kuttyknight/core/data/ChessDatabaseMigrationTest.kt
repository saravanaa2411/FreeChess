package io.github.saravanaa2411.kuttyknight.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.RoomGameRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.RoomMistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningSchedule
import io.github.saravanaa2411.kuttyknight.core.data.opening.RoomOpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleMode
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzlePlayer
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.RoomPuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.data.review.RoomReviewRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The moves to the current database version keep the old games and reviews. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChessDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // A short file name: Robolectric puts it under a long temp folder path on Windows.
    private val name = "m.db"

    @Before
    fun removeOldFile() {
        context.deleteDatabase(name)
    }

    @After
    fun removeFile() {
        context.deleteDatabase(name)
    }

    @Test
    fun anOldGameWithoutABotIdStillLoadsAfterTheMigration() = runBlocking {
        createVersion1Database()
        val database = openCurrent()
        val repository = RoomGameRepository(database.savedGameDao())

        val game = repository.game(1L)!!

        assertEquals(1, game.moveCount)
        assertEquals(Color.WHITE, game.humanColor)
        assertEquals(5, game.level)
        assertEquals(GameOutcome.ONGOING, game.outcome)
        assertNull("An old game has no bot id", game.botId)
        database.close()
    }

    @Test
    fun aNewGameAfterTheMigrationStoresTheBotId() = runBlocking {
        createVersion1Database()
        val database = openCurrent()
        val repository = RoomGameRepository(database.savedGameDao())
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")

        val id = repository.save(
            null,
            GameRecord(
                startedAt = 300L,
                pgn = game.toPgn(),
                fen = game.toFen(),
                humanColor = Color.WHITE,
                level = 2,
                outcome = GameOutcome.ONGOING,
                botId = "nora",
            ),
        )

        assertEquals("nora", repository.game(id)!!.botId)
        assertEquals(1, repository.game(id)!!.moveCount)
        database.close()
    }

    @Test
    fun aVersion2GameKeepsItsBotIdAfterTheMigration() = runBlocking {
        createVersion2Database()
        val database = openCurrent()
        val repository = RoomGameRepository(database.savedGameDao())

        val game = repository.game(1L)!!

        assertEquals(1, game.moveCount)
        assertEquals(Color.WHITE, game.humanColor)
        assertEquals(5, game.level)
        assertEquals(GameOutcome.WHITE_WINS, game.outcome)
        assertEquals("nora", game.botId)
        database.close()
    }

    @Test
    fun reviewsSaveAndLoadAfterTheMigrationFromVersion2() = runBlocking {
        createVersion2Database()
        val database = openCurrent()
        val reviewRepository = RoomReviewRepository(database.gameReviewDao())

        reviewRepository.saveMeta(
            gameId = 1L,
            speed = "normal",
            moveCount = 1,
            pliesDone = 1,
            nodesPerSecond = 120_000L,
            completed = true,
        )
        reviewRepository.savePly(
            ReviewPly(
                gameId = 1L,
                speed = "normal",
                ply = 1,
                fen = GameState.START_FEN,
                playedMove = "e2e4",
                bestMove = "e2e4",
                scoreBefore = ReviewScore(isMate = false, value = 35),
                scoreAfter = ReviewScore(isMate = true, value = 3),
                label = "Good",
            ),
        )

        val review = reviewRepository.load(1L, "normal")!!
        assertTrue(review.completed)
        assertEquals("normal", review.speed)
        assertEquals(1, review.moveCount)
        assertEquals(1, review.pliesDone)
        assertEquals(120_000L, review.nodesPerSecond)
        val ply = review.plies.single()
        assertEquals(GameState.START_FEN, ply.fen)
        assertEquals("e2e4", ply.playedMove)
        assertEquals("e2e4", ply.bestMove)
        assertEquals(ReviewScore(isMate = false, value = 35), ply.scoreBefore)
        assertEquals(ReviewScore(isMate = true, value = 3), ply.scoreAfter)
        assertEquals("Good", ply.label)
        assertEquals(120_000L, reviewRepository.latestNodesPerSecond())
        database.close()
    }

    @Test
    fun reviewTablesExistAfterTheMigrationFromVersion1() = runBlocking {
        createVersion1Database()
        val database = openCurrent()
        val reviewRepository = RoomReviewRepository(database.gameReviewDao())

        reviewRepository.saveMeta(1L, "quick", 1, 0, null, completed = false)

        assertEquals("quick", reviewRepository.load(1L, "quick")!!.speed)
        database.close()
    }

    @Test
    fun aVersion3ReviewKeepsItsSpeedAndMoreSpeedsCanBeAdded() = runBlocking {
        createVersion3Database()
        val database = openCurrent()
        val reviewRepository = RoomReviewRepository(database.gameReviewDao())

        val normal = reviewRepository.load(1L, "normal")!!
        assertTrue(normal.completed)
        assertEquals(1, normal.moveCount)
        assertEquals(1, normal.pliesDone)
        assertEquals(120_000L, normal.nodesPerSecond)
        val ply = normal.plies.single()
        assertEquals("normal", ply.speed)
        assertEquals("e2e4", ply.playedMove)
        assertEquals("e2e4", ply.bestMove)
        assertEquals(ReviewScore(isMate = false, value = 35), ply.scoreBefore)
        assertEquals(ReviewScore(isMate = true, value = 3), ply.scoreAfter)
        assertEquals("good", ply.label)

        // A second review of the same game at another speed sits beside the old one.
        reviewRepository.saveMeta(1L, "quick", 1, 1, 90_000L, completed = true)
        reviewRepository.savePly(
            ReviewPly(
                gameId = 1L,
                speed = "quick",
                ply = 1,
                fen = GameState.START_FEN,
                playedMove = "e2e4",
                bestMove = "e2e4",
                scoreBefore = ReviewScore(isMate = false, value = 20),
                scoreAfter = ReviewScore(isMate = false, value = 15),
                label = "best",
            ),
        )

        val all = reviewRepository.list(1L).associateBy { it.speed }
        assertEquals(setOf("normal", "quick"), all.keys)
        assertEquals("good", all.getValue("normal").plies.single().label)
        assertEquals("best", all.getValue("quick").plies.single().label)
        assertEquals("normal", all.getValue("normal").plies.single().speed)
        assertEquals("quick", all.getValue("quick").plies.single().speed)

        reviewRepository.delete(1L, "normal")
        assertEquals(listOf("quick"), reviewRepository.list(1L).map { it.speed })
        database.close()
    }

    @Test
    fun version4SurvivesImport() = runBlocking {
        createVersion4Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val reviews = RoomReviewRepository(database.gameReviewDao())

        val game = games.game(1L)!!
        assertEquals(1, game.moveCount)
        assertEquals(Color.WHITE, game.humanColor)
        assertEquals(5, game.level)
        assertEquals(GameOutcome.ONGOING, game.outcome)
        assertEquals("nora", game.botId)
        assertEquals(false, game.imported)

        val review = reviews.load(1L, "normal")!!
        assertTrue(review.completed)
        assertEquals(1, review.pliesDone)
        assertEquals("e2e4", review.plies.single().playedMove)
        assertEquals("good", review.plies.single().label)

        // An imported game goes in beside the unfinished game and leaves it alone.
        val importedPgn = "[White \"Alice\"]\n[Black \"Bob\"]\n\n1. d4 d5 *\n"
        val importedState = GameState.fromPgn(importedPgn)!!
        val importedId = games.importGame(
            GameRecord(
                startedAt = 300L,
                pgn = importedPgn,
                fen = importedState.toFen(),
                humanColor = null,
                level = null,
                outcome = GameOutcome.NO_RESULT,
                imported = true,
            ),
        )

        assertEquals(1L, games.unfinished()!!.id)
        assertEquals(GameOutcome.ONGOING, games.game(1L)!!.outcome)
        val imported = games.game(importedId)!!
        assertEquals(true, imported.imported)
        assertNull(imported.humanColor)
        assertNull(imported.level)
        assertEquals(GameOutcome.NO_RESULT, imported.outcome)
        assertEquals("Alice", imported.whiteName)
        assertEquals("Bob", imported.blackName)
        assertEquals(2, imported.moveCount)
        database.close()
    }

    @Test
    fun version5KeepsSavedGamesReviewsAndAddsPuzzleProgress() = runBlocking {
        createVersion5Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val reviews = RoomReviewRepository(database.gameReviewDao())
        val progress: PuzzleProgressRepository = RoomPuzzleProgressRepository(database.puzzleProgressDao())

        val game = games.game(1L)!!
        assertEquals(1, game.moveCount)
        assertEquals(Color.WHITE, game.humanColor)
        assertEquals(5, game.level)
        assertEquals(GameOutcome.ONGOING, game.outcome)
        assertEquals("nora", game.botId)
        assertEquals(false, game.imported)

        val review = reviews.load(1L, "normal")!!
        assertTrue(review.completed)
        assertEquals(1, review.pliesDone)
        assertEquals("e2e4", review.plies.single().playedMove)
        assertEquals("good", review.plies.single().label)

        assertEquals(800, progress.player().rating)
        assertNull(progress.progress("abc"))
        progress.startSession("abc")
        val outcome = progress.recordSolve("abc", puzzleRating = 800)!!
        assertEquals(840, outcome.ratingAfter)
        assertEquals(1, outcome.progress.attempts)
        assertEquals(1, outcome.progress.solved)
        assertEquals(0, outcome.progress.failed)
        assertEquals(1, outcome.progress.streak)
        assertEquals(840, progress.player().rating)
        database.close()
    }

    @Test
    fun version6KeepsGamesReviewsAndPuzzleProgressAndAddsTheStreak() = runBlocking {
        createVersion6Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val reviews = RoomReviewRepository(database.gameReviewDao())
        val progress: PuzzleProgressRepository = RoomPuzzleProgressRepository(database.puzzleProgressDao())

        val game = games.game(1L)!!
        assertEquals(1, game.moveCount)
        assertEquals("nora", game.botId)
        val review = reviews.load(1L, "normal")!!
        assertEquals("good", review.plies.single().label)

        // The old rating, attempts and progress rows stay; the streaks start at 0.
        assertEquals(PuzzlePlayer(rating = 900, ratedAttempts = 5, streak = 0, bestStreak = 0), progress.player())
        val old = progress.progress("old")!!
        assertEquals(2, old.attempts)
        assertEquals(1, old.solved)
        assertEquals(1, old.failed)
        assertNull(progress.session())

        // The new streak and session work on the migrated database.
        progress.startSession("new")
        val outcome = progress.recordSolve("new", puzzleRating = 900)!!
        assertEquals(940, outcome.ratingAfter)
        assertEquals(1, outcome.player.streak)
        assertEquals(1, outcome.player.bestStreak)
        assertEquals(6, outcome.player.ratedAttempts)
        assertTrue(progress.session()!!.finished)
        database.close()
    }

    @Test
    fun version7KeepsPuzzleProgressAndAddsModesAndDailyStreak() = runBlocking {
        createVersion7Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val progress: PuzzleProgressRepository = RoomPuzzleProgressRepository(database.puzzleProgressDao())

        val game = games.game(1L)!!
        assertEquals(1, game.moveCount)
        assertEquals("nora", game.botId)

        // The old rating, streaks and progress stay; the daily streak starts at 0.
        val player = progress.player()
        assertEquals(900, player.rating)
        assertEquals(5, player.ratedAttempts)
        assertEquals(2, player.streak)
        assertEquals(4, player.bestStreak)
        assertEquals(0, player.dailyStreak)
        assertEquals(0, player.dailyBestStreak)
        assertNull(player.dailyLastDay)
        val old = progress.progress("old")!!
        assertEquals(2, old.attempts)
        assertEquals(1, old.solved)

        // The old single attempt becomes the normal mode attempt with its failed flag.
        val normal = progress.session(PuzzleMode.NORMAL)!!
        assertEquals("open", normal.puzzleId)
        assertEquals(true, normal.failed)
        assertEquals(false, normal.hinted)
        assertEquals(false, normal.finished)
        assertNull(progress.session(PuzzleMode.THEME))
        assertNull(progress.session(PuzzleMode.DAILY))

        // Mode sessions and the daily streak work on the migrated database.
        progress.startSession("t1", PuzzleMode.THEME, theme = "pin")
        assertEquals("pin", progress.session(PuzzleMode.THEME)!!.theme)
        progress.startSession("d1", PuzzleMode.DAILY)
        val daily = progress.recordSolve("d1", 900, PuzzleMode.DAILY)!!
        assertEquals(900, daily.ratingAfter)
        assertEquals(1, progress.player().dailyStreak)
        assertEquals(900, progress.player().rating)
        assertEquals(5, progress.player().ratedAttempts)
        // The failed normal attempt stays and is not rated again.
        assertEquals(false, progress.recordSolve("open", 900, PuzzleMode.NORMAL)!!.ratingCounted)
        assertEquals(900, progress.player().rating)
        database.close()
    }

    /** Writes a database as version 7 of the app left it: the schema of schema file 7. */
    @Test
    fun version8KeepsGamesAndPuzzlesAndAddsOpeningProgress() = runBlocking {
        createVersion8Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val progress: PuzzleProgressRepository = RoomPuzzleProgressRepository(database.puzzleProgressDao())
        val opening = RoomOpeningProgressRepository(
            dao = database.openingProgressDao(),
            clock = { 100L * RoomOpeningProgressRepository.MILLIS_PER_DAY },
        )

        // Old games and puzzle progress stay.
        val game = games.game(1L)!!
        assertEquals(1, game.moveCount)
        assertEquals("nora", game.botId)
        val player = progress.player()
        assertEquals(900, player.rating)
        assertEquals(5, player.ratedAttempts)
        assertEquals(2, player.streak)
        assertEquals(4, player.bestStreak)
        assertEquals(0, player.dailyStreak)
        val session = progress.session(PuzzleMode.NORMAL)!!
        assertEquals("open", session.puzzleId)
        assertTrue(session.failed)

        // The new opening progress table starts empty and works after the migration.
        assertTrue(opening.all().isEmpty())
        assertTrue(OpeningSchedule.isDue(null, opening.today()))
        val saved = opening.record("italian", remembered = true)
        assertEquals(101L, saved.dueDay)
        assertTrue(saved.learned)
        assertEquals(saved, opening.all().single())
        database.close()
    }

    @Test
    fun version9KeepsEverythingAndAddsMistakePuzzles() = runBlocking {
        createVersion9Database()
        val database = openCurrent()
        val games = RoomGameRepository(database.savedGameDao())
        val reviews = RoomReviewRepository(database.gameReviewDao())
        val puzzleProgress = RoomPuzzleProgressRepository(database.puzzleProgressDao())
        val opening = RoomOpeningProgressRepository(database.openingProgressDao())
        val mistakes = RoomMistakeRepository(
            database.mistakePuzzleDao(),
            clock = { 100L * RoomMistakeRepository.MILLIS_PER_DAY },
        )

        // Old games, reviews, puzzle rating and opening progress stay.
        val game = games.game(1L)!!
        assertEquals(2, game.moveCount)
        assertEquals(Color.WHITE, game.humanColor)
        assertEquals("nora", game.botId)
        val review = reviews.load(1L, "normal")!!
        assertTrue(review.completed)
        assertEquals("blunder", review.plies.single().label)
        assertEquals("a2a3", review.plies.single().playedMove)
        assertEquals(900, puzzleProgress.player().rating)
        assertEquals(101L, opening.all().single().dueDay)

        // New mistake tables start empty, then find the old review's mistake and keep progress.
        assertTrue(mistakes.all().isEmpty())
        assertEquals(1, mistakes.syncCandidates())
        val pending = mistakes.pending().single()
        assertEquals(1L, pending.gameId)
        assertEquals("a3", pending.playedSan)
        mistakes.saveAccepted(pending.id, listOf("d2d4"), "d2d4")
        assertEquals("d2d4", mistakes.accepted().single().bestMove)
        val progress = mistakes.record(pending.id, solved = true)
        assertEquals(101L, progress.dueDay)
        assertEquals(progress, mistakes.progress(pending.id))

        // Deleting the game deletes its mistake puzzles and their progress.
        games.delete(1L)
        assertTrue(mistakes.all().isEmpty())
        assertTrue(mistakes.allProgress().isEmpty())
        database.close()
    }

    /** Writes a database as version 9 of the app left it: the schema of schema file 9. */
    private fun createVersion9Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("a2a3")
        game.makeMoveUci("e7e5")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT, `level` INTEGER, `result` TEXT NOT NULL, " +
                "`title` TEXT, `bot_id` TEXT, `imported` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_player` (`id` INTEGER NOT NULL, " +
                "`rating` INTEGER NOT NULL, `rated_attempts` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL DEFAULT 0, `best_streak` INTEGER NOT NULL DEFAULT 0, " +
                "`daily_streak` INTEGER NOT NULL DEFAULT 0, " +
                "`daily_best_streak` INTEGER NOT NULL DEFAULT 0, `daily_last_day` INTEGER, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_progress` (`puzzle_id` TEXT NOT NULL, " +
                "`attempts` INTEGER NOT NULL, `solved` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL, `last_attempt_at` INTEGER NOT NULL, PRIMARY KEY(`puzzle_id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_session` (`mode` TEXT NOT NULL, " +
                "`puzzle_id` TEXT NOT NULL, `theme` TEXT, `failed` INTEGER NOT NULL, " +
                "`hinted` INTEGER NOT NULL, `finished` INTEGER NOT NULL, " +
                "`solved` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`mode`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `opening_progress` (`line_id` TEXT NOT NULL, " +
                "`stage` INTEGER NOT NULL, `due_day` INTEGER NOT NULL, `last_day` INTEGER NOT NULL, " +
                "`remembered_count` INTEGER NOT NULL, `missed_count` INTEGER NOT NULL, " +
                "`learned` INTEGER NOT NULL, PRIMARY KEY(`line_id`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '204fd2e3926f99ae4f3c84a866923851')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, " +
                "title, bot_id, imported) VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora', 0)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL(
            "INSERT INTO game_reviews (game_id, speed, move_count, plies_done, nodes_per_second, " +
                "updated_at, completed) VALUES (1, 'normal', 2, 2, 50000, 200, 1)",
        )
        db.execSQL(
            "INSERT INTO review_plies (game_id, speed, ply, fen, played_move, best_move, score_before, " +
                "score_after, label) VALUES (1, 'normal', 1, ?, 'a2a3', 'd2d4', 'cp 0', 'cp -300', 'blunder')",
            arrayOf(GameState.START_FEN),
        )
        db.execSQL("INSERT INTO puzzle_player (id, rating, rated_attempts, streak, best_streak) VALUES (0, 900, 5, 2, 4)")
        db.execSQL(
            "INSERT INTO opening_progress (line_id, stage, due_day, last_day, remembered_count, " +
                "missed_count, learned) VALUES ('italian', 1, 101, 100, 1, 0, 1)",
        )
        db.version = 9
        db.close()
    }

    /** Writes a database as version 8 of the app left it: the schema of schema file 8. */
    private fun createVersion8Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT, `level` INTEGER, `result` TEXT NOT NULL, " +
                "`title` TEXT, `bot_id` TEXT, `imported` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_player` (`id` INTEGER NOT NULL, " +
                "`rating` INTEGER NOT NULL, `rated_attempts` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL DEFAULT 0, `best_streak` INTEGER NOT NULL DEFAULT 0, " +
                "`daily_streak` INTEGER NOT NULL DEFAULT 0, " +
                "`daily_best_streak` INTEGER NOT NULL DEFAULT 0, `daily_last_day` INTEGER, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_progress` (`puzzle_id` TEXT NOT NULL, " +
                "`attempts` INTEGER NOT NULL, `solved` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL, `last_attempt_at` INTEGER NOT NULL, PRIMARY KEY(`puzzle_id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_session` (`mode` TEXT NOT NULL, " +
                "`puzzle_id` TEXT NOT NULL, `theme` TEXT, `failed` INTEGER NOT NULL, " +
                "`hinted` INTEGER NOT NULL, `finished` INTEGER NOT NULL, " +
                "`solved` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`mode`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '64a5cc7b40e69a00d8c6fdda807c81a3')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, " +
                "title, bot_id, imported) VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora', 0)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL(
            "INSERT INTO puzzle_player (id, rating, rated_attempts, streak, best_streak) " +
                "VALUES (0, 900, 5, 2, 4)",
        )
        db.execSQL(
            "INSERT INTO puzzle_session (mode, puzzle_id, theme, failed, hinted, finished, solved) " +
                "VALUES ('normal', 'open', NULL, 1, 0, 0, 0)",
        )
        db.version = 8
        db.close()
    }

    private fun createVersion7Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT, `level` INTEGER, `result` TEXT NOT NULL, " +
                "`title` TEXT, `bot_id` TEXT, `imported` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_player` (`id` INTEGER NOT NULL, " +
                "`rating` INTEGER NOT NULL, `rated_attempts` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL DEFAULT 0, `best_streak` INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_progress` (`puzzle_id` TEXT NOT NULL, " +
                "`attempts` INTEGER NOT NULL, `solved` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL, `last_attempt_at` INTEGER NOT NULL, PRIMARY KEY(`puzzle_id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_session` (`id` INTEGER NOT NULL, " +
                "`puzzle_id` TEXT NOT NULL, `failed` INTEGER NOT NULL, `hinted` INTEGER NOT NULL, " +
                "`finished` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '2910ee9e0d27921d0660eca283d63ec3')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, " +
                "title, bot_id, imported) VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora', 0)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL("INSERT INTO puzzle_player (id, rating, rated_attempts, streak, best_streak) VALUES (0, 900, 5, 2, 4)")
        db.execSQL(
            "INSERT INTO puzzle_progress (puzzle_id, attempts, solved, failed, streak, last_attempt_at) " +
                "VALUES ('old', 2, 1, 1, 0, 500)",
        )
        db.execSQL(
            "INSERT INTO puzzle_session (id, puzzle_id, failed, hinted, finished) " +
                "VALUES (0, 'open', 1, 0, 0)",
        )
        db.version = 7
        db.close()
    }

    /** Writes a database as version 6 of the app left it: the schema of schema file 6. */
    private fun createVersion6Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT, `level` INTEGER, `result` TEXT NOT NULL, " +
                "`title` TEXT, `bot_id` TEXT, `imported` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_player` (`id` INTEGER NOT NULL, " +
                "`rating` INTEGER NOT NULL, `rated_attempts` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `puzzle_progress` (`puzzle_id` TEXT NOT NULL, " +
                "`attempts` INTEGER NOT NULL, `solved` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                "`streak` INTEGER NOT NULL, `last_attempt_at` INTEGER NOT NULL, PRIMARY KEY(`puzzle_id`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '4519e144aa3d9620d3d8d70bb26d441f')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, " +
                "title, bot_id, imported) VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora', 0)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL(
            "INSERT INTO game_reviews (game_id, speed, move_count, plies_done, nodes_per_second, " +
                "updated_at, completed) VALUES (1, 'normal', 1, 1, 50000, 200, 1)",
        )
        db.execSQL(
            "INSERT INTO review_plies (game_id, speed, ply, fen, played_move, best_move, score_before, " +
                "score_after, label) VALUES (1, 'normal', 1, ?, 'e2e4', 'e2e4', 'cp 35', 'cp 30', 'good')",
            arrayOf(GameState.START_FEN),
        )
        db.execSQL("INSERT INTO puzzle_player (id, rating, rated_attempts) VALUES (0, 900, 5)")
        db.execSQL(
            "INSERT INTO puzzle_progress (puzzle_id, attempts, solved, failed, streak, last_attempt_at) " +
                "VALUES ('old', 2, 1, 1, 0, 500)",
        )
        db.version = 6
        db.close()
    }

    /** Writes a database as version 5 of the app left it: the schema of schema file 5. */
    private fun createVersion5Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT, `level` INTEGER, `result` TEXT NOT NULL, " +
                "`title` TEXT, `bot_id` TEXT, `imported` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '42a585fea2087f796c64bd54c6419f21')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, " +
                "title, bot_id, imported) VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora', 0)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL(
            "INSERT INTO game_reviews (game_id, speed, move_count, plies_done, nodes_per_second, " +
                "updated_at, completed) VALUES (1, 'normal', 1, 1, 50000, 200, 1)",
        )
        db.execSQL(
            "INSERT INTO review_plies (game_id, speed, ply, fen, played_move, best_move, score_before, " +
                "score_after, label) VALUES (1, 'normal', 1, ?, 'e2e4', 'e2e4', 'cp 35', 'cp 30', 'good')",
            arrayOf(GameState.START_FEN),
        )
        db.version = 5
        db.close()
    }

    /** Writes a database as version 4 of the app left it: the schema of schema file 4. */
    private fun createVersion4Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT NOT NULL, `level` INTEGER NOT NULL, " +
                "`result` TEXT NOT NULL, `title` TEXT, `bot_id` TEXT)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`, `speed`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, " +
                "`played_move` TEXT NOT NULL, `best_move` TEXT, `score_before` TEXT, " +
                "`score_after` TEXT, `label` TEXT, PRIMARY KEY(`game_id`, `speed`, `ply`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, 'eda86038b0f74c55abec4bbb10b48610')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, title, bot_id) " +
                "VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL, 'nora')",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.execSQL(
            "INSERT INTO game_reviews (game_id, speed, move_count, plies_done, nodes_per_second, " +
                "updated_at, completed) VALUES (1, 'normal', 1, 1, 50000, 200, 1)",
        )
        db.execSQL(
            "INSERT INTO review_plies (game_id, speed, ply, fen, played_move, best_move, score_before, " +
                "score_after, label) VALUES (1, 'normal', 1, ?, 'e2e4', 'e2e4', 'cp 35', 'cp 30', 'good')",
            arrayOf(GameState.START_FEN),
        )
        db.version = 4
        db.close()
    }

    private fun openCurrent(): ChessDatabase =
        Room.databaseBuilder(context, ChessDatabase::class.java, name)
            .addMigrations(*ChessMigrations.ALL)
            .allowMainThreadQueries()
            .build()

    /** Writes a database as version 1 of the app left it: the schema of schema file 1. */
    private fun createVersion1Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT NOT NULL, `level` INTEGER NOT NULL, " +
                "`result` TEXT NOT NULL, `title` TEXT)",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '7f62e27386b9e661061bf2b5d2f14e3d')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, title) " +
                "VALUES (100, 200, ?, ?, 'white', 5, 'ongoing', NULL)",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.version = 1
        db.close()
    }

    /** Writes a database as version 3 of the app left it: one review per game, keyed by game. */
    private fun createVersion3Database() {
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT NOT NULL, `level` INTEGER NOT NULL, " +
                "`result` TEXT NOT NULL, `title` TEXT, `bot_id` TEXT)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_reviews` (`game_id` INTEGER NOT NULL, " +
                "`speed` TEXT NOT NULL, `move_count` INTEGER NOT NULL, `plies_done` INTEGER NOT NULL, " +
                "`nodes_per_second` INTEGER, `updated_at` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                "PRIMARY KEY(`game_id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `review_plies` (`game_id` INTEGER NOT NULL, " +
                "`ply` INTEGER NOT NULL, `fen` TEXT NOT NULL, `played_move` TEXT NOT NULL, " +
                "`best_move` TEXT, `score_before` TEXT, `score_after` TEXT, `label` TEXT, " +
                "PRIMARY KEY(`game_id`, `ply`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '5f47f5327518342b6d77b0a68c24eb0c')",
        )
        db.execSQL(
            "INSERT INTO game_reviews (game_id, speed, move_count, plies_done, nodes_per_second, " +
                "updated_at, completed) VALUES (1, 'normal', 1, 1, 120000, 200, 1)",
        )
        db.execSQL(
            "INSERT INTO review_plies (game_id, ply, fen, played_move, best_move, score_before, " +
                "score_after, label) VALUES (1, 1, ?, 'e2e4', 'e2e4', 'cp 35', 'mate 3', 'good')",
            arrayOf(GameState.START_FEN),
        )
        db.version = 3
        db.close()
    }

    /** Writes a database as version 2 of the app left it: the schema of schema file 2. */
    private fun createVersion2Database() {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`started_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pgn` TEXT NOT NULL, " +
                "`fen` TEXT NOT NULL, `human_color` TEXT NOT NULL, `level` INTEGER NOT NULL, " +
                "`result` TEXT NOT NULL, `title` TEXT, `bot_id` TEXT)",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, 'a3eb1de3837fd6cb701fbbd199c115fa')",
        )
        db.execSQL(
            "INSERT INTO saved_games (started_at, updated_at, pgn, fen, human_color, level, result, title, bot_id) " +
                "VALUES (100, 200, ?, ?, 'white', 5, '1-0', NULL, 'nora')",
            arrayOf(game.toPgn(), game.toFen()),
        )
        db.version = 2
        db.close()
    }
}

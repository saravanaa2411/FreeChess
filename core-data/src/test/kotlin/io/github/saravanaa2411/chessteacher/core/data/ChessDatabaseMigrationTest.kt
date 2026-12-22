package io.github.saravanaa2411.chessteacher.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.game.RoomGameRepository
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import io.github.saravanaa2411.chessteacher.core.data.review.RoomReviewRepository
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

/** The moves to database version 3 keep the old games. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChessDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"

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
                ply = 1,
                fen = GameState.START_FEN,
                playedMove = "e2e4",
                bestMove = "e2e4",
                scoreBefore = ReviewScore(isMate = false, value = 35),
                scoreAfter = ReviewScore(isMate = true, value = 3),
                label = "Good",
            ),
        )

        val review = reviewRepository.load(1L)!!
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

        assertEquals("quick", reviewRepository.load(1L)!!.speed)
        database.close()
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

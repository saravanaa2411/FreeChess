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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The move from database version 1 to version 2 keeps the old games. */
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
}

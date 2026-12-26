package io.github.saravanaa2411.kuttyknight.core.data.game

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The repository on a real in-memory Room database, on the JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomGameRepositoryTest {

    private lateinit var database: ChessDatabase
    private lateinit var dao: SavedGameDao
    private lateinit var repository: RoomGameRepository
    private var now = 1_000L

    @Before
    fun openDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.savedGameDao()
        repository = RoomGameRepository(dao, clock = { now })
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    // A small game: 1. e4 e5 2. Nf3
    private fun record(
        pgnMoves: List<String> = listOf("e2e4", "e7e5", "g1f3"),
        outcome: GameOutcome = GameOutcome.ONGOING,
        startedAt: Long = 100L,
    ): GameRecord {
        val game = GameState.startPosition()
        for (move in pgnMoves) game.makeMoveUci(move)
        return GameRecord(
            startedAt = startedAt,
            pgn = game.toPgn(),
            fen = game.toFen(),
            humanColor = Color.WHITE,
            level = 5,
            outcome = outcome,
        )
    }

    @Test
    fun aSavedGameComesBackWithItsPositionAndMoves() = runBlocking {
        val id = repository.save(null, record())

        val saved = repository.game(id)!!

        assertEquals(3, saved.moveCount)
        assertEquals(Color.WHITE, saved.humanColor)
        assertEquals(5, saved.level)
        assertEquals(GameOutcome.ONGOING, saved.outcome)
        assertEquals(GameState.startPosition().let { it.makeMoveUci("e2e4"); it.makeMoveUci("e7e5"); it.makeMoveUci("g1f3"); it.toFen() }, saved.fen)
        assertNull(saved.resultText)
    }

    @Test
    fun theUnfinishedGameIsTheOneToResume() = runBlocking {
        repository.save(null, record())

        val unfinished = repository.unfinished()!!

        assertEquals(3, unfinished.moveCount)
        assertEquals(GameOutcome.ONGOING, unfinished.outcome)
    }

    @Test
    fun aNewGameAbandonsTheOldOneAndKeepsItInTheList() = runBlocking {
        val first = repository.save(null, record(startedAt = 100L))
        now = 2_000L
        val second = repository.save(null, record(pgnMoves = emptyList(), startedAt = 200L))

        val games = games()
        assertEquals(2, games.size)
        assertEquals(second, games[0].id)
        assertEquals(first, games[1].id)
        assertEquals(GameOutcome.ONGOING, games[0].outcome)
        assertEquals(GameOutcome.ABANDONED, games[1].outcome)
        assertEquals(second, repository.unfinished()!!.id)
    }

    @Test
    fun onlyOneGameIsUnfinished() = runBlocking {
        repository.save(null, record(startedAt = 100L))
        repository.save(null, record(startedAt = 200L))
        repository.save(null, record(startedAt = 300L))

        assertEquals(1, games().count { it.outcome == GameOutcome.ONGOING })
    }

    @Test
    fun theListIsNewestFirst() = runBlocking {
        repository.save(null, record(startedAt = 100L))
        repository.save(null, record(startedAt = 300L))
        repository.save(null, record(startedAt = 200L))

        val starts = games().map { it.startedAt }

        assertEquals(listOf(300L, 200L, 100L), starts)
    }

    @Test
    fun aSaveWithAnIdUpdatesTheSameRow() = runBlocking {
        val id = repository.save(null, record())
        now = 5_000L

        repository.save(id, record(pgnMoves = listOf("e2e4"), outcome = GameOutcome.WHITE_WINS))

        val games = games()
        assertEquals(1, games.size)
        val updated = games[0]
        assertEquals(1, updated.moveCount)
        assertEquals(GameOutcome.WHITE_WINS, updated.outcome)
        assertEquals("White wins", updated.resultText)
        assertEquals(5_000L, updated.updatedAt)
    }

    @Test
    fun aFinishedGameIsNotUnfinishedAnyMore() = runBlocking {
        val id = repository.save(null, record())
        repository.save(id, record(outcome = GameOutcome.BLACK_WINS))

        assertNull(repository.unfinished())
        assertEquals(1, games().size)
    }

    @Test
    fun aDeletedGameIsGone() = runBlocking {
        val first = repository.save(null, record(startedAt = 100L))
        repository.save(null, record(startedAt = 200L))

        repository.delete(first)

        val games = games()
        assertEquals(1, games.size)
        assertNull(repository.game(first))
    }

    @Test
    fun aCorruptRowIsSkippedAndTheRestStillLoad() = runBlocking {
        // The good game goes in through the repository.
        repository.save(null, record(startedAt = 100L))
        // The bad rows go in as they are, as a broken file would leave them.
        val base = dao.all().first()
        dao.insert(base.copy(id = 0, pgn = "not a pgn at all", startedAt = 200L))
        dao.insert(base.copy(id = 0, fen = "broken fen", startedAt = 300L))
        dao.insert(base.copy(id = 0, humanColor = "green", startedAt = 400L))
        dao.insert(base.copy(id = 0, result = "??", startedAt = 500L))
        dao.insert(base.copy(id = 0, level = 99, startedAt = 600L))

        val games = games()

        // The four broken rows are gone. The row with a strange level is only pulled into range.
        assertEquals(2, games.size)
        assertTrue(games.all { it.moveCount == 3 })
        assertEquals(20, games[0].level)
        assertEquals(3, repository.unfinished()!!.moveCount)
    }

    @Test
    fun aSavedGameKeepsItsBotId() = runBlocking {
        val id = repository.save(null, record().copy(botId = "toby"))

        assertEquals("toby", repository.game(id)!!.botId)
        assertEquals("toby", games().single().botId)
    }

    @Test
    fun aGameWithoutABotIdHasNoBot() = runBlocking {
        val id = repository.save(null, record())
        assertNull(repository.game(id)!!.botId)

        // A blank id counts as no bot.
        val blank = dao.byId(id)!!.copy(id = 0, botId = "  ", startedAt = 200L)
        dao.insert(blank)

        assertEquals(2, games().size)
        assertTrue(games().all { it.botId == null })
    }

    @Test
    fun aResignedGameIsStoredAsAWinForTheOtherSide() = runBlocking {
        val id = repository.save(null, record())
        val record = record(outcome = GameOutcome.ONGOING.afterResign(Color.WHITE))

        repository.save(id, record)

        assertEquals(GameOutcome.BLACK_WINS, repository.game(id)!!.outcome)
    }

    @Test
    fun anImportedGameNeverReplacesTheUnfinishedGame() = runBlocking {
        val ongoing = repository.save(null, record(startedAt = 100L))
        val importedPgn = """
            [White "Alice"]
            [Black "Bob"]

            1. d4 d5 *
        """.trimIndent()
        val importedGame = GameState.fromPgn(importedPgn)!!

        val importedId = repository.importGame(
            GameRecord(
                startedAt = 500L,
                pgn = importedPgn,
                fen = importedGame.toFen(),
                humanColor = null,
                level = null,
                outcome = GameOutcome.NO_RESULT,
                imported = true,
            ),
        )

        val unfinished = repository.unfinished()!!
        assertEquals(ongoing, unfinished.id)
        assertEquals(GameOutcome.ONGOING, unfinished.outcome)
        assertEquals(2, games().size)

        val imported = repository.game(importedId)!!
        assertEquals(true, imported.imported)
        assertNull(imported.humanColor)
        assertNull(imported.level)
        assertEquals(GameOutcome.NO_RESULT, imported.outcome)
        assertEquals("*", imported.outcome.pgnToken)
        assertEquals("No result", imported.resultText)
        assertEquals("Alice", imported.whiteName)
        assertEquals("Bob", imported.blackName)
        assertEquals(2, imported.moveCount)
    }

    @Test
    fun anImportedGameWithResultOneZeroIsFinishedButStillNotUnfinished() = runBlocking {
        repository.importGame(
            record(pgnMoves = listOf("e2e4", "e7e5"), outcome = GameOutcome.WHITE_WINS).copy(
                humanColor = null,
                level = null,
                imported = true,
            ),
        )

        val imported = games().single()

        assertTrue(imported.imported)
        assertEquals(GameOutcome.WHITE_WINS, imported.outcome)
        assertNull(repository.unfinished())
        assertNull(imported.humanColor)
        assertNull(imported.level)
    }

    private suspend fun games(): List<SavedGame> = withTimeout(5_000) {
        repository.observeGames().first()
    }
}

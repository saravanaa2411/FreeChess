package io.github.saravanaa2411.kuttyknight.core.data.mistake

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.RoomGameRepository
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

/** Candidate extraction, deepest review, own moves only, dedupe, cascade delete and schedule. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMistakeRepositoryTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var database: ChessDatabase
    private lateinit var games: RoomGameRepository
    private lateinit var reviews: RoomReviewRepository
    private lateinit var mistakes: RoomMistakeRepository
    private val dayMillis = 86_400_000L
    private var now = 100L * 86_400_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        games = RoomGameRepository(database.savedGameDao())
        reviews = RoomReviewRepository(database.gameReviewDao())
        mistakes = RoomMistakeRepository(database.mistakePuzzleDao(), clock = { now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun pgn(vararg moves: String): String {
        val state = GameState.startPosition()
        for (move in moves) state.makeMoveUci(move)
        return state.toPgn()
    }

    private suspend fun saveGame(
        human: Color?,
        imported: Boolean,
        moves: List<String>,
    ): Long {
        val state = GameState.startPosition()
        for (move in moves) state.makeMoveUci(move)
        val pgn = state.toPgn()
        return if (imported) {
            games.importGame(
                GameRecord(
                    startedAt = 100L,
                    pgn = pgn,
                    fen = state.toFen(),
                    humanColor = null,
                    level = null,
                    outcome = GameOutcome.NO_RESULT,
                    imported = true,
                ),
            )
        } else {
            games.save(
                null,
                GameRecord(
                    startedAt = 100L,
                    pgn = pgn,
                    fen = state.toFen(),
                    humanColor = human,
                    level = 5,
                    outcome = GameOutcome.ONGOING,
                    botId = "nora",
                ),
            )
        }
    }

    private suspend fun saveReview(
        gameId: Long,
        speed: String,
        moveCount: Int,
        plies: List<Triple<Int, String, String?>>,
        gameMoves: List<String> = listOf("e2e4", "e7e5", "g1f3"),
    ) {
        reviews.saveMeta(gameId, speed, moveCount, moveCount, 100_000L, completed = true)
        for ((ply, playedMove, label) in plies) {
            val before = GameState.startPosition()
            for (index in 0 until ply - 1) before.makeMoveUci(gameMoves[index])
            val fen = before.toFen()
            reviews.savePly(
                ReviewPly(
                    gameId = gameId,
                    speed = speed,
                    ply = ply,
                    fen = fen,
                    playedMove = playedMove,
                    bestMove = "d2d4",
                    scoreBefore = ReviewScore(false, 0),
                    scoreAfter = ReviewScore(false, -300),
                    label = label,
                ),
            )
        }
    }

    @Test
    fun syncTakesOnlyMyMistakesFromTheDeepestReviewAndOncePerPosition() = runBlocking {
        val whiteGame = saveGame(Color.WHITE, imported = false, listOf("e2e4", "e7e5", "g1f3"))
        // White ply 1 is a blunder. Black ply 2 is the bot's blunder and must be skipped.
        saveReview(
            whiteGame,
            speed = "deep",
            moveCount = 3,
            plies = listOf(
                Triple(1, "e2e4", "blunder"),
                Triple(2, "e7e5", "blunder"),
                Triple(3, "g1f3", "good"),
            ),
        )
        // A duplicate game with the same start position must not add a second puzzle.
        val duplicate = saveGame(Color.WHITE, imported = false, listOf("e2e4", "e7e5"))
        saveReview(duplicate, "quick", 2, listOf(Triple(1, "e2e4", "blunder")))
        // Imported game: no human color, must be skipped.
        val imported = saveGame(null, imported = true, listOf("e2e4", "e7e5"))
        saveReview(imported, "normal", 2, listOf(Triple(1, "e2e4", "blunder")))
        // Deepest review wins: quick has a mistake at ply 1, deep has a mistake at ply 3 only.
        val deepGame = saveGame(Color.WHITE, imported = false, listOf("e2e4", "e7e5", "g1f3"))
        saveReview(deepGame, "quick", 3, listOf(Triple(1, "e2e4", "mistake")))
        saveReview(deepGame, "deep", 3, listOf(Triple(1, "e2e4", "best"), Triple(3, "g1f3", "mistake")))

        val added = mistakes.syncCandidates()

        assertEquals(2, added)
        val pending = mistakes.pending()
        assertEquals(2, pending.size)
        val start = pending.first { it.ply == 1 }
        assertEquals(whiteGame, start.gameId)
        assertEquals("e2e4", start.playedMove)
        assertEquals("e4", start.playedSan)
        val third = pending.first { it.ply == 3 }
        assertEquals(deepGame, third.gameId)
        assertEquals("g1f3", third.playedMove)
        assertEquals("Nf3", third.playedSan)
        assertTrue(pending.none { it.gameId == imported })
        assertTrue(pending.none { it.gameId == duplicate })
        // A second sync adds nothing.
        assertEquals(0, mistakes.syncCandidates())
    }

    @Test
    fun acceptedSkippedAndProgressAreSavedAndDeletingTheGameDeletesItsMistakes() = runBlocking {
        val firstGame = saveGame(Color.WHITE, imported = false, listOf("e2e4", "e7e5", "g1f3"))
        saveReview(firstGame, "normal", 3, listOf(Triple(1, "e2e4", "blunder"), Triple(3, "g1f3", "mistake")))
        val secondGame = saveGame(Color.BLACK, imported = false, listOf("e2e4", "e7e5", "g1f3"))
        saveReview(secondGame, "normal", 3, listOf(Triple(2, "e7e5", "blunder")))
        assertEquals(3, mistakes.syncCandidates())
        val pending = mistakes.pending()
        val accepted = pending.first { it.gameId == firstGame && it.ply == 1 }
        val skipped = pending.first { it.gameId == firstGame && it.ply == 3 }

        mistakes.saveAccepted(accepted.id, listOf("d2d4", "g1f3"), "d2d4")
        mistakes.saveSkipped(skipped.id)

        val afterCheck = mistakes.accepted()
        assertEquals(1, afterCheck.size)
        assertEquals(listOf("d2d4", "g1f3"), afterCheck.single().acceptedMoves)
        assertEquals("d2d4", afterCheck.single().bestMove)
        assertEquals(1, mistakes.pending().size)
        assertTrue(mistakes.pending().single().gameId == secondGame)

        val solved = mistakes.record(accepted.id, solved = true)
        assertEquals(101L, solved.dueDay)
        assertEquals(1, solved.stage)
        assertEquals(solved, mistakes.progress(accepted.id))
        val missed = mistakes.record(accepted.id, solved = false)
        assertEquals(100L, missed.dueDay)
        assertEquals(0, missed.stage)
        assertEquals(1, missed.missedCount)

        // Deleting the game deletes its mistake puzzles and their progress.
        games.delete(firstGame)
        assertNull(database.mistakePuzzleDao().puzzle(accepted.id))
        assertNull(database.mistakePuzzleDao().puzzle(skipped.id))
        assertNull(mistakes.progress(accepted.id))
        assertTrue(mistakes.accepted().isEmpty())
        assertEquals(1, mistakes.pending().size)
    }

    @Test
    fun progressSpacingWithAFakeClock() = runBlocking {
        val game = saveGame(Color.WHITE, imported = false, listOf("e2e4", "e7e5"))
        saveReview(game, "normal", 2, listOf(Triple(1, "e2e4", "mistake")))
        mistakes.syncCandidates()
        val id = mistakes.pending().single().id
        mistakes.saveAccepted(id, listOf("d2d4"), "d2d4")

        val s1 = mistakes.record(id, solved = true)
        assertEquals(101L, s1.dueDay)
        now = 101L * dayMillis
        val s2 = mistakes.record(id, solved = true)
        assertEquals(104L, s2.dueDay)
        now = 104L * dayMillis
        val s3 = mistakes.record(id, solved = true)
        assertEquals(111L, s3.dueDay)
        now = 111L * dayMillis
        val s4 = mistakes.record(id, solved = true)
        assertEquals(125L, s4.dueDay)
        now = 125L * dayMillis
        val s5 = mistakes.record(id, solved = true)
        assertEquals(139L, s5.dueDay)
    }
}

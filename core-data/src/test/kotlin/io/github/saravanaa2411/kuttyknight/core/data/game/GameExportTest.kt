package io.github.saravanaa2411.kuttyknight.core.data.game

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameExportTest {

    private fun saved(
        pgn: String,
        outcome: GameOutcome = GameOutcome.WHITE_WINS,
        humanColor: Color? = Color.WHITE,
        imported: Boolean = false,
    ): SavedGame {
        val state = GameState.fromPgn(pgn)!!
        return SavedGame(
            id = 1L,
            startedAt = 100L,
            updatedAt = 200L,
            pgn = pgn,
            fen = state.toFen(),
            humanColor = humanColor,
            level = if (imported) null else 5,
            outcome = outcome,
            title = null,
            moveCount = state.moveHistory.size,
            imported = imported,
        )
    }

    private fun playedGame(): String {
        val game = GameState.startPosition()
        game.makeMoveUci("e2e4")
        game.makeMoveUci("e7e5")
        game.makeMoveUci("g1f3")
        return game.toPgn()
    }

    /** Asserts that [pgn] contains every one of [parts]. */
    private fun containsAll(pgn: String, vararg parts: String) {
        for (part in parts) {
            assertTrue("Missing $part in:\n$pgn", pgn.contains(part))
        }
    }

    @Test
    fun botGameHasTheStandardTagsTheBotNameAndYou() {
        val game = saved(playedGame(), outcome = GameOutcome.BLACK_WINS, humanColor = Color.WHITE)

        val pgn = GameExport.exportPgn(game, botName = "Nora", date = "2026.12.26")!!

        containsAll(
            pgn,
            "[Event \"KuttyKnight\"]",
            "[Site \"?\"]",
            "[Date \"2026.12.26\"]",
            "[Round \"-\"]",
            "[White \"You\"]",
            "[Black \"Nora\"]",
            "[Result \"0-1\"]",
        )
        assertFalse("No engine comments", pgn.contains("{"))
        assertTrue("The movetext result matches the tag", pgn.trimEnd().endsWith("0-1"))
        assertNotNull(GameState.fromPgn(pgn))
    }

    @Test
    fun humanBlackPutsTheBotFirstAndYouSecond() {
        val game = saved(playedGame(), outcome = GameOutcome.WHITE_WINS, humanColor = Color.BLACK)

        val pgn = GameExport.exportPgn(game, botName = "Nora", date = "2026.12.26")!!

        containsAll(pgn, "[White \"Nora\"]", "[Black \"You\"]")
    }

    @Test
    fun noBotNameFallsBackToBot() {
        val game = saved(playedGame())

        val pgn = GameExport.exportPgn(game, botName = null, date = "2026.12.26")!!

        containsAll(pgn, "[White \"You\"]", "[Black \"Bot\"]")
    }

    @Test
    fun gameFromAFenStartGetsSetUpAndFenTags() {
        val start = "7k/P7/8/8/8/8/8/7K w - - 0 1"
        val state = GameState.fromFen(start)!!
        state.makeMoveUci("a7a8q")
        state.makeMoveUci("h8g7")
        val game = saved(state.toPgn(), outcome = GameOutcome.ONGOING, humanColor = Color.WHITE)

        val pgn = GameExport.exportPgn(game, botName = "Nora", date = "2026.12.26")!!

        containsAll(pgn, "[SetUp \"1\"]", "[FEN \"$start\"]", "a8=Q+", "[Result \"*\"]")
        val loaded = GameState.fromPgn(pgn)!!
        assertEquals(listOf("a8=Q+", "Kg7"), loaded.moveHistory)
    }

    @Test
    fun importedGameKeepsItsPlayersDateAndResult() {
        val raw = """
            [Event "Club game"]
            [White "Alice"]
            [Black "Bob"]
            [Date "2024.01.15"]
            [Result "1-0"]

            1. e4 e5 1-0
        """.trimIndent()
        val game = saved(raw, outcome = GameOutcome.WHITE_WINS, humanColor = null, imported = true)

        val pgn = GameExport.exportPgn(game, botName = null, date = "2026.12.26")!!

        containsAll(
            pgn,
            "[Event \"Club game\"]",
            "[White \"Alice\"]",
            "[Black \"Bob\"]",
            "[Date \"2024.01.15\"]",
            "[Result \"1-0\"]",
        )
        assertFalse("An imported game has no You tag", pgn.contains("You"))
    }

    @Test
    fun importedGameWithStarResultKeepsStar() {
        val raw = """
            [White "Alice"]
            [Black "Bob"]

            1. d4 d5 *
        """.trimIndent()
        val game = saved(raw, outcome = GameOutcome.NO_RESULT, humanColor = null, imported = true)

        val pgn = GameExport.exportPgn(game, botName = null, date = "2026.12.26")!!

        containsAll(pgn, "[Result \"*\"]", "[White \"Alice\"]")
        assertTrue("Star result stays in the movetext", pgn.trimEnd().endsWith("*"))
    }

    @Test
    fun formatDateUsesThePgnDateForm() {
        assertTrue(Regex("""\d{4}\.\d{2}\.\d{2}""").matches(GameExport.formatDate(1_000L)))
    }
}

package io.github.saravanaa2411.kuttyknight.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PgnImportTest {

    @Test
    fun pgnRoundTripWithFenStartAndPromotion() {
        val start = "7k/P7/8/8/8/8/8/7K w - - 0 1"
        val game = GameState.fromFen(start)!!
        assertTrue(game.makeMoveUci("a7a8q").isPlayed)
        assertTrue(game.makeMoveUci("h8g7").isPlayed)
        assertTrue(game.makeMoveUci("a8b7").isPlayed)
        val headers = mapOf(
            "Event" to "Promotion test",
            "White" to "Alice",
            "Black" to "Bob",
            "Result" to "1-0",
        )
        val pgn = game.toPgn(headers, result = "1-0")

        assertTrue(pgn.contains("[SetUp \"1\"]"), pgn)
        assertTrue(pgn.contains("[FEN \"$start\"]"), pgn)
        assertTrue(pgn.contains("a8=Q+"), pgn)
        assertTrue(pgn.contains("1. a8=Q+ Kg7 2. Qb7+ 1-0"), pgn)

        val loaded = GameState.fromPgn(pgn)!!
        assertEquals(listOf("a8=Q+", "Kg7", "Qb7+"), loaded.moveHistory)
        assertEquals(listOf("a7a8q", "h8g7", "a8b7"), loaded.uciHistory)
        assertEquals(game.toFen(), loaded.toFen())
        assertEquals("Alice", loaded.pgnHeaders["White"])
        assertEquals("Bob", loaded.pgnHeaders["Black"])
        assertEquals(pgn, loaded.toPgn(headers, result = "1-0"))
    }

    @Test
    fun plainGameRoundTripKeepsMovesAndHeaders() {
        val game = GameState.startPosition()
        for (move in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")) {
            assertTrue(game.makeMoveUci(move).isPlayed, move)
        }
        val headers = mapOf("White" to "You", "Black" to "Nora", "Result" to "1-0")
        val pgn = game.toPgn(headers, result = "1-0")
        assertFalse(pgn.contains("SetUp"))

        val loaded = GameState.fromPgn(pgn)!!

        assertEquals(game.moveHistory, loaded.moveHistory)
        assertEquals(game.toFen(), loaded.toFen())
        assertEquals("Nora", loaded.pgnHeaders["Black"])
    }

    @Test
    fun realWorldPgnWithCommentsClocksNagsVariationsBomAndWindowsEnds() {
        val pgn = "\uFEFF[Event \"Casual\"]\r\n" +
            "[White \"Alice\"]\r\n" +
            "[Black \"Bob\"]\r\n" +
            "[Result \"1-0\"]\r\n\r\n" +
            "1. e4 {[%clk 0:03:00]} e5 {[%clk 0:02:58]} 2. Nf3! (2. Bc4 Nc6) " +
            "2... Nc6? $1 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 1-0\r\n"
        val result = PgnImport.parse(pgn)

        val entry = assertIs<PgnImportResult.Games>(result).games.single()
        val valid = assertIs<PgnGameEntry.Valid>(entry)
        assertEquals("Alice", valid.summary.white)
        assertEquals("Bob", valid.summary.black)
        assertNull(valid.summary.date)
        assertEquals("1-0", valid.summary.result)
        assertEquals(10, valid.moveCount)
        assertFalse(valid.pgn.contains("{"), valid.pgn)
        assertFalse(valid.pgn.contains("("), valid.pgn)
        assertFalse(valid.pgn.contains("$1"), valid.pgn)
        assertFalse(valid.pgn.contains("Nc6?"), valid.pgn)
        assertTrue(valid.pgn.contains("[White \"Alice\"]"), valid.pgn)

        val loaded = GameState.fromPgn(valid.pgn)!!
        assertEquals(
            listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "Ba4", "Nf6", "O-O", "Be7"),
            loaded.moveHistory,
        )
    }

    @Test
    fun headerlessGameAndMissingTagsAreAccepted() {
        val result = PgnImport.parse("1. d4 d5 2. c4 e6 *")
        val valid = assertIs<PgnGameEntry.Valid>(
            assertIs<PgnImportResult.Games>(result).games.single(),
        )

        assertEquals(4, valid.moveCount)
        assertNull(valid.summary.white)
        assertNull(valid.summary.black)
        assertNull(valid.summary.date)
        assertEquals("*", valid.summary.result)
        assertNull(valid.startFen)
    }

    @Test
    fun setUpFenGameReadsItsStartPosition() {
        val start = "7k/P7/8/8/8/8/8/7K w - - 0 1"
        val pgn = "[FEN \"$start\"]\n[SetUp \"1\"]\n\n1. a8=Q+ Kg7 *\n"
        val result = PgnImport.parse(pgn)

        val valid = assertIs<PgnGameEntry.Valid>(
            assertIs<PgnImportResult.Games>(result).games.single(),
        )
        assertEquals(start, valid.startFen)
        assertEquals(2, valid.moveCount)
        assertEquals("*", valid.result)
        assertTrue(valid.pgn.contains("[SetUp \"1\"]"))
        assertTrue(valid.pgn.contains("[FEN \"$start\"]"))

        val loaded = GameState.fromPgn(valid.pgn)!!
        assertEquals(listOf("a8=Q+", "Kg7"), loaded.moveHistory)
        assertEquals(valid.finalFen, loaded.toFen())
    }

    @Test
    fun severalGamesInOneFileAreListedWithPlayersDateAndResult() {
        val pgn = """
            [Event "Game one"]
            [White "Alice"]
            [Black "Bob"]
            [Date "2024.01.15"]
            [Result "1-0"]

            1. e4 e5 1-0

            [Event "Game two"]
            [White "Carol"]
            [Date "2024.02.20"]
            [Result "0-1"]

            1. d4 d5 2. c4 0-1
        """.trimIndent()
        val result = PgnImport.parse(pgn)

        val games = assertIs<PgnImportResult.Games>(result).games
        assertEquals(2, games.size)
        val first = assertIs<PgnGameEntry.Valid>(games[0])
        val second = assertIs<PgnGameEntry.Valid>(games[1])
        assertEquals("Alice", first.summary.white)
        assertEquals("Bob", first.summary.black)
        assertEquals("2024.01.15", first.summary.date)
        assertEquals("1-0", first.summary.result)
        assertEquals(2, first.moveCount)
        assertEquals("Carol", second.summary.white)
        assertNull(second.summary.black)
        assertEquals("2024.02.20", second.summary.date)
        assertEquals("0-1", second.summary.result)
        assertEquals(3, second.moveCount)
        assertEquals(listOf("d4", "d5", "c4"), GameState.fromPgn(second.pgn)!!.moveHistory)

        // A file without tags and with two games is split at each result token.
        val headerless = assertIs<PgnImportResult.Games>(PgnImport.parse("1. e4 e5 1-0\n\n1. d4 d5 0-1"))
        assertEquals(listOf("1-0", "0-1"), headerless.games.map { it.summary.result })
        assertEquals(4, headerless.games.map { (it as PgnGameEntry.Valid).moveCount }.sum())
    }

    @Test
    fun badMoveNamesTheFirstIllegalOrUnreadableMove() {
        val illegal = assertIs<PgnImportResult.Games>(
            PgnImport.parse("1. e4 e5 2. Nf3 Nc6 3. Bb5 Qxz9 1-0"),
        )
        val error = assertIs<PgnGameEntry.Invalid>(illegal.games.single())
        val move = assertIs<PgnReadError.IllegalMove>(error.error)
        assertEquals("Qxz9", move.move)
        assertEquals(3, move.moveNumber)
        assertTrue(move.black)

        val unreadable = assertIs<PgnImportResult.Games>(
            PgnImport.parse("1. e4 e5 2. banana *"),
        )
        val bad = assertIs<PgnGameEntry.Invalid>(unreadable.games.single())
        val badMove = assertIs<PgnReadError.IllegalMove>(bad.error)
        assertEquals("banana", badMove.move)
        assertEquals(2, badMove.moveNumber)
        assertFalse(badMove.black)

        // The first bad move of a longer game is the one named.
        val later = assertIs<PgnImportResult.Games>(
            PgnImport.parse("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Qxz9 *"),
        )
        val laterMove = assertIs<PgnReadError.IllegalMove>(
            assertIs<PgnGameEntry.Invalid>(later.games.single()).error,
        )
        assertEquals(4, laterMove.moveNumber)
        assertFalse(laterMove.black)
        assertNull(GameState.fromPgn("1. e4 e5 2. banana *"))
    }

    @Test
    fun badFenAndNotPgnAreReportedAndNothingIsPartlyRead() {
        val blank = assertIs<PgnImportResult.Unreadable>(PgnImport.parse("   \n "))
        assertIs<PgnReadError.NotPgn>(blank.error)
        val commentOnly = assertIs<PgnImportResult.Unreadable>(PgnImport.parse("{just a comment}"))
        assertIs<PgnReadError.NotPgn>(commentOnly.error)

        val badFen = assertIs<PgnImportResult.Games>(
            PgnImport.parse("[FEN \"not a fen\"]\n[SetUp \"1\"]\n\n1. e4 *"),
        )
        assertIs<PgnReadError.BadFen>(
            assertIs<PgnGameEntry.Invalid>(badFen.games.single()).error,
        )

        val noKings = assertIs<PgnImportResult.Games>(
            PgnImport.parse("[FEN \"8/8/8/8/8/8/8/8 w - - 0 1\"]\n\n1. e4 *"),
        )
        assertIs<PgnReadError.BadFen>(
            assertIs<PgnGameEntry.Invalid>(noKings.games.single()).error,
        )
        assertNull(GameState.fromPgn("[FEN \"not a fen\"]\n\n1. e4 *"))
    }

    @Test
    fun aBadGameInAFileDoesNotHideTheGoodOne() {
        val pgn = """
            [White "Alice"]
            [Black "Bob"]
            [Result "1-0"]

            1. e4 e5 1-0

            [White "Carol"]
            [Black "Dave"]
            [Result "0-1"]

            1. d4 d5 2. Qxz9 0-1
        """.trimIndent()
        val games = assertIs<PgnImportResult.Games>(PgnImport.parse(pgn)).games

        assertEquals(2, games.size)
        val good = assertIs<PgnGameEntry.Valid>(games[0])
        assertEquals("Alice", good.summary.white)
        val bad = assertIs<PgnGameEntry.Invalid>(games[1])
        assertEquals("Carol", bad.summary.white)
        val move = assertIs<PgnReadError.IllegalMove>(bad.error)
        assertEquals("Qxz9", move.move)
        assertEquals(2, move.moveNumber)
        assertEquals(1, games.count { it is PgnGameEntry.Valid })
    }

    @Test
    fun resultTagIsUsedWhenTheMovetextHasNoResultToken() {
        val games = assertIs<PgnImportResult.Games>(
            PgnImport.parse("[Result \"0-1\"]\n\n1. e4 e5"),
        ).games
        val valid = assertIs<PgnGameEntry.Valid>(games.single())
        assertEquals("0-1", valid.result)
        assertTrue(valid.pgn.trimEnd().endsWith("0-1"), valid.pgn)
    }

    @Test
    fun fenValidAndInvalidPositions() {
        val valid = listOf(
            GameState.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "7k/P7/8/8/8/8/8/7K w - - 0 1",
            "4k3/8/8/8/8/8/8/3QK3 w - - 0 1",
        )
        for (fen in valid) {
            assertNotNull(GameState.fromFen(fen), fen)
            assertTrue(PgnImport.isValidFen(fen), fen)
        }
        val invalid = listOf(
            "",
            "not a fen",
            "8/8/8/8/8/8/8/8 w - - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR x KQkq - 0 1",
            "rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
        )
        for (fen in invalid) {
            assertNull(GameState.fromFen(fen), fen)
            assertFalse(PgnImport.isValidFen(fen), fen)
        }
    }

    @Test
    fun maxBytesIsOneMegabyte() {
        assertEquals(1024 * 1024, PgnImport.MAX_BYTES)
    }
}

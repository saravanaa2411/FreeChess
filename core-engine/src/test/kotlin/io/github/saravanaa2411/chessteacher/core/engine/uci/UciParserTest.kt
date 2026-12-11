package io.github.saravanaa2411.chessteacher.core.engine.uci

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UciParserTest {

    private fun sampleLines(): List<String> {
        val stream = javaClass.classLoader!!.getResourceAsStream("stockfish19_sample.txt")
        assertNotNull(stream, "Test resource stockfish19_sample.txt is missing")
        return stream.bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
    }

    /** The fixture is a full transcript. Drop the commands we sent to the engine. */
    private fun replyLines(): List<String> = sampleLines().filterNot { line ->
        line == "quit" || INPUT_COMMANDS.any { line == it || line.startsWith("$it ") }
    }

    private fun parseSample(): List<UciMessage> = replyLines().map { UciParser.parse(it) }

    private val INPUT_COMMANDS = listOf("uci", "isready", "setoption", "position", "go")

    @Test
    fun sampleFileParsesEveryLine() {
        val messages = parseSample()
        assertEquals(replyLines().size, messages.size)

        // The banner and the two "id" lines are real engine output we do not use yet.
        val unknown = messages.filterIsInstance<UciMessage.Unknown>()
        assertEquals(3, unknown.size, "Unexpected unknown lines: ${unknown.map { it.raw }}")
        assertTrue(unknown[0].raw.startsWith("Stockfish 19 by"))
        assertTrue(unknown[1].raw.startsWith("id name"))
        assertTrue(unknown[2].raw.startsWith("id author"))
    }

    @Test
    fun sampleFileHasHandshakeAndBestMoves() {
        val messages = parseSample()
        assertEquals(1, messages.filterIsInstance<UciMessage.UciOk>().size)
        assertEquals(1, messages.filterIsInstance<UciMessage.ReadyOk>().size)

        val bestMoves = messages.filterIsInstance<UciMessage.BestMove>()
        assertEquals(4, bestMoves.size)
        assertEquals("e2e4", bestMoves[0].move)
        assertEquals("e7e5", bestMoves[0].ponder)
        assertEquals("d2d4", bestMoves[1].move)
        assertEquals("a1a8", bestMoves[2].move)
        assertNull(bestMoves[2].ponder)
    }

    @Test
    fun sampleFileHasNoMoveForNone() {
        val messages = parseSample()
        val none = messages.filterIsInstance<UciMessage.BestMove>().last { it.move == null }
        assertEquals("(none)", none.raw.split(" ")[1])
    }

    @Test
    fun sampleFileHasAllOptions() {
        val options = parseSample().filterIsInstance<UciMessage.Option>().map { it.option }
        assertEquals(18, options.size)
        assertTrue(options.all { it.type != OptionType.UNKNOWN })
    }

    @Test
    fun sampleFileHasInfoString() {
        val texts = parseSample().filterIsInstance<UciMessage.InfoString>()
        assertEquals(1, texts.size)
        assertEquals("NNUE evaluation using nn-1a298aa575a0.nnue enabled", texts[0].text)
    }

    @Test
    fun readsSpinOptionWithBounds() {
        val option = parseOption("option name Threads type spin default 1 min 1 max 1024")
        assertEquals("Threads", option.name)
        assertEquals(OptionType.SPIN, option.type)
        assertEquals("1", option.default)
        assertEquals(1, option.min)
        assertEquals(1024, option.max)
    }

    @Test
    fun readsStringOptionNameWithSpaces() {
        val option = parseOption("option name UCI_Elo type spin default 1320 min 1320 max 3190")
        assertEquals("UCI_Elo", option.name)

        val withSpaces = parseOption("option name Move Overhead type spin default 10 min 0 max 5000")
        assertEquals("Move Overhead", withSpaces.name)
        assertEquals(5000, withSpaces.max)

        val file = parseOption("option name EvalFile type string default nn-1a298aa575a0.nnue")
        assertEquals(OptionType.STRING, file.type)
        assertEquals("nn-1a298aa575a0.nnue", file.default)
        assertNull(file.min)
    }

    @Test
    fun readsButtonOption() {
        val option = parseOption("option name Clear Hash type button")
        assertEquals("Clear Hash", option.name)
        assertEquals(OptionType.BUTTON, option.type)
        assertNull(option.default)
    }

    @Test
    fun readsFullInfoLine() {
        val info = parseInfo(
            "info depth 18 seldepth 27 multipv 1 score cp 42 nodes 123456 nps 987654 " +
                "hashfull 512 tbhits 3 time 1234 pv e2e4 e7e5 g1f3",
        )
        assertEquals(18, info.depth)
        assertEquals(27, info.selDepth)
        assertEquals(1, info.multipv)
        assertEquals(UciScore.Centipawns(42), info.score)
        assertEquals(123456L, info.nodes)
        assertEquals(987654L, info.nps)
        assertEquals(512, info.hashFull)
        assertEquals(3L, info.tbhits)
        assertEquals(1234L, info.timeMillis)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), info.pv)
    }

    @Test
    fun readsNegativeCentipawns() {
        val info = parseInfo("info depth 6 score cp -150 nodes 10 nps 100 time 5 pv d2d4")
        assertEquals(UciScore.Centipawns(-150), info.score)
        assertEquals(listOf("d2d4"), info.pv)
    }

    @Test
    fun readsMateScores() {
        assertEquals(
            UciScore.Mate(3),
            parseInfo("info depth 9 score mate 3 pv a1a8").score,
        )
        assertEquals(
            UciScore.Mate(-2),
            parseInfo("info depth 9 score mate -2 pv h7h8").score,
        )
    }

    @Test
    fun readsMultipvLines() {
        val lines = parseSample().filterIsInstance<UciMessage.Info>()
        val multi = lines.map { it.info }.filter { it.multipv == 2 }
        assertEquals(1, multi.size)
        assertEquals(UciScore.Centipawns(26), multi[0].score)
    }

    @Test
    fun readsBoundsFlags() {
        val lower = parseInfo("info depth 5 score cp 20 lowerbound nodes 5 pv e2e4")
        assertTrue(lower.lowerBound)
        assertFalse(lower.upperBound)

        val upper = parseInfo("info depth 5 score cp 20 upperbound")
        assertTrue(upper.upperBound)
        assertEquals(UciScore.Centipawns(20), upper.score)
    }

    @Test
    fun allowsMissingFieldsAndExtraSpaces() {
        val info = parseInfo("  info    depth   4   score   cp   12   pv   e2e4  ")
        assertEquals(4, info.depth)
        assertEquals(UciScore.Centipawns(12), info.score)
        assertEquals(listOf("e2e4"), info.pv)
        assertNull(info.nodes)

        val bare = parseInfo("info")
        assertNull(bare.depth)
        assertNull(bare.score)
        assertTrue(bare.pv.isEmpty())
    }

    @Test
    fun keepsUnknownLinesAsText() {
        val lines = listOf(
            "uccio",
            "Stockfish 19 by the Stockfish developers (see AUTHORS file)",
            "id name Stockfish 19",
            "   ",
        )
        for (line in lines) {
            val message = UciParser.parse(line)
            assertIs<UciMessage.Unknown>(message, "Line should be unknown: $line")
            assertEquals(line, message.raw)
        }
    }

    @Test
    fun malformedLinesNeverThrow() {
        val lines = listOf(
            "info depth abc score cp xyz nodes ? nps ? time ? pv",
            "info score cp",
            "info score mate",
            "info score wdl",
            "info pv",
            "option name Broken",
            "option name Broken type",
            "option type spin default 1",
            "bestmove",
            "bestmove ponder e7e5",
            "bestmove (none) ponder e7e5",
            "uci",
            "go depth 3",
            "info string",
        )
        for (line in lines) {
            val message = UciParser.parse(line)
            assertNotNull(message, "Parse returned null for: $line")
        }
    }

    @Test
    fun unreadableNumbersBecomeNull() {
        val info = parseInfo("info depth abc nodes xyz time ?? pv e2e4")
        assertNull(info.depth)
        assertNull(info.nodes)
        assertNull(info.timeMillis)
        assertEquals(listOf("e2e4"), info.pv)
    }

    @Test
    fun readsBestMoveForms() {
        assertEquals("e2e4", (UciParser.parse("bestmove e2e4") as UciMessage.BestMove).move)
        assertNull((UciParser.parse("bestmove e2e4") as UciMessage.BestMove).ponder)

        val ponder = UciParser.parse("bestmove e2e4 ponder c7c5") as UciMessage.BestMove
        assertEquals("e2e4", ponder.move)
        assertEquals("c7c5", ponder.ponder)

        val none = UciParser.parse("bestmove (none)") as UciMessage.BestMove
        assertNull(none.move)
        assertEquals("(none)", none.raw.substringAfter("bestmove").trim())
    }

    @Test
    fun readsEmptyInfoString() {
        val message = UciParser.parse("info string")
        assertIs<UciMessage.InfoString>(message)
        assertEquals("", message.text)
    }

    private fun parseOption(line: String): UciOption =
        assertIs<UciMessage.Option>(UciParser.parse(line)).option

    private fun parseInfo(line: String): UciInfo =
        assertIs<UciMessage.Info>(UciParser.parse(line)).info
}

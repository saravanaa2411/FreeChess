package io.github.saravanaa2411.chessteacher.core.engine.uci

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Checks the parser against a real transcript from Stockfish 19 on a phone.
 * The file is saved as is, with Windows line breaks.
 */
class UciRealOutputTest {

    private fun lines(): List<String> {
        val stream = javaClass.classLoader!!.getResourceAsStream("stockfish19_real.txt")
        assertNotNull(stream, "Test resource stockfish19_real.txt is missing")
        return stream.bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
    }

    private fun messages(): List<UciMessage> = lines().map { UciParser.parse(it) }

    @Test
    fun everyLineParses() {
        val all = messages()
        assertEquals(lines().size, all.size)

        // The banner and the two "id" lines are the only lines we do not read yet.
        val unknown = all.filterIsInstance<UciMessage.Unknown>().map { it.raw }
        assertEquals(
            3,
            unknown.size,
            "Unknown lines found: $unknown",
        )
        assertTrue(unknown[0].startsWith("Stockfish 19 by"))
        assertTrue(unknown[1].startsWith("id name"))
        assertTrue(unknown[2].startsWith("id author"))
    }

    @Test
    fun readsNineteenOptions() {
        val options = messages().filterIsInstance<UciMessage.Option>().map { it.option }
        assertEquals(19, options.size, "Options: ${options.map { it.name }}")
        assertTrue(options.all { it.type != OptionType.UNKNOWN }, "Bad types: $options")
    }

    @Test
    fun readsEloOption() {
        val elo = messages().filterIsInstance<UciMessage.Option>()
            .map { it.option }
            .first { it.name == "UCI_Elo" }
        assertEquals(OptionType.SPIN, elo.type)
        assertEquals(1320, elo.min)
        assertEquals(3190, elo.max)
        assertEquals("1320", elo.default)
    }

    @Test
    fun readsClearHashAsButton() {
        val clearHash = messages().filterIsInstance<UciMessage.Option>()
            .map { it.option }
            .first { it.name == "Clear Hash" }
        assertEquals(OptionType.BUTTON, clearHash.type)
    }

    @Test
    fun findsHandshake() {
        val all = messages()
        assertEquals(1, all.filterIsInstance<UciMessage.UciOk>().size)
        assertEquals(1, all.filterIsInstance<UciMessage.ReadyOk>().size)
    }

    @Test
    fun readsDepthTenLine() {
        val infos = messages().filterIsInstance<UciMessage.Info>().map { it.info }
        val deepest = infos.filter { it.depth == 10 }
        assertEquals(1, deepest.size, "Depth 10 lines: $deepest")

        val info = deepest.single()
        assertEquals(UciScore.Centipawns(31), info.score)
        assertEquals(24L, info.timeMillis)
        assertEquals(14, info.selDepth)
        assertEquals(
            listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4", "f3d4", "g8f6"),
            info.pv,
        )
        assertEquals(8, info.pv.size)
    }

    @Test
    fun lastLineIsTheBestMove() {
        val last = assertIs<UciMessage.BestMove>(messages().last())
        assertEquals("e2e4", last.move)
        assertEquals("c7c5", last.ponder)
        assertEquals("bestmove e2e4 ponder c7c5", last.raw)
    }
}

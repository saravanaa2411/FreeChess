package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StyleMoveChooserTest {

    private fun cp(uci: String, score: Int) = CandidateMove(uci, scoreCp = score, depth = 10, pv = listOf(uci))

    private fun mate(uci: String, inMoves: Int) = CandidateMove(uci, mateIn = inMoves, depth = 10, pv = listOf(uci))

    private fun features(vararg pairs: Pair<String, MoveFeatures>): Map<String, MoveFeatures> = pairs.toMap()

    private val capture = MoveFeatures(isCapture = true)
    private val check = MoveFeatures(givesCheck = true)
    private val castle = MoveFeatures(isCastle = true)
    private val quietDevelopment = MoveFeatures(isQuietDevelopingMove = true)
    private val tradeQueens = MoveFeatures(tradesQueens = true)

    private fun choose(
        candidates: List<CandidateMove>,
        features: Map<String, MoveFeatures> = emptyMap(),
        style: PlayStyle,
        maxLossCp: Int? = null,
        seed: Int = 1,
    ): String? = StyleMoveChooser.choose(candidates, features, style, maxLossCp, Random(seed))

    @Test
    fun aggressivePicksTheCaptureAmongEqualMoves() {
        val candidates = listOf(cp("e2e4", 20), cp("d2d4", 20))
        val chosen = choose(
            candidates,
            features("d2d4" to capture),
            PlayStyle.AGGRESSIVE,
        )
        assertEquals("d2d4", chosen)
    }

    @Test
    fun aggressivePicksTheCheckAmongEqualMoves() {
        val candidates = listOf(cp("e2e4", 20), cp("b2b4", 20))
        val chosen = choose(
            candidates,
            features("b2b4" to check),
            PlayStyle.AGGRESSIVE,
        )
        assertEquals("b2b4", chosen)
    }

    @Test
    fun defensivePicksCastlingAmongEqualMoves() {
        val candidates = listOf(cp("g1f3", 20), cp("e1g1", 20))
        val chosen = choose(
            candidates,
            features("g1f3" to quietDevelopment, "e1g1" to castle),
            PlayStyle.DEFENSIVE,
        )
        assertEquals("e1g1", chosen)
    }

    @Test
    fun defensivePicksQuietDevelopmentOverACapture() {
        val candidates = listOf(cp("d2d4", 20), cp("g1f3", 20))
        val chosen = choose(
            candidates,
            features("d2d4" to capture, "g1f3" to quietDevelopment),
            PlayStyle.DEFENSIVE,
        )
        assertEquals("g1f3", chosen)
    }

    @Test
    fun solidPicksQuietDevelopmentOverACapture() {
        val candidates = listOf(cp("d2d4", 20), cp("g1f3", 20))
        val chosen = choose(
            candidates,
            features("d2d4" to capture, "g1f3" to quietDevelopment),
            PlayStyle.POSITIONAL,
        )
        assertEquals("g1f3", chosen)
    }

    @Test
    fun trickyPicksACheckOverAQuietMove() {
        val candidates = listOf(cp("g1f3", 20), cp("b2b4", 20))
        val chosen = choose(
            candidates,
            features("b2b4" to check),
            PlayStyle.TACTICAL,
        )
        assertEquals("b2b4", chosen)
    }

    @Test
    fun balancedPlaysTheBestMove() {
        val candidates = listOf(cp("e2e4", 25), cp("d2d4", 25))
        val chosen = choose(
            candidates,
            features("d2d4" to capture),
            PlayStyle.BALANCED,
        )
        assertEquals("e2e4", chosen)
    }

    @Test
    fun zeroWeightsReturnTheBestMoveWhateverTheOrder() {
        val candidates = listOf(cp("d2d4", 10), cp("e2e4", 30))
        val chosen = choose(
            candidates,
            features("d2d4" to capture),
            PlayStyle.BALANCED,
        )
        assertEquals("e2e4", chosen)
    }

    @Test
    fun neverPicksAMoveOutsideMaxLossCp() {
        val candidates = listOf(cp("e2e4", 30), cp("d2d4", 25), cp("a2a3", 10))
        val features = features("d2d4" to capture, "a2a3" to capture)

        // The near capture may be picked, the far capture never.
        assertEquals("d2d4", choose(candidates, features, PlayStyle.AGGRESSIVE, maxLossCp = 5))
        // With a tighter limit even the near capture is out.
        assertEquals("e2e4", choose(candidates, features, PlayStyle.AGGRESSIVE, maxLossCp = 4))
    }

    @Test
    fun theDefaultLimitComesFromTheStyleTable() {
        val candidates = listOf(cp("e2e4", 50), cp("d2d4", 10))
        val features = features("d2d4" to capture)
        // Aggressive allows up to 30 cp. 40 cp of loss is too much.
        assertEquals("e2e4", choose(candidates, features, PlayStyle.AGGRESSIVE))
        // Positional allows up to 20 cp. 40 cp is too much too.
        assertEquals("e2e4", choose(candidates, features, PlayStyle.POSITIONAL))
    }

    @Test
    fun aMateForUsIsAlwaysPlayed() {
        val candidates = listOf(cp("d1h5", 900), mate("h5f7", 1))
        assertEquals("h5f7", choose(candidates, features("d1h5" to capture), PlayStyle.AGGRESSIVE))
    }

    @Test
    fun aMatedLineIsNeverPickedWhenTheBestIsNotMated() {
        val candidates = listOf(cp("e2e4", 0), mate("d2d4", -1))
        val chosen = choose(
            candidates,
            features("d2d4" to capture),
            PlayStyle.AGGRESSIVE,
            maxLossCp = 1_000_000,
        )
        assertEquals("e2e4", chosen)
    }

    @Test
    fun theSameSeedGivesTheSameMove() {
        // The top two style scores are close: capture at 18 and check at 14.
        val candidates = listOf(cp("d2d4", 0), cp("b2b4", -4))
        val features = features("d2d4" to capture, "b2b4" to check)
        val first = StyleMoveChooser.choose(candidates, features, PlayStyle.AGGRESSIVE, null, Random(42))
        val second = StyleMoveChooser.choose(candidates, features, PlayStyle.AGGRESSIVE, null, Random(42))
        assertEquals(first, second)
        assertTrue(first == "d2d4" || first == "b2b4")
    }

    @Test
    fun differentStylesGiveDifferentMovesOnTheSameCandidates() {
        val candidates = listOf(cp("d2d4", 20), cp("g1f3", 20))
        val features = features("d2d4" to capture, "g1f3" to quietDevelopment)
        assertEquals("d2d4", choose(candidates, features, PlayStyle.AGGRESSIVE))
        assertEquals("g1f3", choose(candidates, features, PlayStyle.DEFENSIVE))
        assertEquals("g1f3", choose(candidates, features, PlayStyle.POSITIONAL))
    }

    @Test
    fun defensiveAvoidsAQueenTradeWhenAhead() {
        val candidates = listOf(cp("d1e2", 40), cp("d1d8", 40))
        val features = features("d1d8" to tradeQueens)
        assertEquals("d1e2", choose(candidates, features, PlayStyle.DEFENSIVE))
    }

    @Test
    fun defensiveAllowsAQueenTradeWhenBehind() {
        val candidates = listOf(cp("d1e2", -40), cp("d1d8", -40))
        val features = features("d1d8" to tradeQueens)
        assertEquals("d1d8", choose(candidates, features, PlayStyle.DEFENSIVE))
    }

    @Test
    fun oneCandidateIsPlayed() {
        assertEquals("e2e4", choose(listOf(cp("e2e4", -50)), style = PlayStyle.AGGRESSIVE))
    }

    @Test
    fun noCandidatesGivesNull() {
        assertNull(choose(emptyList(), style = PlayStyle.AGGRESSIVE))
    }

    @Test
    fun aMoveWithoutFeaturesStillPlays() {
        val chosen = choose(listOf(cp("e2e4", 20), cp("d2d4", 20)), style = PlayStyle.AGGRESSIVE)
        assertTrue(chosen == "e2e4" || chosen == "d2d4")
    }
}

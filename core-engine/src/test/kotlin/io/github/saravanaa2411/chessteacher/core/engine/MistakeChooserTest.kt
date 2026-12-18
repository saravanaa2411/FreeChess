package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MistakeChooserTest {

    private fun cp(uci: String, score: Int) = CandidateMove(uci, scoreCp = score, depth = 8, pv = listOf(uci))

    private fun mate(uci: String, inMoves: Int) = CandidateMove(uci, mateIn = inMoves, depth = 8, pv = listOf(uci))

    private fun features(vararg pairs: Pair<String, MoveFeatures>): Map<String, MoveFeatures> = pairs.toMap()

    private fun profile(level: Int): MistakeProfile =
        assertNotNull(MistakeProfiles.forLevel(level), "Level $level needs a profile")

    private fun rate(profile: MistakeProfile, candidates: List<CandidateMove>, features: Map<String, MoveFeatures>): Double {
        val rng = Random(1234)
        var mistakes = 0
        repeat(2000) {
            val chosen = MistakeChooser.choose(candidates, features, profile, rng)
            if (chosen?.wasMistake == true) mistakes++
        }
        return mistakes / 2000.0
    }

    @Test
    fun mistakeRateIsCloseToTheConfiguredChanceAtLevels1To5To8() {
        val candidates = listOf(cp("e2e4", 100), cp("a2a3", 0), cp("h2h3", -100))
        val features = features(
            "e2e4" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
            "h2h3" to MoveFeatures(isPawnPush = true),
        )
        for (level in 1..8) {
            val p = profile(level)
            val measured = rate(p, candidates, features)
            assertTrue(
                abs(measured - p.mistakeChance) <= 0.04,
                "Level $level rate $measured must be near ${p.mistakeChance}",
            )
        }
    }

    @Test
    fun aMistakeIsAlwaysLegalAndInsideAllowedLossCp() {
        val candidates = listOf(
            cp("e2e4", 100),
            cp("a2a3", 20),
            cp("h2h3", -300),
            cp("b2b4", 95), // not in features: illegal
        )
        val features = features(
            "e2e4" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
            "h2h3" to MoveFeatures(isPawnPush = true),
            // b2b4 is missing on purpose
        )
        for (level in listOf(1, 5, 8)) {
            val p = profile(level)
            val rng = Random(42)
            repeat(1000) {
                val chosen = MistakeChooser.choose(candidates, features, p, rng)
                assertNotNull(chosen)
                assertTrue(chosen.move in features, "Level $level chose illegal ${chosen.move}")
                val bestScore = 100
                val score = candidates.first { it.uci == chosen.move }.strength
                assertTrue(
                    bestScore - score <= p.allowedLossCp,
                    "Level $level chose a loss of ${bestScore - score}",
                )
                if (chosen.wasMistake) {
                    assertNotNull(chosen.kind)
                    assertTrue(
                        bestScore - score >= p.minLossCp,
                        "Level $level chose a loss of ${bestScore - score} below ${p.minLossCp}",
                    )
                }
            }
        }
    }

    @Test
    fun aMoveBelowMinLossIsNeverPickedAsAMistake() {
        // Losses of 10 and 90: inside allowedLossCp of level 1 (400), below minLossCp (150).
        val candidates = listOf(cp("e2e4", 100), cp("a2a3", 90), cp("h2h3", 10))
        val features = features(
            "e2e4" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
            "h2h3" to MoveFeatures(isPawnPush = true),
        )
        val rng = Random(3)
        repeat(1000) {
            val chosen = MistakeChooser.choose(candidates, features, profile(1), rng)
            assertEquals(ChosenMove("e2e4", wasMistake = false), chosen)
        }
    }

    @Test
    fun aMoveOutsideAllowedLossIsNeverPickedAsAMistake() {
        // Only one weaker candidate, at a loss of 200. Level 8 allows only 120.
        val candidates = listOf(cp("e2e4", 100), cp("a2a3", -100))
        val features = features("e2e4" to MoveFeatures(), "a2a3" to MoveFeatures(isPawnPush = true))
        val p = profile(8)
        val rng = Random(7)
        repeat(500) {
            val chosen = MistakeChooser.choose(candidates, features, p, rng)
            assertEquals(ChosenMove("e2e4", wasMistake = false), chosen)
        }
    }

    @Test
    fun neverHangsTheQueenForNothing() {
        val features = features(
            "e2e4" to MoveFeatures(),
            "d1h5" to MoveFeatures(hangsQueen = true),
            "a2a3" to MoveFeatures(isPawnPush = true),
        )
        for (level in 1..8) {
            val p = profile(level)
            val loss = (p.minLossCp + p.allowedLossCp) / 2
            val candidates = listOf(
                cp("e2e4", 100),
                cp("d1h5", 100 - loss),
                cp("a2a3", 100 - loss),
            )
            val rng = Random(11)
            var mistakes = 0
            repeat(1000) {
                val chosen = MistakeChooser.choose(candidates, features, p, rng)
                assertTrue(chosen?.move != "d1h5", "Level $level threw the queen away")
                if (chosen?.wasMistake == true) mistakes++
            }
            assertTrue(mistakes > 0, "Level $level needs a real mistake pool")
        }
    }

    @Test
    fun neverAllowsMateInOneBelowTheTopTier() {
        val features = features(
            "e2e4" to MoveFeatures(),
            "f2f3" to MoveFeatures(isPawnPush = true, allowsMateInOne = true),
            "a2a3" to MoveFeatures(isPawnPush = true),
        )
        for (level in 2..8) {
            val p = profile(level)
            val loss = (p.minLossCp + p.allowedLossCp) / 2
            val candidates = listOf(
                cp("e2e4", 100),
                cp("f2f3", 100 - loss),
                cp("a2a3", 100 - loss),
            )
            val rng = Random(13)
            repeat(1000) {
                val chosen = MistakeChooser.choose(candidates, features, p, rng)
                assertTrue(chosen?.move != "f2f3", "Level $level allowed a mate in 1")
            }
        }
    }

    @Test
    fun theTopTierMayAllowMateInOneNowAndThen() {
        // Loss 200: inside the level 1 band 150 to 400.
        val candidates = listOf(cp("e2e4", 100), cp("f2f3", -100))
        val features = features(
            "e2e4" to MoveFeatures(),
            "f2f3" to MoveFeatures(isPawnPush = true, allowsMateInOne = true),
        )
        val rng = Random(17)
        var allowed = 0
        repeat(4000) {
            val chosen = MistakeChooser.choose(candidates, features, profile(1), rng)
            if (chosen?.move == "f2f3") allowed++
        }
        assertTrue(allowed > 0, "The top tier must allow a mate in 1 sometimes")
        assertTrue(allowed < 400, "A mate in 1 must stay rare: $allowed of 4000")
    }

    @Test
    fun noMistakeWithOneCandidateOrWhenLosingBadly() {
        val p = profile(1)
        val single = listOf(cp("e2e4", 0))
        val singleFeatures = features("e2e4" to MoveFeatures())
        val rng = Random(5)
        repeat(500) {
            assertEquals(
                ChosenMove("e2e4", wasMistake = false),
                MistakeChooser.choose(single, singleFeatures, p, rng),
            )
        }

        // Score below -600: the bot fights on.
        val losing = listOf(cp("e2e4", -650), cp("a2a3", -700))
        val losingFeatures = features("e2e4" to MoveFeatures(), "a2a3" to MoveFeatures(isPawnPush = true))
        repeat(500) {
            val chosen = MistakeChooser.choose(losing, losingFeatures, p, rng)
            assertEquals(ChosenMove("e2e4", wasMistake = false), chosen)
        }
    }

    @Test
    fun missMateInOneHappensAtTheConfiguredRateOnlyAtLevels1To4() {
        val candidates = listOf(mate("h5f7", 1), cp("d1h5", 900), cp("a2a3", 600))
        val features = features(
            "h5f7" to MoveFeatures(isCapture = true),
            "d1h5" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
        )
        for (level in listOf(1, 5, 8)) {
            val p = profile(level)
            val rng = Random(99)
            var missed = 0
            var wrongMove = 0
            repeat(2000) {
                val chosen = MistakeChooser.choose(candidates, features, p, rng)
                if (chosen?.kind == MistakeKind.MISSED_MATE) {
                    missed++
                    if (chosen.move == "h5f7") wrongMove++
                } else if (chosen?.wasMistake == true) {
                    wrongMove++
                }
            }
            assertEquals(0, wrongMove, "Level $level made a wrong kind of mistake with mate in 1")
            if (p.missMateInOneChance > 0.0) {
                val measured = missed / 2000.0
                assertTrue(
                    abs(measured - p.missMateInOneChance) <= 0.04,
                    "Level $level missed mate rate $measured must be near ${p.missMateInOneChance}",
                )
            } else {
                assertEquals(0, missed, "Level $level has no missed mate chance")
            }
        }
    }

    @Test
    fun missFreeCaptureHappensAtTheConfiguredRateOnlyAtLevels1To5() {
        val candidates = listOf(cp("d5e6", 400), cp("a2a3", 200), cp("h2h3", 100))
        val features = features(
            "d5e6" to MoveFeatures(isCapture = true),
            "a2a3" to MoveFeatures(isPawnPush = true),
            "h2h3" to MoveFeatures(isPawnPush = true),
        )
        for (level in listOf(1, 5, 6)) {
            val p = profile(level)
            val rng = Random(101)
            var missed = 0
            repeat(2000) {
                val chosen = MistakeChooser.choose(candidates, features, p, rng)
                if (chosen?.kind == MistakeKind.MISSED_FREE_CAPTURE) {
                    missed++
                    assertTrue(chosen.move != "d5e6")
                }
            }
            if (p.missFreeCaptureChance > 0.0) {
                val measured = missed / 2000.0
                assertTrue(
                    abs(measured - p.missFreeCaptureChance) <= 0.04,
                    "Level $level missed capture rate $measured must be near ${p.missFreeCaptureChance}",
                )
            } else {
                assertEquals(0, missed, "Level $level has no missed free capture chance")
            }
        }
    }

    @Test
    fun theKindMatchesTheChosenMistake() {
        val always = MistakeProfile(
            5,
            mistakeChance = 1.0,
            minLossCp = 80,
            allowedLossCp = 220,
            missMateInOneChance = 0.0,
            missFreeCaptureChance = 0.0,
        )
        val best = cp("e2e4", 100)

        val hanging = features(
            "e2e4" to MoveFeatures(),
            "b2b4" to MoveFeatures(leavesHangingPiece = true),
        )
        assertEquals(
            MistakeKind.HUNG_A_PIECE,
            MistakeChooser.choose(listOf(best, cp("b2b4", 0)), hanging, always, Random(1))?.kind,
        )

        val passive = features(
            "e2e4" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
        )
        assertEquals(
            MistakeKind.PASSIVE_MOVE,
            MistakeChooser.choose(listOf(best, cp("a2a3", 0)), passive, always, Random(1))?.kind,
        )

        val tactic = features(
            "e2e4" to MoveFeatures(),
            "d2d4" to MoveFeatures(isCapture = true),
        )
        assertEquals(
            MistakeKind.MISSED_TACTIC,
            MistakeChooser.choose(listOf(best, cp("d2d4", 0)), tactic, always, Random(1))?.kind,
        )
    }

    @Test
    fun sameSeedGivesSameResultAndDifferentSeedsDiffer() {
        val candidates = listOf(cp("e2e4", 100), cp("a2a3", -100), cp("h2h3", -250))
        val features = features(
            "e2e4" to MoveFeatures(),
            "a2a3" to MoveFeatures(isPawnPush = true),
            "h2h3" to MoveFeatures(isPawnPush = true, leavesHangingPiece = true),
        )
        val p = profile(1)

        fun run(seed: Int): List<String> {
            val rng = Random(seed)
            return (0 until 40).map { MistakeChooser.choose(candidates, features, p, rng)!!.move }
        }

        assertEquals(run(7), run(7))
        assertTrue(run(7) != run(8), "Different seeds must give a different sequence")
    }

    @Test
    fun noLegalCandidatesGivesNull() {
        val p = profile(1)
        val chosen = MistakeChooser.choose(
            listOf(cp("e2e4", 0)),
            emptyMap(),
            p,
            Random(1),
        )
        assertNull(chosen)
    }

    @Test
    fun mercyTrackerNeedsAFarAheadBotForSeveralMoves() {
        val tracker = MercyTracker()
        assertTrue(!tracker.isActive)
        tracker.record(800)
        tracker.record(800)
        tracker.record(800)
        assertTrue(!tracker.isActive, "800 is not above the threshold")
        tracker.record(900)
        tracker.record(900)
        assertTrue(!tracker.isActive, "Two moves are not enough")
        tracker.record(900)
        assertTrue(tracker.isActive)
        tracker.record(100)
        assertEquals(0, tracker.aheadStreak)
        assertTrue(!tracker.isActive)
        tracker.reset()
        assertEquals(0, tracker.aheadStreak)
    }

    @Test
    fun mercyChanceStaysCappedAtOne() {
        assertEquals(0.0, MistakeProfiles.mercyChance(0.0))
        assertTrue(abs(MistakeProfiles.mercyChance(0.2) - 0.2 * MistakeProfiles.MERCY_CHANCE_MULTIPLIER) < 1e-9)
        assertEquals(1.0, MistakeProfiles.mercyChance(0.9))
    }

    @Test
    fun atLeastOneProfileExistsForEachWeakLevelAndNoneAbove10() {
        for (level in 1..8) assertNotNull(MistakeProfiles.forLevel(level), "Level $level needs a profile")
        for (level in 9..20) assertNull(MistakeProfiles.forLevel(level), "Level $level must have no profile")
        for (level in 1..8) {
            val p = profile(level)
            assertTrue(p.minLossCp in 1 until p.allowedLossCp)
            assertTrue(p.allowedLossCp in 1..MistakeProfiles.MAX_ALLOWED_LOSS_CP)
            if (level >= 5) assertEquals(0.0, p.missMateInOneChance)
            if (level >= 6) assertEquals(0.0, p.missFreeCaptureChance)
        }
        // The target rates: about 1 visible mistake in 3 moves for level 1 and in 12 for level 8.
        assertTrue(abs(profile(1).mistakeChance - 1.0 / 3.0) <= 0.06)
        assertTrue(abs(profile(8).mistakeChance - 1.0 / 12.0) <= 0.02)
    }
}

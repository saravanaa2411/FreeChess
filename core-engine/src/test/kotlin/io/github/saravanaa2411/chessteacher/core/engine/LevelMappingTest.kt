package io.github.saravanaa2411.chessteacher.core.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LevelMappingTest {

    private val settings = (1..20).map { LevelMapping.settingsFor(it) }

    @Test
    fun everyLevelStaysInsideTheAllowedRanges() {
        assertEquals((1..20).toList(), settings.map { it.level })
        for (s in settings) {
            assertTrue(s.approxElo >= 400 && s.approxElo <= 3200, "Elo out of range: $s")
            assertTrue(s.eloLimit == null || s.eloLimit in 1320..3190, "Elo limit out of range: $s")
            assertTrue(s.skillLevel == null || s.skillLevel in 0..5, "Skill Level out of range: $s")
            assertTrue(s.multiPv in 1..5, "MultiPV out of range: $s")
            assertTrue(s.weakMoveChance in 0.0..1.0, "Chance out of range: $s")
            assertTrue(s.moveTimeMs > 0, "Move time must be positive: $s")
        }
    }

    @Test
    fun theEloGrowsWithTheLevel() {
        val elos = settings.map { it.approxElo }
        assertEquals(elos.sorted(), elos)
        assertEquals(elos.toSet().size, elos.size, "Two levels have the same Elo")
    }

    @Test
    fun elo1320AndAboveLimitsTheEngineStrength() {
        for (s in settings) {
            if (s.approxElo >= 1320 && s.level < 20) {
                assertTrue(s.usesEloLimit, "Level ${s.level} must use UCI_Elo")
                assertEquals(s.approxElo, s.eloLimit)
                assertEquals(null, s.skillLevel)
                assertFalse(s.picksWeakerMove)
            }
        }
    }

    @Test
    fun theLowestLevelIsWeakInEveryWay() {
        val low = LevelMapping.settingsFor(1)

        assertEquals(600, low.approxElo)
        assertFalse(low.usesEloLimit)
        assertEquals(0, low.skillLevel)
        assertTrue(low.multiPv in 3..5)
        assertTrue(low.weakMoveChance > 0.5)
        assertTrue(low.moveTimeMs <= 200)
        assertTrue(low.picksWeakerMove)
    }

    @Test
    fun theLevelsBelowTheEloLimitUseSkillAndMultiPv() {
        for (s in settings.filter { it.approxElo < 1320 }) {
            assertFalse(s.usesEloLimit, "Level ${s.level} is too weak for UCI_Elo")
            assertTrue(s.skillLevel != null, "Level ${s.level} needs a Skill Level")
            assertTrue(s.multiPv in 3..5, "Level ${s.level} needs 3 to 5 lines")
            assertTrue(s.weakMoveChance > 0.0, "Level ${s.level} needs a chance for a weaker move")
            assertTrue(s.moveTimeMs <= 500, "Level ${s.level} needs a short move time")
        }
    }

    @Test
    fun theWeakMoveChanceFallsAsTheLevelRises() {
        val chances = settings.filter { it.picksWeakerMove }.map { it.weakMoveChance }

        assertEquals(chances.sortedDescending(), chances)
    }

    @Test
    fun levelTwentyPlaysAtFullStrength() {
        val top = LevelMapping.settingsFor(20)

        assertTrue(top.fullStrength)
        assertFalse(top.usesEloLimit)
        assertEquals(null, top.skillLevel)
        assertEquals(1, top.multiPv)
        assertEquals(0.0, top.weakMoveChance)
        assertFalse(top.picksWeakerMove)
        assertEquals(LevelMapping.FULL_STRENGTH_MOVE_TIME_MS, top.moveTimeMs)
    }

    @Test
    fun aLevelOutsideTheRangeIsPulledInside() {
        assertEquals(1, LevelMapping.settingsFor(0).level)
        assertEquals(1, LevelMapping.settingsFor(-5).level)
        assertEquals(20, LevelMapping.settingsFor(21).level)
        assertEquals(20, LevelMapping.settingsFor(500).level)
    }

    @Test
    fun theLabelShowsTheLevelAndAnApproximateElo() {
        assertEquals("Level 5 (about 1100)", LevelMapping.label(5))
        assertEquals("Level 1 (about 600)", LevelMapping.label(1))
        assertEquals("Level 12 (about 1700)", LevelMapping.label(12))
        assertEquals("Level 20 (full strength)", LevelMapping.label(20))
    }

    @Test
    fun aStrongLevelAlwaysPlaysTheBestMove() {
        val strong = LevelMapping.settingsFor(15)
        val random = Random(1)

        repeat(100) {
            assertEquals(0, LevelMapping.pickCandidateIndex(strong, candidateCount = 5, random = random))
        }
    }

    @Test
    fun aWeakLevelPicksOnlyFromTheTopLines() {
        val weak = LevelMapping.settingsFor(1)
        val random = Random(42)
        val picks = mutableSetOf<Int>()

        repeat(500) {
            val index = LevelMapping.pickCandidateIndex(weak, candidateCount = 5, random = random)
            assertTrue(index in 0 until 5, "Index out of range: $index")
            assertTrue(index < weak.multiPv, "Index $index is outside the reported lines")
            picks += index
        }

        assertTrue(0 in picks, "The best move must still be played now and then")
        assertTrue(picks.size > 1, "A weak level must also play a worse move now and then")
    }

    @Test
    fun oneLineMeansTheBestMove() {
        val weak = LevelMapping.settingsFor(1)

        repeat(50) {
            assertEquals(
                0,
                LevelMapping.pickCandidateIndex(weak, candidateCount = 1, random = Random(it)),
            )
        }
    }

    @Test
    fun aLimitedLevelReportsOneLine() {
        for (s in settings.filter { it.usesEloLimit }) {
            assertEquals(1, s.multiPv)
            assertEquals(0.0, s.weakMoveChance)
        }
    }
}

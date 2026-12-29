package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Pool range and no-repeat selection logic. */
class PuzzleSelectionTest {

    @Test
    fun ratingRangeIsAroundThePlayerAndInsideTheBundledRange() {
        assertEquals(700..900, PuzzleSelection.ratingRange(800))
        assertEquals(400..500, PuzzleSelection.ratingRange(400))
        assertEquals(2400..2500, PuzzleSelection.ratingRange(2500))
        assertEquals(400..400, PuzzleSelection.ratingRange(100))
        assertEquals(2500..2500, PuzzleSelection.ratingRange(3500))
    }

    @Test
    fun emptyCandidatesGiveNull() {
        assertNull(PuzzleSelection.choose(emptyList(), emptyMap(), Random(1)))
    }

    @Test
    fun freshPuzzleIsChosenWhileOneExists() {
        val fresh = puzzle("fresh", 800)
        val attempted = puzzle("attempted", 800)
        val attempts = mapOf("attempted" to 100L)

        repeat(20) { seed ->
            val chosen = PuzzleSelection.choose(listOf(attempted, fresh), attempts, Random(seed))
            assertEquals("fresh", chosen?.id)
        }
    }

    @Test
    fun noPuzzleRepeatsUntilThePoolIsUsedUp() {
        val pool = (1..5).map { puzzle("p$it", 800) }
        val attempts = LinkedHashMap<String, Long>()
        var time = 100L

        repeat(5) { round ->
            val chosen = PuzzleSelection.choose(pool, attempts, Random(round))!!
            assertFalse("Puzzle ${chosen.id} repeated in round $round", chosen.id in attempts)
            attempts[chosen.id] = time
            time += 10
        }

        assertEquals(pool.map { it.id }.toSet(), attempts.keys)
    }

    @Test
    fun usedPoolStartsAgainWithTheOldestAttempt() {
        val pool = (1..4).map { puzzle("p$it", 800) }
        val attempts = mapOf("p1" to 10L, "p2" to 40L, "p3" to 20L, "p4" to 30L)

        assertTrue(PuzzleSelection.isPoolUsedUp(pool, attempts))
        repeat(10) { seed ->
            assertEquals("p1", PuzzleSelection.choose(pool, attempts, Random(seed))?.id)
        }
    }

    @Test
    fun tiedOldestAttemptsAreChosenBetweenThemselves() {
        val pool = (1..3).map { puzzle("p$it", 800) }
        val attempts = mapOf("p1" to 10L, "p2" to 10L, "p3" to 20L)

        val picked = (0 until 20).map { seed ->
            PuzzleSelection.choose(pool, attempts, Random(seed))!!.id
        }.toSet()

        assertEquals(setOf("p1", "p2"), picked)
    }

    @Test
    fun poolIsNotUsedUpWhileAFreshPuzzleExists() {
        val pool = listOf(puzzle("p1", 800), puzzle("p2", 800))

        assertFalse(PuzzleSelection.isPoolUsedUp(pool, mapOf("p1" to 10L)))
        assertFalse(PuzzleSelection.isPoolUsedUp(emptyList(), emptyMap()))
    }

    private fun puzzle(id: String, rating: Int): Puzzle = Puzzle(
        id = id,
        fen = "fen",
        moves = listOf("e2e4"),
        rating = rating,
        ratingDeviation = 80,
        popularity = 95,
        plays = 1000,
        themes = listOf("fork"),
    )
}

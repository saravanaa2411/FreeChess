package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Elo-style puzzle rating: start value, K schedule and bounds. */
class PuzzleRatingTest {

    @Test
    fun startRatingIs800() {
        assertEquals(800, PuzzleRating.START_RATING)
    }

    @Test
    fun expectedScoreIsHalfAtEqualRatingAndSmallAgainstAStrongerPuzzle() {
        assertEquals(0.5, PuzzleRating.expectedScore(800, 800), 1e-9)
        assertEquals(1.0 / 11.0, PuzzleRating.expectedScore(800, 1200), 1e-9)
        assertEquals(10.0 / 11.0, PuzzleRating.expectedScore(1200, 800), 1e-9)
    }

    @Test
    fun kFactorIsLargerForTheFirst30RatedPuzzles() {
        assertEquals(80, PuzzleRating.kFactor(0))
        assertEquals(80, PuzzleRating.kFactor(9))
        assertEquals(48, PuzzleRating.kFactor(10))
        assertEquals(48, PuzzleRating.kFactor(29))
        assertEquals(32, PuzzleRating.kFactor(30))
        assertEquals(32, PuzzleRating.kFactor(100))
    }

    @Test
    fun solveAndFailAtEqualRatingUseTheKFactor() {
        assertEquals(840, PuzzleRating.newRating(800, 800, solved = true, ratedAttemptsBefore = 0))
        assertEquals(760, PuzzleRating.newRating(800, 800, solved = false, ratedAttemptsBefore = 0))
        assertEquals(824, PuzzleRating.newRating(800, 800, solved = true, ratedAttemptsBefore = 10))
        assertEquals(816, PuzzleRating.newRating(800, 800, solved = true, ratedAttemptsBefore = 30))
    }

    @Test
    fun aWinAgainstAStrongerPuzzleGainsMoreThanAWinAgainstAnEqualOne() {
        val hard = PuzzleRating.newRating(800, 1200, solved = true, ratedAttemptsBefore = 0)
        val equal = PuzzleRating.newRating(800, 800, solved = true, ratedAttemptsBefore = 0)
        assertTrue(hard > equal)
        assertEquals(873, hard)
    }

    @Test
    fun ratingStaysInsideTheBounds() {
        assertEquals(
            PuzzleRating.MIN_RATING,
            PuzzleRating.newRating(PuzzleRating.MIN_RATING, 100, solved = false, ratedAttemptsBefore = 30),
        )
        assertEquals(
            PuzzleRating.MAX_RATING,
            PuzzleRating.newRating(PuzzleRating.MAX_RATING, 3500, solved = true, ratedAttemptsBefore = 30),
        )
        var rating = PuzzleRating.START_RATING
        repeat(300) {
            rating = PuzzleRating.newRating(rating, 2500, solved = false, ratedAttemptsBefore = 0)
            assertTrue("Rating $rating below minimum", rating >= PuzzleRating.MIN_RATING)
        }
        var high = PuzzleRating.START_RATING
        repeat(300) {
            high = PuzzleRating.newRating(high, 400, solved = true, ratedAttemptsBefore = 0)
            assertTrue("Rating $high above maximum", high <= PuzzleRating.MAX_RATING)
        }
    }
}

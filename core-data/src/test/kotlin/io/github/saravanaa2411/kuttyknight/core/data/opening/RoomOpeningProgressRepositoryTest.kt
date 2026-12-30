package io.github.saravanaa2411.kuttyknight.core.data.opening

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Spaced repetition rules and stored opening progress, with a fake clock. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomOpeningProgressRepositoryTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var database: ChessDatabase
    private lateinit var repository: RoomOpeningProgressRepository

    private val dayMillis = RoomOpeningProgressRepository.MILLIS_PER_DAY
    private var now = day(100) * dayMillis

    private fun day(number: Long): Long = number

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomOpeningProgressRepository(
            dao = database.openingProgressDao(),
            clock = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun newLineHasNoProgressAndIsDueToday() = runBlocking {
        assertEquals(100L, repository.today())
        assertTrue(repository.all().isEmpty())
        assertTrue(OpeningSchedule.isDue(progress = null, today = repository.today()))
        assertTrue(repository.all().isEmpty())
    }

    @Test
    fun rememberedReviewsComeBackAfterOneThreeSevenAndFourteenDays() = runBlocking {
        val dueDays = mutableListOf<Long>()
        repeat(5) { attempt ->
            val progress = repository.record("italian", remembered = true)
            assertEquals("attempt ${attempt + 1} stage", minOf(attempt + 1, 4), progress.stage)
            assertEquals(attempt + 1, progress.rememberedCount)
            assertEquals(0, progress.missedCount)
            assertTrue(progress.learned)
            assertTrue(progress.dueDay > repository.today())
            dueDays += progress.dueDay
            // Move the fake clock to the due day for the next review.
            now = progress.dueDay * dayMillis
        }

        assertEquals(listOf(101L, 104L, 111L, 125L, 139L), dueDays)
        assertEquals(139L, repository.all().single().dueDay)
        assertEquals(5, repository.all().single().rememberedCount)
        assertEquals(4, repository.all().single().stage)
    }

    @Test
    fun aMissedLineComesBackTheSameDayAndDoesNotCountAsLearned() = runBlocking {
        val firstMiss = repository.record("french", remembered = false)

        assertEquals(100L, firstMiss.dueDay)
        assertEquals(0, firstMiss.stage)
        assertEquals(0, firstMiss.rememberedCount)
        assertEquals(1, firstMiss.missedCount)
        assertFalse("A missed new line is not learned", firstMiss.learned)
        assertTrue(OpeningSchedule.isDue(firstMiss, repository.today()))

        // A remembered try on the same day makes it learned and moves it to tomorrow.
        val passed = repository.record("french", remembered = true)
        assertTrue(passed.learned)
        assertEquals(1, passed.stage)
        assertEquals(101L, passed.dueDay)
        assertFalse(OpeningSchedule.isDue(passed, repository.today()))

        // On the due day a miss comes back the same day and resets the stage.
        now = day(101) * dayMillis
        assertTrue(OpeningSchedule.isDue(passed, repository.today()))
        val missedAgain = repository.record("french", remembered = false)
        assertEquals(101L, missedAgain.dueDay)
        assertEquals(0, missedAgain.stage)
        assertEquals(1, missedAgain.rememberedCount)
        assertEquals(2, missedAgain.missedCount)
        assertTrue("A learned line stays learned after a miss", missedAgain.learned)
        assertTrue(OpeningSchedule.isDue(missedAgain, repository.today()))
    }

    @Test
    fun progressSurvivesClosingAndReopeningTheDatabase() = runBlocking {
        // Use a short file name: Robolectric puts it under a long temp folder path.
        val name = "opening_progress_test.db"
        context.deleteDatabase(name)
        try {
            var db = Room.databaseBuilder(context, ChessDatabase::class.java, name)
                .allowMainThreadQueries()
                .build()
            var repo = RoomOpeningProgressRepository(db.openingProgressDao(), clock = { now })
            repo.record("ruy_lopez", remembered = true)
            db.close()

            // A new database object, as after an app restart, reads the same row back.
            db = Room.databaseBuilder(context, ChessDatabase::class.java, name)
                .allowMainThreadQueries()
                .build()
            repo = RoomOpeningProgressRepository(db.openingProgressDao(), clock = { now })
            val stored = repo.all().single()
            assertEquals("ruy_lopez", stored.lineId)
            assertEquals(1, stored.stage)
            assertEquals(101L, stored.dueDay)
            assertTrue(stored.learned)
            db.close()
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun eachLineKeepsItsOwnProgress() = runBlocking {
        repository.record("italian", remembered = true)
        repository.record("sicilian", remembered = false)

        val all = repository.all().associateBy { it.lineId }
        assertEquals(setOf("italian", "sicilian"), all.keys)
        assertEquals(101L, all.getValue("italian").dueDay)
        assertNull(repository.all().map { it.lineId }.find { it == "french" })
    }
}

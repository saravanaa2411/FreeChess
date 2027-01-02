package io.github.saravanaa2411.kuttyknight.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The settings on a real DataStore file, on the JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataStoreSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun store(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "settings.preferences_pb") },
        )

    /** Runs [block] with a settings file that is closed again afterwards. */
    private fun withSettings(block: (DataStoreSettings) -> Unit) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            block(DataStoreSettings(store(scope)))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun theSoundIsOnAndTheVibrationIsOffByDefault() = withSettings { settings ->
        runBlocking {
            assertTrue(settings.soundEnabled.first())
            assertFalse(settings.hapticsEnabled.first())
            assertEquals(AppTheme.FOLLOW_PHONE, settings.theme.first())
            assertEquals(AppBoardStyle.CLASSIC, settings.boardStyle.first())

            settings.setSoundEnabled(false)
            settings.setHapticsEnabled(true)

            assertFalse(settings.soundEnabled.first())
            assertTrue(settings.hapticsEnabled.first())
        }
    }

    @Test
    fun hintsAreOnByDefaultAndTheChoiceIsKept() = withSettings { settings ->
        runBlocking {
            assertTrue(settings.hintsEnabled.first())

            settings.setHintsEnabled(false)

            assertFalse(settings.hintsEnabled.first())
        }
    }

    @Test
    fun theModeIsUnknownOnTheFirstLaunchAndIsKeptAfterwards() = withSettings { settings ->
        runBlocking {
            assertNull("The first launch has no mode", settings.mode.first())

            settings.setMode(AppMode.KIDS)

            assertEquals(AppMode.KIDS, settings.mode.first())
        }
    }

    @Test
    fun theFirstChoiceSetsTheHintsDefaultOfTheMode() = withSettings { settings ->
        runBlocking {
            settings.setMode(AppMode.ADULT)

            assertFalse("An adult starts without hints", settings.hintsEnabled.first())

            settings.setMode(AppMode.KIDS)
            assertFalse("The choice of the user stays", settings.hintsEnabled.first())
        }
    }

    @Test
    fun theVolumeTheTextSizeAndTheCoordinatesHaveDefaultsAndAreKept() = withSettings { settings ->
        runBlocking {
            assertEquals(SoundVolume.LOW, settings.soundVolume.first())
            assertEquals(AppTextSize.NORMAL, settings.textSize.first())
            assertTrue(settings.showCoordinates.first())
            assertTrue(settings.botChatEnabled.first())

            settings.setSoundVolume(SoundVolume.HIGH)
            settings.setTextSize(AppTextSize.EXTRA_LARGE)
            settings.setShowCoordinates(false)
            settings.setBotChatEnabled(false)

            assertEquals(SoundVolume.HIGH, settings.soundVolume.first())
            assertEquals(AppTextSize.EXTRA_LARGE, settings.textSize.first())
            assertFalse(settings.showCoordinates.first())
            assertFalse(settings.botChatEnabled.first())
        }
    }

    @Test
    fun theSettingsSurviveARestart() {
        withSettings { settings ->
            runBlocking {
                settings.setMode(AppMode.KIDS)
                settings.setTheme(AppTheme.DARK)
                settings.setBoardStyle(AppBoardStyle.OCEAN)
                settings.setSoundEnabled(false)
                settings.setSoundVolume(SoundVolume.MEDIUM)
                settings.setTextSize(AppTextSize.LARGE)
            }
        }
        // A second file handle on the same file is a restart of the app.
        withSettings { settings ->
            runBlocking {
                assertEquals(AppMode.KIDS, settings.mode.first())
                assertEquals(AppTheme.DARK, settings.theme.first())
                assertEquals(AppBoardStyle.OCEAN, settings.boardStyle.first())
                assertFalse(settings.soundEnabled.first())
                assertEquals(SoundVolume.MEDIUM, settings.soundVolume.first())
                assertEquals(AppTextSize.LARGE, settings.textSize.first())
            }
        }
    }

    @Test
    fun anOldVersionKeepsItsSoundAndHintsChoice() {
        // The keys of the older app, written before this update.
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        runBlocking {
            store(scope).edit { prefs ->
                prefs[booleanPreferencesKey("sound_enabled")] = false
                prefs[booleanPreferencesKey("hints_enabled")] = false
            }
        }
        scope.cancel()

        withSettings { settings ->
            runBlocking {
                assertNull(settings.mode.first())
                assertFalse("The old sound choice stays", settings.soundEnabled.first())
                assertFalse("The old hints choice stays", settings.hintsEnabled.first())

                // The choice of the mode does not reset the old choices.
                settings.setMode(AppMode.KIDS)

                assertFalse(settings.soundEnabled.first())
                assertFalse(settings.hintsEnabled.first())
            }
        }
    }

    @Test
    fun theTextSizeScalesAreFixed() {
        assertEquals(0.85f, AppTextSize.SMALL.scale, 0.0001f)
        assertEquals(1.0f, AppTextSize.NORMAL.scale, 0.0001f)
        assertEquals(1.15f, AppTextSize.LARGE.scale, 0.0001f)
        assertEquals(1.35f, AppTextSize.EXTRA_LARGE.scale, 0.0001f)
    }
}

package io.github.saravanaa2411.chessteacher.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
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

    @Test
    fun theSoundIsOnAndTheVibrationIsOffByDefault() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "settings.preferences_pb") },
        )
        val settings = DataStoreSettings(store)

        assertTrue(settings.soundEnabled.first())
        assertFalse(settings.hapticsEnabled.first())

        settings.setSoundEnabled(false)
        settings.setHapticsEnabled(true)

        assertFalse(settings.soundEnabled.first())
        assertTrue(settings.hapticsEnabled.first())
        scope.cancel()
    }

    @Test
    fun hintsAreOnByDefaultAndTheChoiceIsKept() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "settings.preferences_pb") },
        )
        val settings = DataStoreSettings(store)

        assertTrue(settings.hintsEnabled.first())

        settings.setHintsEnabled(false)

        assertFalse(settings.hintsEnabled.first())
        scope.cancel()
    }
}

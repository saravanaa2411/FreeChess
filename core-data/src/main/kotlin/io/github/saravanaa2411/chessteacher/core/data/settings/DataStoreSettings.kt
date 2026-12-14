package io.github.saravanaa2411.chessteacher.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** The settings in a DataStore file. A broken file gives the defaults, never a crash. */
class DataStoreSettings(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val hintsEnabled: Flow<Boolean> =
        preferences.map { it[HINTS_ENABLED] ?: true }

    override suspend fun setHintsEnabled(enabled: Boolean) {
        dataStore.edit { it[HINTS_ENABLED] = enabled }
    }

    override val soundEnabled: Flow<Boolean> =
        preferences.map { it[SOUND_ENABLED] ?: true }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[SOUND_ENABLED] = enabled }
    }

    override val hapticsEnabled: Flow<Boolean> =
        preferences.map { it[HAPTICS_ENABLED] ?: false }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HAPTICS_ENABLED] = enabled }
    }

    companion object {
        private const val FILE_NAME = "settings"
        private val HINTS_ENABLED = booleanPreferencesKey("hints_enabled")
        private val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")

        /** Opens the settings of this app. */
        fun create(context: Context): SettingsRepository = DataStoreSettings(
            PreferenceDataStoreFactory.create(
                produceFile = { context.applicationContext.preferencesDataStoreFile(FILE_NAME) },
            ),
        )
    }
}

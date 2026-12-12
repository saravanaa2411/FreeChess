package io.github.saravanaa2411.chessteacher.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** The settings in a DataStore file. A broken file gives the defaults, never a crash. */
class DataStoreSettings(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val hintsEnabled: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences[HINTS_ENABLED] ?: true }

    override suspend fun setHintsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[HINTS_ENABLED] = enabled }
    }

    companion object {
        private const val FILE_NAME = "settings"
        private val HINTS_ENABLED = booleanPreferencesKey("hints_enabled")

        /** Opens the settings of this app. */
        fun create(context: Context): SettingsRepository = DataStoreSettings(
            PreferenceDataStoreFactory.create(
                produceFile = { context.applicationContext.preferencesDataStoreFile(FILE_NAME) },
            ),
        )
    }
}

package io.github.saravanaa2411.kuttyknight.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * The settings in a DataStore file. A broken file gives the defaults, never a crash.
 *
 * The keys of Sound, Vibration and Hints are the same as in the earlier versions, so a user
 * who turned one of them off keeps that choice after the update.
 */
class DataStoreSettings(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val mode: Flow<AppMode?> =
        preferences.map { it[MODE]?.let(::enumOf) }

    /**
     * Stores the mode. On the first choice it also sets the Hints default of that mode, but
     * only when the user never chose Hints. An old choice is never reset.
     */
    override suspend fun setMode(mode: AppMode) {
        dataStore.edit { prefs ->
            prefs[MODE] = mode.name
            if (HINTS_ENABLED !in prefs) {
                prefs[HINTS_ENABLED] = mode == AppMode.KIDS
            }
        }
    }

    override val theme: Flow<AppTheme> =
        preferences.map { it[THEME]?.let(::enumOf) ?: AppTheme.FOLLOW_PHONE }

    override suspend fun setTheme(theme: AppTheme) {
        dataStore.edit { it[THEME] = theme.name }
    }

    override val boardStyle: Flow<AppBoardStyle> =
        preferences.map { it[BOARD_STYLE]?.let(::enumOf) ?: AppBoardStyle.CLASSIC }

    override suspend fun setBoardStyle(style: AppBoardStyle) {
        dataStore.edit { it[BOARD_STYLE] = style.name }
    }

    override val soundEnabled: Flow<Boolean> =
        preferences.map { it[SOUND_ENABLED] ?: true }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[SOUND_ENABLED] = enabled }
    }

    override val soundVolume: Flow<SoundVolume> =
        preferences.map { it[SOUND_VOLUME]?.let(::enumOf) ?: SoundVolume.LOW }

    override suspend fun setSoundVolume(volume: SoundVolume) {
        dataStore.edit { it[SOUND_VOLUME] = volume.name }
    }

    override val hapticsEnabled: Flow<Boolean> =
        preferences.map { it[HAPTICS_ENABLED] ?: false }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HAPTICS_ENABLED] = enabled }
    }

    override val hintsEnabled: Flow<Boolean> =
        preferences.map { it[HINTS_ENABLED] ?: true }

    override suspend fun setHintsEnabled(enabled: Boolean) {
        dataStore.edit { it[HINTS_ENABLED] = enabled }
    }

    override val textSize: Flow<AppTextSize> =
        preferences.map { it[TEXT_SIZE]?.let(::enumOf) ?: AppTextSize.NORMAL }

    override suspend fun setTextSize(size: AppTextSize) {
        dataStore.edit { it[TEXT_SIZE] = size.name }
    }

    override val showCoordinates: Flow<Boolean> =
        preferences.map { it[SHOW_COORDINATES] ?: true }

    override suspend fun setShowCoordinates(show: Boolean) {
        dataStore.edit { it[SHOW_COORDINATES] = show }
    }

    override val botChatEnabled: Flow<Boolean> =
        preferences.map { it[BOT_CHAT_ENABLED] ?: true }

    override suspend fun setBotChatEnabled(enabled: Boolean) {
        dataStore.edit { it[BOT_CHAT_ENABLED] = enabled }
    }

    override val reviewCalibrationNps: Flow<Long?> =
        preferences.map { prefs -> prefs[REVIEW_CALIBRATION_NPS]?.takeIf { it > 0L } }

    override suspend fun setReviewCalibrationNps(nps: Long) {
        dataStore.edit { it[REVIEW_CALIBRATION_NPS] = nps.coerceAtLeast(1L) }
    }

    companion object {
        private const val FILE_NAME = "settings"
        private val MODE = stringPreferencesKey("mode")
        private val THEME = stringPreferencesKey("theme")
        private val BOARD_STYLE = stringPreferencesKey("board_style")
        private val HINTS_ENABLED = booleanPreferencesKey("hints_enabled")
        private val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val SOUND_VOLUME = stringPreferencesKey("sound_volume")
        private val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val TEXT_SIZE = stringPreferencesKey("text_size")
        private val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        private val BOT_CHAT_ENABLED = booleanPreferencesKey("bot_chat_enabled")
        private val REVIEW_CALIBRATION_NPS = longPreferencesKey("review_calibration_nps")

        /** Reads a stored enum name. A name from a newer version gives null, not a crash. */
        private inline fun <reified T : Enum<T>> enumOf(name: String): T? =
            enumValues<T>().firstOrNull { it.name == name }

        /** Opens the settings of this app. */
        fun create(context: Context): SettingsRepository = DataStoreSettings(
            PreferenceDataStoreFactory.create(
                produceFile = { context.applicationContext.preferencesDataStoreFile(FILE_NAME) },
            ),
        )
    }
}

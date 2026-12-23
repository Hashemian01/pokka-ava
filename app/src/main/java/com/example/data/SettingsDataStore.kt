package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pokkaDataStore: DataStore<Preferences> by preferencesDataStore(name = "pokka_mini_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val SELECTED_VOICE = stringPreferencesKey("selected_voice_id")
        val OUTPUT_MODE = stringPreferencesKey("output_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SAVE_TREE_URI = stringPreferencesKey("default_save_tree_uri")
        val SAVE_DISPLAY_NAME = stringPreferencesKey("default_save_display_name")
        val FILENAME_PREFIX = stringPreferencesKey("filename_prefix")

        // Real pokka-core GenParams keys matching pokka-mini-1.0-q8/config.json
        val TEMP = floatPreferencesKey("pokka_temp")
        val EOS_THRESHOLD = floatPreferencesKey("pokka_eos_threshold")
        val STEPS_AFTER_EOS = intPreferencesKey("pokka_steps_after_eos")
        val MIN_STEPS_BEFORE_EOS = intPreferencesKey("pokka_min_steps_before_eos")
        val MAX_STEPS = intPreferencesKey("pokka_max_steps")
        val CHUNK_FRAMES = intPreferencesKey("pokka_chunk_frames")
        val SEED = longPreferencesKey("pokka_seed")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")

        val STRIP_EMOJIS = booleanPreferencesKey("text_strip_emojis")
        val NORMALIZE_DIGITS = booleanPreferencesKey("text_normalize_digits")
        val DICTIONARY_ENABLED = booleanPreferencesKey("dict_enabled")
    }

    val settingsFlow: Flow<PokkaSettings> = context.pokkaDataStore.data.map { prefs ->
        PokkaSettings(
            selectedVoiceId = prefs[Keys.SELECTED_VOICE] ?: "fa",
            parameters = PokkaParameters(
                temp = prefs[Keys.TEMP] ?: 0.30f,
                eosThreshold = prefs[Keys.EOS_THRESHOLD] ?: -4.0f,
                stepsAfterEos = prefs[Keys.STEPS_AFTER_EOS] ?: 2,
                minStepsBeforeEos = prefs[Keys.MIN_STEPS_BEFORE_EOS] ?: 6,
                maxSteps = prefs[Keys.MAX_STEPS] ?: 300,
                chunkFrames = prefs[Keys.CHUNK_FRAMES] ?: 4,
                seed = prefs[Keys.SEED] ?: 470L,
                playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            ),
            outputMode = OutputMode.fromKey(prefs[Keys.OUTPUT_MODE]),
            defaultSaveTreeUri = prefs[Keys.SAVE_TREE_URI],
            defaultSaveDisplayName = prefs[Keys.SAVE_DISPLAY_NAME] ?: "پوشه داخلی برنامه (Music/PokkaAva)",
            filenamePrefix = prefs[Keys.FILENAME_PREFIX] ?: "pokka_mini_fa",
            stripEmojisAndSymbols = prefs[Keys.STRIP_EMOJIS] ?: true,
            normalizePersianDigits = prefs[Keys.NORMALIZE_DIGITS] ?: true,
            dictionaryEnabled = prefs[Keys.DICTIONARY_ENABLED] ?: true,
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
        )
    }

    suspend fun updateVoice(voiceId: String) {
        context.pokkaDataStore.edit { it[Keys.SELECTED_VOICE] = voiceId }
    }

    suspend fun updateOutputMode(mode: OutputMode) {
        context.pokkaDataStore.edit { it[Keys.OUTPUT_MODE] = mode.storageKey }
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.pokkaDataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
    }

    suspend fun updateDefaultSaveLocation(treeUri: String?, displayName: String) {
        context.pokkaDataStore.edit {
            if (treeUri.isNullOrBlank()) {
                it.remove(Keys.SAVE_TREE_URI)
            } else {
                it[Keys.SAVE_TREE_URI] = treeUri
            }
            it[Keys.SAVE_DISPLAY_NAME] = displayName
        }
    }

    suspend fun updateFilenamePrefix(prefix: String) {
        val sanitized = prefix
            .trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .ifBlank { "pokka_mini_fa" }
            .take(32)
        context.pokkaDataStore.edit { it[Keys.FILENAME_PREFIX] = sanitized }
    }

    suspend fun updateParameters(params: PokkaParameters) {
        context.pokkaDataStore.edit {
            it[Keys.TEMP] = params.temp.coerceIn(0f, 1.5f)
            it[Keys.EOS_THRESHOLD] = params.eosThreshold.coerceIn(-6f, 0f)
            it[Keys.STEPS_AFTER_EOS] = params.stepsAfterEos.coerceIn(0, 10)
            it[Keys.MIN_STEPS_BEFORE_EOS] = params.minStepsBeforeEos.coerceIn(1, 30)
            it[Keys.MAX_STEPS] = params.maxSteps.coerceIn(64, 800)
            it[Keys.CHUNK_FRAMES] = params.chunkFrames.coerceIn(1, 8)
            it[Keys.SEED] = params.seed.coerceAtLeast(0L)
            it[Keys.PLAYBACK_SPEED] = params.playbackSpeed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun resetParameters() {
        updateParameters(PokkaParameters())
    }

    suspend fun updateTextFlags(
        stripEmojis: Boolean? = null,
        normalizeDigits: Boolean? = null,
        dictionaryEnabled: Boolean? = null,
    ) {
        context.pokkaDataStore.edit { prefs ->
            stripEmojis?.let { prefs[Keys.STRIP_EMOJIS] = it }
            normalizeDigits?.let { prefs[Keys.NORMALIZE_DIGITS] = it }
            dictionaryEnabled?.let { prefs[Keys.DICTIONARY_ENABLED] = it }
        }
    }
}

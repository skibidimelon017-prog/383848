package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "clippulse_settings")

data class UserSettings(
    val apiKey: String = "",
    val modelName: String = "gemini-2.5-flash",
    val captionStyle: CaptionStyle = CaptionStyle.BOLD_KINETIC,
    val subtitleLanguage: SubtitleLanguage = SubtitleLanguage.AUTO,
    val clipCount: Int = 3,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val CAPTION_STYLE = stringPreferencesKey("caption_style")
        val SUBTITLE_LANGUAGE = stringPreferencesKey("subtitle_language")
        val CLIP_COUNT = intPreferencesKey("clip_count")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val styleId = prefs[Keys.CAPTION_STYLE] ?: CaptionStyle.BOLD_KINETIC.id
        val langCode = prefs[Keys.SUBTITLE_LANGUAGE] ?: SubtitleLanguage.AUTO.code
        UserSettings(
            apiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            modelName = prefs[Keys.MODEL_NAME] ?: "gemini-2.5-flash",
            captionStyle = CaptionStyle.entries.firstOrNull { it.id == styleId }
                ?: CaptionStyle.BOLD_KINETIC,
            subtitleLanguage = SubtitleLanguage.entries.firstOrNull { it.code == langCode }
                ?: SubtitleLanguage.AUTO,
            clipCount = (prefs[Keys.CLIP_COUNT] ?: 3).coerceIn(1, 5),
        )
    }

    suspend fun saveApiKey(key: String) {
        context.dataStore.edit { it[Keys.GEMINI_API_KEY] = key.trim() }
    }

    suspend fun saveModelName(model: String) {
        context.dataStore.edit { it[Keys.MODEL_NAME] = model }
    }

    suspend fun saveCaptionStyle(style: CaptionStyle) {
        context.dataStore.edit { it[Keys.CAPTION_STYLE] = style.id }
    }

    suspend fun saveSubtitleLanguage(language: SubtitleLanguage) {
        context.dataStore.edit { it[Keys.SUBTITLE_LANGUAGE] = language.code }
    }

    suspend fun saveClipCount(count: Int) {
        context.dataStore.edit { it[Keys.CLIP_COUNT] = count.coerceIn(1, 5) }
    }
}

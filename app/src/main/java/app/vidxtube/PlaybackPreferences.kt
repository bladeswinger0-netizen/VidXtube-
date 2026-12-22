package app.vidxtube

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vidxSettings by preferencesDataStore(name = "vidxsrot_settings")

/** Durable user playback preferences shared across Activity recreation and app restarts. */
object PlaybackPreferences {
    private val autoplayNextKey = booleanPreferencesKey("autoplay_next")
    private val captionLanguageKey = stringPreferencesKey("caption_language")

    fun autoplayEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[autoplayNextKey] ?: true }

    suspend fun setAutoplayEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[autoplayNextKey] = enabled }
    }

    fun captionLanguage(context: Context): Flow<String> =
        context.vidxSettings.data.map { preferences -> preferences[captionLanguageKey] ?: "" }

    suspend fun setCaptionLanguage(context: Context, languageTag: String?) {
        context.vidxSettings.edit { preferences ->
            if (languageTag.isNullOrBlank()) preferences[captionLanguageKey] = "off"
            else preferences[captionLanguageKey] = languageTag
        }
    }
}

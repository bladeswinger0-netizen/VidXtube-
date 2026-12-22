package app.vidxtube

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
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
    private val preferredVideoHeightKey = intPreferencesKey("preferred_video_height")
    private val playbackSpeedKey = floatPreferencesKey("playback_speed")

    fun autoplayEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[autoplayNextKey] ?: true }

    suspend fun setAutoplayEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[autoplayNextKey] = enabled }
    }

    fun preferredVideoHeight(context: Context): Flow<Int?> =
        context.vidxSettings.data.map { preferences -> preferences[preferredVideoHeightKey]?.takeIf { it > 0 } }

    suspend fun setPreferredVideoHeight(context: Context, height: Int?) {
        context.vidxSettings.edit { preferences ->
            if (height == null || height <= 0) preferences.remove(preferredVideoHeightKey)
            else preferences[preferredVideoHeightKey] = height
        }
    }

    fun playbackSpeed(context: Context): Flow<Float> =
        context.vidxSettings.data.map { preferences -> preferences[playbackSpeedKey]?.takeIf { it in 0.5f..2f } ?: 1f }

    suspend fun setPlaybackSpeed(context: Context, speed: Float) {
        val safeSpeed = speed.takeIf { it in 0.5f..2f } ?: 1f
        context.vidxSettings.edit { preferences -> preferences[playbackSpeedKey] = safeSpeed }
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

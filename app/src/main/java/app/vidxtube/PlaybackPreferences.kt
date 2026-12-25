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
    private val bhavishyaEnabledKey = booleanPreferencesKey("bhavishya_enabled")
    fun bhavishyaEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[bhavishyaEnabledKey] ?: false }

    suspend fun setBhavishyaEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[bhavishyaEnabledKey] = enabled }
    }

    private val autoplayNextKey = booleanPreferencesKey("autoplay_next")
    private val captionLanguageKey = stringPreferencesKey("caption_language")
    private val preferredVideoHeightKey = intPreferencesKey("preferred_video_height")
    private val playbackSpeedKey = floatPreferencesKey("playback_speed")
    private val subtitleTextScaleKey = floatPreferencesKey("subtitle_text_scale")
    private val subtitleHighContrastKey = booleanPreferencesKey("subtitle_high_contrast")
    private val sponsorCategoriesKey = stringPreferencesKey("sponsorblock_categories")
    private val sponsorBlockEnabledKey = booleanPreferencesKey("sponsorblock_enabled")

    fun autoplayEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[autoplayNextKey] ?: true }

    suspend fun setAutoplayEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[autoplayNextKey] = enabled }
    }

    fun sponsorBlockEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[sponsorBlockEnabledKey] ?: true }

    suspend fun setSponsorBlockEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[sponsorBlockEnabledKey] = enabled }
    }

    fun sponsorCategories(context: Context): Flow<Set<String>> =
        context.vidxSettings.data.map { preferences ->
            preferences[sponsorCategoriesKey]?.split(",")
                ?.filter { it in app.vidxtube.core.community.SponsorCategories.all }?.toSet()
                ?: app.vidxtube.core.community.SponsorCategories.defaults
        }

    suspend fun setSponsorCategories(context: Context, categories: Set<String>) {
        val allowed = categories.intersect(app.vidxtube.core.community.SponsorCategories.all.toSet())
        context.vidxSettings.edit { preferences ->
            preferences[sponsorCategoriesKey] = allowed.sorted().joinToString(",")
        }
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

    fun subtitleTextScale(context: Context): Flow<Float> =
        context.vidxSettings.data.map { preferences -> preferences[subtitleTextScaleKey]?.coerceIn(0.035f, 0.085f) ?: 0.0533f }

    suspend fun setSubtitleTextScale(context: Context, scale: Float) {
        context.vidxSettings.edit { preferences -> preferences[subtitleTextScaleKey] = scale.coerceIn(0.035f, 0.085f) }
    }

    fun subtitleHighContrast(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[subtitleHighContrastKey] ?: true }

    suspend fun setSubtitleHighContrast(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[subtitleHighContrastKey] = enabled }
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

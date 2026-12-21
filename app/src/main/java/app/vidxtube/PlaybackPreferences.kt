package app.vidxtube

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vidxSettings by preferencesDataStore(name = "vidxsrot_settings")

/** Durable user playback preferences shared across Activity recreation and app restarts. */
object PlaybackPreferences {
    private val autoplayNextKey = booleanPreferencesKey("autoplay_next")

    fun autoplayEnabled(context: Context): Flow<Boolean> =
        context.vidxSettings.data.map { preferences -> preferences[autoplayNextKey] ?: true }

    suspend fun setAutoplayEnabled(context: Context, enabled: Boolean) {
        context.vidxSettings.edit { preferences -> preferences[autoplayNextKey] = enabled }
    }
}

package app.vidxtube

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local Python runtime bridge. Python is used for catalogue intelligence only;
 * it never runs on the Media3 playback or audio-rendering thread.
 */
class SwarlyxIntelligence(context: Context) {
    private val appContext = context.applicationContext

    suspend fun rankCandidates(profileJson: String, candidatesJson: String): String? =
        call("rank_candidates", profileJson, candidatesJson)

    suspend fun searchMusicSongs(query: String, limit: Int = 25): String? =
        call("search_songs", query, limit.toString())

    suspend fun loadRadioTracks(videoId: String, limit: Int = 25): String? =
        call("radio_tracks", videoId, limit.toString())

    private suspend fun call(method: String, vararg args: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!Python.isStarted()) {
                    synchronized(START_LOCK) {
                        if (!Python.isStarted()) Python.start(AndroidPlatform(appContext))
                    }
                }
                val moduleName = if (method == "rank_candidates") "swarlyx_intelligence" else "swarlyx_catalogue"
                val module = Python.getInstance().getModule(moduleName)
                module.callAttr(method, *args).toJava(String::class.java)
            }.getOrNull()
        }

    private companion object {
        val START_LOCK = Any()
    }
}

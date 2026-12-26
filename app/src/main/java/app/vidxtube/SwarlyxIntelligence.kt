package app.vidxtube

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional, local-only intelligence bridge.
 *
 * Python is deliberately kept off playback, UI and audio threads. Any startup,
 * serialization or interpreter error returns null so the Kotlin ranking path
 * remains available.
 */
class SwarlyxIntelligence(context: Context) {
    private val appContext = context.applicationContext

    suspend fun rankCandidates(profileJson: String, candidatesJson: String): String? =
        withContext(Dispatchers.Default) {
            runCatching {
                if (!Python.isStarted()) {
                    synchronized(START_LOCK) {
                        if (!Python.isStarted()) {
                            Python.start(AndroidPlatform(appContext))
                        }
                    }
                }
                Python.getInstance()
                    .getModule("swarlyx_intelligence")
                    .callAttr("rank_candidates", profileJson, candidatesJson)
                    .toJava(String::class.java)
            }.getOrNull()
        }

    private companion object {
        val START_LOCK = Any()
    }
}

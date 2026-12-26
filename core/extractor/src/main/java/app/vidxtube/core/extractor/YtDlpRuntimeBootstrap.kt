package app.vidxtube.core.extractor

import android.content.Context

/**
 * Initializes the embedded yt-dlp Android runtime once per process.
 * Failed initialization is not cached, so a later request can retry it.
 */
internal object YtDlpRuntimeBootstrap {
    @Volatile
    private var initialized = false

    fun initialize(runtimeClass: Class<*>, instance: Any, context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val init = runtimeClass.methods.firstOrNull {
                it.name == "init" && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0].isAssignableFrom(context.javaClass)
            } ?: throw IllegalStateException("yt-dlp Android runtime has no supported init(Context) method")
            init.invoke(instance, context.applicationContext)
            initialized = true
        }
    }
}

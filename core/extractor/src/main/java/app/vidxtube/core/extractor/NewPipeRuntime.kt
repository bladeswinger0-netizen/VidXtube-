package app.vidxtube.core.extractor

import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

object NewPipeRuntime {

    @Volatile
    private var initialized = false

    @Synchronized
    fun initialize() {
        if (initialized) return

        NewPipe.init(
            NewPipeOkHttpDownloader(),
            Localization("en", "IN"),
            ContentCountry("IN")
        )

        initialized = true
    }
}

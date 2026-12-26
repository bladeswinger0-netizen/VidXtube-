package app.vidxtube.core.extractor

import java.util.Locale

/** Recognizes YouTube anonymous-access challenges that another extractor cannot bypass. */
object YouTubeAccessFailurePolicy {
    const val userMessage: String =
        "YouTube is temporarily limiting anonymous playback from this network. " +
            "Both playback extractors can be affected by this restriction. " +
            "Please try again later, or open the video in the YouTube app to check whether it is available there."

    fun isAuthenticationGate(message: String): Boolean {
        val normalized = message.lowercase(Locale.ROOT)
        return listOf(
            "login_required",
            "sign in to confirm",
            "confirm that you're not a bot",
            "confirm you are not a bot",
            "not a bot"
        ).any(normalized::contains)
    }
}

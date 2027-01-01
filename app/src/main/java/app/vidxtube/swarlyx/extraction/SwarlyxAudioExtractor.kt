package app.vidxtube.swarlyx.extraction

import android.content.Context
import app.vidxtube.core.extractor.InnerTubeXProvider
import app.vidxtube.core.extractor.NewPipeProvider
import app.vidxtube.core.extractor.VideoExtractionRepository
import app.vidxtube.core.extractor.YtDlpFallbackProvider
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.SabrPlaybackMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExtractedSwarlyxAudio(
    val videoId: String,
    val title: String,
    val artistName: String,
    val durationSeconds: Long,
    val streamUrl: String,
    val mimeType: String?,
    val bitrate: Int,
    val sabrMetadata: SabrPlaybackMetadata? = null
)

/** Resolves a genuine audio-only rendition, with InnerTubeX as the final SABR-capable fallback. */
class SwarlyxAudioExtractor(context: Context) {
    private val repository = VideoExtractionRepository(
        primary = NewPipeProvider(),
        fallback = YtDlpFallbackProvider(context.applicationContext),
        tertiary = InnerTubeXProvider(context.applicationContext)
    )

    suspend fun extractBestAudio(
        watchUrlOrId: String,
        preferredArtistName: String? = null
    ): Result<ExtractedSwarlyxAudio> =
        withContext(Dispatchers.IO) {
            var unclaimedMetadata: SabrPlaybackMetadata? = null
            try {
                val url = if (watchUrlOrId.startsWith("http", ignoreCase = true)) {
                    watchUrlOrId
                } else {
                    "https://www.youtube.com/watch?v=$watchUrlOrId"
                }
                val outcome = repository.resolveAudioOnly(url)
                val resolved = outcome as? ResolveOutcome.Resolved
                    ?: error((outcome as ResolveOutcome.Failed).message)
                unclaimedMetadata = resolved.sabr
                val best = resolved.streams.asSequence()
                    .filter { it.isAudioOnly && it.url.isNotBlank() }
                    .maxWithOrNull(
                        compareBy<app.vidxtube.core.model.StreamVariant> { it.bitrate ?: 0L }
                            .thenBy { it.mimeType?.contains("mp4", ignoreCase = true) == true }
                    ) ?: error("No genuine audio-only stream was returned for ${resolved.video.id}")
                val extracted = ExtractedSwarlyxAudio(
                        videoId = resolved.video.id,
                        title = resolved.video.title,
                        artistName = preferredArtistName?.trim()?.takeIf(String::isNotBlank)
                            ?: resolved.video.channelName.orEmpty(),
                        durationSeconds = resolved.video.durationSeconds ?: 0L,
                        streamUrl = best.url,
                        mimeType = best.mimeType,
                        bitrate = (best.bitrate ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                        sabrMetadata = resolved.sabr
                    )
                unclaimedMetadata = null
                Result.success(extracted)
            } catch (cancelled: CancellationException) {
                unclaimedMetadata?.clearProofToken()
                throw cancelled
            } catch (failure: Throwable) {
                unclaimedMetadata?.clearProofToken()
                Result.failure(failure)
            }
        }
}

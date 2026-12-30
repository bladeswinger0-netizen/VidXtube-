package app.vidxtube.swarlyx.extraction

import app.vidxtube.core.extractor.NewPipeRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

data class ExtractedSwarlyxAudio(
    val videoId: String,
    val title: String,
    val artistName: String,
    val durationSeconds: Long,
    val streamUrl: String,
    val mimeType: String?,
    val bitrate: Int
)

/** Resolves a fresh progressive audio-only URL; stream URLs are never persisted. */
class SwarlyxAudioExtractor {
    suspend fun extractBestAudio(watchUrlOrId: String): Result<ExtractedSwarlyxAudio> =
        withContext(Dispatchers.IO) {
            try {
                NewPipeRuntime.initialize()
                currentCoroutineContext().ensureActive()
                val url = if (watchUrlOrId.startsWith("http", ignoreCase = true)) {
                    watchUrlOrId
                } else {
                    "https://www.youtube.com/watch?v=$watchUrlOrId"
                }
                val info = StreamInfo.getInfo(ServiceList.YouTube, url)
                currentCoroutineContext().ensureActive()
                val best: AudioStream = info.audioStreams
                    .filter {
                        it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                            !it.content.isNullOrBlank()
                    }
                    .maxWithOrNull(
                        compareBy<AudioStream> { it.averageBitrate }
                            .thenBy { it.format?.mimeType?.contains("mp4") == true }
                    )
                    ?: error("No progressive audio-only stream was returned for ${info.id}")
                currentCoroutineContext().ensureActive()
                Result.success(
                    ExtractedSwarlyxAudio(
                        videoId = info.id,
                        title = info.name,
                        artistName = info.uploaderName,
                        durationSeconds = info.duration,
                        streamUrl = best.content,
                        mimeType = best.format?.mimeType,
                        bitrate = best.averageBitrate
                    )
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Result.failure(failure)
            }
        }
}

package app.vidxtube.core.sabr.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import app.vidxtube.core.sabr.session.SabrStreamingSession

/**
 * Adapts the session's bounded per-itag pipes into Media3 progressive sources.
 *
 * UMP media segments are delivered in order by the session coordinator. The
 * progressive extractor sees one continuous fragmented-media byte stream per
 * track; dual-track playback is synchronized by Media3's MergingMediaSource.
 *
 * The caller owns [session] and must close it when the MediaSource is replaced,
 * playback is dismissed, or preparation fails.
 */
@OptIn(markerClass = [UnstableApi::class])
class SabrMediaSourceFactory(
    private val session: SabrStreamingSession,
    private val audioItag: Int,
    private val videoItag: Int? = null
) {
    init {
        require(audioItag > 0) { "Audio itag must be positive" }
        require(videoItag == null || videoItag > 0 && videoItag != audioItag) {
            "Video itag must be positive and distinct from audio"
        }
        require(audioItag in session.selectedItags) {
            "The SABR session does not contain the selected audio track"
        }
        require(videoItag == null || videoItag in session.selectedItags) {
            "The SABR session does not contain the selected video track"
        }
        require(session.selectedItags == setOfNotNull(audioItag, videoItag)) {
            "The SABR session contains tracks not selected by this MediaSource"
        }
    }

    /** Music/audio-only entry point. */
    fun createAudioMediaSource(mediaItem: MediaItem): MediaSource =
        progressive(audioItag, mediaItem)

    /** Video entry point: audio and video remain independent, synchronized tracks. */
    fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val video = videoItag ?: return createAudioMediaSource(mediaItem)
        val audioItem = MediaItem.Builder()
            .setMediaId("${mediaItem.mediaId}:sabr-audio")
            .setUri(mediaItem.localConfiguration?.uri ?: android.net.Uri.EMPTY)
            .build()
        val videoItem = MediaItem.Builder()
            .setMediaId("${mediaItem.mediaId}:sabr-video")
            .setUri(mediaItem.localConfiguration?.uri ?: android.net.Uri.EMPTY)
            .build()
        return MergingMediaSource(
            progressive(video, videoItem),
            progressive(audioItag, audioItem)
        )
    }

    private fun progressive(itag: Int, item: MediaItem): MediaSource =
        ProgressiveMediaSource.Factory(session.dataSourceFactory(itag))
            .createMediaSource(item)
}

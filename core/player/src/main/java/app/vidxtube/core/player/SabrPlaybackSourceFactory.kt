package app.vidxtube.core.player

import android.content.Context
import android.os.Build
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import com.newtube.sabr.SabrMediaSource
import com.newtube.sabr.SabrStreamInfo
import java.util.Locale

/** Converts validated, in-memory InnerTubeX VOD bootstrap metadata into NewTube's Media3 source. */
@UnstableApi
object SabrPlaybackSourceFactory {
    fun create(context: Context, metadata: SabrPlaybackMetadata, item: MediaItem): MediaSource = try {
        createOwned(context, metadata, item)
    } finally {
        metadata.clearProofToken()
    }

    private fun createOwned(context: Context, metadata: SabrPlaybackMetadata, item: MediaItem): MediaSource {
        require(!metadata.isDynamic) { "Live SABR is not supported by the imported VOD engine" }
        require(!metadata.requiresProofOfOriginToken || metadata.hasProofToken()) {
            "SABR proof-of-origin token is required but unavailable"
        }
        val videoId = requireNotNull(metadata.videoId) { "SABR video identity is missing" }
        val durationUs = Math.multiplyExact(requireNotNull(metadata.durationMs).also { require(it > 0L) }, 1_000L)
        val clientName = clientName(metadata.clientNameId)
        val clientVersion = requireNotNull(metadata.clientVersion?.takeIf(String::isNotBlank))
        val config = requireNotNull(metadata.streamerConfigBase64())
        val tracks = metadata.formats.mapNotNull(::toTrack)
        require(tracks.isNotEmpty()) { "SABR bootstrap has no supported Media3 tracks" }
        val token = metadata.takePoToken()
        val info = try {
            SabrStreamInfo(
                videoId, durationUs, metadata.endpoint, config, clientName, clientVersion,
                "Android", Build.VERSION.RELEASE ?: "unknown", tracks, token
            )
        } finally {
            token?.fill(0)
        }
        val headers = buildMap {
            metadata.requestUserAgent?.takeIf(String::isNotBlank)?.let { put("User-Agent", it) }
            metadata.requestOrigin?.takeIf(String::isNotBlank)?.let {
                put("Origin", it)
                put("Referer", "$it/")
            }
            put("Accept-Encoding", "identity")
        }
        return SabrMediaSource(
            info,
            SabrOkHttpDataSource.Factory(headers),
            DefaultBandwidthMeter.getSingletonInstance(context),
            item
        )
    }

    private fun toTrack(source: SabrPlaybackFormat): SabrStreamInfo.Track? {
        val itag = source.itag.takeIf { it > 0 } ?: return null
        val lastModified = source.lastModified?.takeIf { it > 0L } ?: return null
        val container = source.mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (container !in setOf(MimeTypes.VIDEO_MP4, MimeTypes.AUDIO_MP4, MimeTypes.VIDEO_WEBM, MimeTypes.AUDIO_WEBM)) return null
        val sampleMime = source.codecs?.let(MimeTypes::getMediaMimeType) ?: return null
        val trackType = MimeTypes.getTrackType(sampleMime)
        if (trackType != androidx.media3.common.C.TRACK_TYPE_AUDIO &&
            trackType != androidx.media3.common.C.TRACK_TYPE_VIDEO) return null
        if ((trackType == androidx.media3.common.C.TRACK_TYPE_AUDIO) != container.startsWith("audio/")) return null
        val builder = Format.Builder().setId(itag.toString())
            .setSampleMimeType(sampleMime).setContainerMimeType(container)
        source.bitrate?.takeIf { it > 0 }?.let { builder.setAverageBitrate(it).setPeakBitrate(it) }
        source.width?.takeIf { it > 0 }?.let(builder::setWidth)
        source.height?.takeIf { it > 0 }?.let(builder::setHeight)
        source.audioChannels?.takeIf { it > 0 }?.let(builder::setChannelCount)
        source.sampleRate?.takeIf { it > 0 }?.let(builder::setSampleRate)
        source.language?.takeIf(String::isNotBlank)?.let(builder::setLanguage)
        return runCatching {
            SabrStreamInfo.Track(builder.build(), lastModified, source.xtags, source.audioTrackId, source.isDrc)
        }.getOrNull()
    }

    private fun clientName(id: Int?): String = when (id) {
        1 -> "WEB"; 2 -> "MWEB"; 3 -> "ANDROID"; 5 -> "IOS"; 7 -> "TVHTML5"; 8 -> "TVLITE"
        10 -> "TVANDROID"; 14 -> "ANDROID_CREATOR"; 15 -> "IOS_CREATOR"; 16 -> "TVAPPLE"
        21 -> "ANDROID_MUSIC"; 23 -> "ANDROID_TV"; 26 -> "IOS_MUSIC"; 38 -> "ANDROID_LITE"
        43 -> "TVHTML5_CAST"; 57 -> "TVHTML5_AUDIO"; 61 -> "WEB_MUSIC"; 63 -> "TV_UNPLUGGED_ANDROID"
        67 -> "WEB_REMIX"; 101 -> "VISIONOS"
        else -> throw IllegalArgumentException("Unsupported SABR client identity")
    }
}

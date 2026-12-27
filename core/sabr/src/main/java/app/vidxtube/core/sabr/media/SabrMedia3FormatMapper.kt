package app.vidxtube.core.sabr.media

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import app.vidxtube.core.sabr.manifest.SabrManifestFormat

/** Android-independent, validated projection of manifest fields used to construct Media3 Format. */
data class SabrMedia3FormatSpec(
    val id: String,
    val sampleMimeType: String,
    val codecs: String?,
    val bitrate: Int?,
    val width: Int?,
    val height: Int?,
    val channelCount: Int?,
    val sampleRate: Int?,
    val language: String?
)

/** Converts verified manifest format metadata into Media3's immutable Format model. */
@OptIn(markerClass = [UnstableApi::class])
object SabrMedia3FormatMapper {
    fun toSpec(source: SabrManifestFormat): SabrMedia3FormatSpec? {
        val mimeType = source.mimeType?.substringBefore(';')?.trim()?.takeIf { it.contains('/') } ?: return null
        return SabrMedia3FormatSpec(
            id = source.stableIdentity,
            sampleMimeType = mimeType,
            codecs = source.codecs?.takeIf { it.isNotBlank() },
            bitrate = source.bitrate?.takeIf { it > 0 },
            width = source.width?.takeIf { it > 0 },
            height = source.height?.takeIf { it > 0 },
            channelCount = source.audioChannels?.takeIf { it > 0 },
            sampleRate = source.sampleRate?.takeIf { it > 0 },
            language = source.language?.takeIf { it.isNotBlank() }
        )
    }

    /** Must run in Android runtime: Media3 Format normalizes language via android.text.TextUtils. */
    fun toFormat(source: SabrManifestFormat): Format? {
        val spec = toSpec(source) ?: return null
        val builder = Format.Builder().setId(spec.id).setSampleMimeType(spec.sampleMimeType)
        spec.codecs?.let(builder::setCodecs)
        spec.bitrate?.let(builder::setAverageBitrate)
        spec.width?.let(builder::setWidth)
        spec.height?.let(builder::setHeight)
        spec.channelCount?.let(builder::setChannelCount)
        spec.sampleRate?.let(builder::setSampleRate)
        spec.language?.let(builder::setLanguage)
        return builder.build()
    }

    fun videoFormats(formats: List<SabrManifestFormat>): List<Format> =
        formats.filter { it.isVideo }.mapNotNull(::toFormat)

    fun audioFormats(formats: List<SabrManifestFormat>): List<Format> =
        formats.filter { it.isAudio }.mapNotNull(::toFormat)
}

package app.vidxtube.core.sabr.media

import androidx.media3.common.Format
import app.vidxtube.core.sabr.manifest.SabrManifestFormat

/** Converts verified manifest format metadata into Media3's immutable Format model. */
object SabrMedia3FormatMapper {
    fun toFormat(source: SabrManifestFormat): Format? {
        val mimeType = source.mimeType?.substringBefore(';')?.trim()?.takeIf { it.contains('/') } ?: return null
        val builder = Format.Builder().setId(source.stableIdentity).setSampleMimeType(mimeType)
        source.codecs?.takeIf { it.isNotBlank() }?.let(builder::setCodecs)
        source.bitrate?.takeIf { it > 0 }?.let(builder::setAverageBitrate)
        source.width?.takeIf { it > 0 }?.let(builder::setWidth)
        source.height?.takeIf { it > 0 }?.let(builder::setHeight)
        source.audioChannels?.takeIf { it > 0 }?.let(builder::setChannelCount)
        source.sampleRate?.takeIf { it > 0 }?.let(builder::setSampleRate)
        source.language?.takeIf { it.isNotBlank() }?.let(builder::setLanguage)
        return builder.build()
    }
    fun videoFormats(formats: List<SabrManifestFormat>): List<Format> = formats.filter { it.isVideo }.mapNotNull(::toFormat)
    fun audioFormats(formats: List<SabrManifestFormat>): List<Format> = formats.filter { it.isAudio }.mapNotNull(::toFormat)
}

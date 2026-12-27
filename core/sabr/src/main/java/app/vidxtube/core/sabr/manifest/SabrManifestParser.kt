package app.vidxtube.core.sabr.manifest

import app.vidxtube.core.sabr.protocol.SabrFormatId
import java.io.StringReader
import java.net.URI
import java.time.Duration
import java.util.Base64
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** Parsed SABR manifest metadata. Ephemeral endpoint/config values are redacted from toString(). */
class SabrManifestDescriptor internal constructor(
    val durationMs: Long?,
    val isDynamic: Boolean,
    val formats: List<SabrManifestFormat>,
    val baseUrls: List<SabrBaseUrl>,
    val warnings: List<String>,
    val hasProofOfOriginToken: Boolean,
    private val streamingEndpoint: String?,
    private val ustreamerConfig: String?
) {
    val isSabr: Boolean get() = formats.isNotEmpty() || baseUrls.isNotEmpty() || streamingEndpoint != null
    fun endpointForTransport(): String? = streamingEndpoint
    fun ustreamerConfigForRequest(): String? = ustreamerConfig
    override fun toString(): String =
        "SabrManifestDescriptor(durationMs=$durationMs, isDynamic=$isDynamic, formats=${formats.size}, baseUrls=${baseUrls.size}, hasProofOfOriginToken=$hasProofOfOriginToken, endpoint=[REDACTED], ustreamerConfig=[REDACTED])"
}

data class SabrManifestFormat(
    val formatId: SabrFormatId, val mimeType: String?, val codecs: String?,
    val width: Int?, val height: Int?, val bitrate: Int?, val quality: String?,
    val qualityLabel: String?, val audioTrackId: String?, val language: String?,
    val audioChannels: Int?, val sampleRate: Int?, val durationMs: Long?,
    val initRangeStart: Long?, val initRangeEnd: Long?,
    val indexRangeStart: Long?, val indexRangeEnd: Long?, val isDrc: Boolean
) {
    val isVideo: Boolean get() = mimeType?.startsWith("video/") == true || (width ?: 0) > 0
    val isAudio: Boolean get() = mimeType?.startsWith("audio/") == true || (!isVideo && audioChannels != null)
    val stableIdentity: String
        get() = listOf(formatId.itag, formatId.lastModified ?: "", formatId.xtags ?: "", audioTrackId ?: "", if (isDrc) "drc" else "").joinToString(":")
}

data class SabrBaseUrl(val kind: String, val formatKey: String?)

object SabrManifestParser {
    private const val SABR_SCHEME = "urn:youtube:sabr"
    private const val MAX_MANIFEST_CHARS = 2 * 1024 * 1024
    private const val MAX_PROPERTY_BYTES = 1024 * 1024
    private const val MAX_FORMATS = 256

    fun parse(mpd: String): SabrManifestDescriptor {
        require(mpd.isNotBlank()) { "DASH manifest is empty" }
        require(mpd.length <= MAX_MANIFEST_CHARS) { "DASH manifest exceeds configured size limit" }
        val warnings = mutableListOf<String>()
        var durationMs: Long? = null
        var dynamic = false
        var payload: JsonObject? = null
        val baseUrls = linkedSetOf<SabrBaseUrl>()
        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                setXIncludeAware(false)
                isExpandEntityReferences = false
            }
            val document = factory.newDocumentBuilder().parse(InputSource(StringReader(mpd)))
            val root = document.documentElement
            dynamic = root.getAttribute("type").equals("dynamic", ignoreCase = true)
            durationMs = root.getAttribute("mediaPresentationDuration").takeIf { it.isNotBlank() }?.let(::parseDuration)
            val properties = document.getElementsByTagNameNS("*", "SupplementalProperty")
            for (i in 0 until properties.length) {
                val element = properties.item(i) as? Element ?: continue
                if (element.getAttribute("schemeIdUri") != SABR_SCHEME) continue
                val value = element.getAttribute("value")
                if (value.isBlank()) continue
                try {
                    val decoded = Base64.getDecoder().decode(value)
                    require(decoded.size <= MAX_PROPERTY_BYTES) { "SABR supplemental payload exceeds limit" }
                    payload = Json.parseToJsonElement(decoded.toString(Charsets.UTF_8)) as? JsonObject
                        ?: throw IllegalArgumentException("SABR supplemental payload is not an object")
                } catch (_: Exception) {
                    warnings += "SABR supplemental property could not be decoded"
                }
                break
            }
            val nodes = document.getElementsByTagNameNS("*", "BaseURL")
            for (i in 0 until nodes.length) {
                val parsed = parseSabrBaseUrl(nodes.item(i)?.textContent?.trim().orEmpty())
                if (parsed != null) baseUrls += parsed
            }
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid or unsafe DASH manifest", error)
        }

        val formats = parseFormats(payload, warnings)
        val rawEndpoint = payload?.string("serverAbrStreamingUrl")
        val endpoint = rawEndpoint?.takeIf(::isSafeHttpsEndpoint)
        if (rawEndpoint != null && endpoint == null) warnings += "SABR streaming endpoint was rejected by URL validation"
        val rawConfig = payload?.string("ustreamerConfig")
        val config = rawConfig?.takeIf { it.length <= 512 * 1024 }
        if (rawConfig != null && config == null) warnings += "SABR streamer configuration exceeded its size limit"
        return SabrManifestDescriptor(
            durationMs, dynamic, formats, baseUrls.toList(), warnings.toList(),
            !payload?.string("poToken").isNullOrBlank(), endpoint, config
        )
    }

    private fun parseFormats(payload: JsonObject?, warnings: MutableList<String>): List<SabrManifestFormat> {
        if (payload == null) return emptyList()
        val result = LinkedHashMap<String, SabrManifestFormat>()
        listOf("adaptiveFormats", "formats").forEach { key ->
            val array = payload[key] as? JsonArray ?: return@forEach
            for (element in array) {
                val obj = element as? JsonObject ?: continue
                val itag = obj.int("itag")?.takeIf { it > 0 } ?: continue
                val audioTrack = obj["audioTrack"] as? JsonObject
                val formatId = SabrFormatId(itag, obj.long("lastModified") ?: obj.long("last_modified_ms"), obj.string("xtags") ?: obj.string("xTags"))
                val mime = obj.string("mimeType") ?: obj.string("mime_type") ?: obj.string("mime")
                val init = obj["initRange"] as? JsonObject
                val index = obj["indexRange"] as? JsonObject
                val format = SabrManifestFormat(
                    formatId, mime, obj.string("codecs"), obj.int("width"), obj.int("height"),
                    obj.int("bitrate") ?: obj.int("averageBitrate") ?: obj.int("average_bitrate"),
                    obj.string("quality"), obj.string("qualityLabel") ?: obj.string("quality_label"),
                    audioTrack?.string("id") ?: obj.string("audioTrackId"),
                    obj.string("language") ?: audioTrack?.string("displayName"),
                    obj.int("audioChannels") ?: obj.int("audio_channels"),
                    obj.int("audioSampleRate") ?: obj.int("audio_sample_rate"),
                    obj.long("approxDurationMs") ?: obj.long("approx_duration_ms"),
                    init?.long("start"), init?.long("end"), index?.long("start"), index?.long("end"),
                    obj.boolean("isDrc") ?: obj.boolean("is_drc") ?: false
                )
                result[format.stableIdentity] = format
                require(result.size <= MAX_FORMATS) { "SABR manifest contains too many formats" }
            }
        }
        if (result.isEmpty()) warnings += "SABR property contained no usable format entries"
        return result.values.toList()
    }

    private fun parseSabrBaseUrl(value: String): SabrBaseUrl? = try {
        val uri = URI(value)
        if (uri.scheme != "sabr" || uri.host !in setOf("video", "audio")) return null
        val key = uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("key=") }?.substringAfter("key=")
        SabrBaseUrl(uri.host, key?.takeIf { it.length <= 512 })
    } catch (_: Exception) { null }

    private fun isSafeHttpsEndpoint(value: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
    } catch (_: Exception) { false }

    private fun parseDuration(value: String): Long? = try {
        Duration.parse(value).toMillis().takeIf { it >= 0 }
    } catch (_: Exception) { null }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(key: String): Int? = this[key]?.primitiveText()?.toIntOrNull()
    private fun JsonObject.long(key: String): Long? = this[key]?.primitiveText()?.toLongOrNull()
    private fun JsonObject.boolean(key: String): Boolean? = (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
    private fun JsonElement.primitiveText(): String? = (this as? JsonPrimitive)?.content
}

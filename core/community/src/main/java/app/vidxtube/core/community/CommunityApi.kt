package app.vidxtube.core.community

import app.vidxtube.core.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class SponsorSegment(
    val startSeconds: Double,
    val endSeconds: Double,
    val category: String,
    val uuid: String = ""
)

data class ReturnDislikeStats(
    val likes: Long,
    val dislikes: Long,
    val rating: Double?
) {
    val likeRatioPercent: Double?
        get() = (likes + dislikes).takeIf { it > 0L }?.let { likes * 100.0 / it }
}

data class DeArrowTitleCandidate(val title: String, val original: Boolean, val votes: Int, val locked: Boolean, val uuid: String)
data class DeArrowThumbnailCandidate(val timestampSeconds: Double?, val original: Boolean, val votes: Int, val locked: Boolean, val uuid: String)

data class DeArrowBranding(
    val title: String?,
    val thumbnailTimestampSeconds: Double?,
    val thumbnailIsOriginal: Boolean,
    val titles: List<DeArrowTitleCandidate> = emptyList(),
    val thumbnails: List<DeArrowThumbnailCandidate> = emptyList()
)

object SponsorCategories {
    val all = listOf("sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "music_offtopic")
    val defaults = setOf("sponsor", "selfpromo", "interaction", "intro", "outro")
}

/**
 * Small process-local DeArrow cache. Entries are bounded and expire so stale
 * community branding cannot remain selected indefinitely.
 */
internal class DeArrowBrandingCache(
    private val maxEntries: Int = 256,
    private val ttlMs: Long = 15L * 60L * 1000L
) {
    private data class Entry(val value: DeArrowBranding, val storedAtMs: Long)
    private val entries = object : LinkedHashMap<String, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    init {
        require(maxEntries > 0)
        require(ttlMs > 0L)
    }

    @Synchronized
    fun get(videoId: String, nowMs: Long): DeArrowBranding? {
        val entry = entries[videoId] ?: return null
        if (nowMs < entry.storedAtMs || nowMs - entry.storedAtMs >= ttlMs) {
            entries.remove(videoId)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(videoId: String, value: DeArrowBranding, nowMs: Long) {
        entries[videoId] = Entry(value, nowMs)
    }

    @Synchronized
    fun size(): Int = entries.size
}

/** Optional community services. Failures are isolated and never block playback. */
class CommunityApi {
    private val deArrowCache = DeArrowBrandingCache()
    /**
     * SponsorBlock's hash-prefix endpoint returns records for every video sharing the
     * same four-character SHA-256 prefix. Filtering by the complete video ID is mandatory.
     */
    suspend fun sponsorSegments(
        videoId: String,
        categories: Set<String> = SponsorCategories.defaults
    ): Result<List<SponsorSegment>> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val allowed = categories.intersect(SponsorCategories.all.toSet())
            if (allowed.isEmpty()) return@safeResult emptyList()
            val hash = sha256(videoId).take(4)
            val url = "https://sponsor.ajay.app/api/skipSegments/$hash".toHttpUrl().newBuilder()
                .addQueryParameter("categories", JSONArray(allowed.toList()).toString())
                .addQueryParameter("actionTypes", "[\"skip\"]")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "VidxSrot/1.0.0 (Android)")
                .build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use emptyList()
                check(response.isSuccessful) { "SponsorBlock HTTP ${response.code}" }
                parseSponsorSegments(response.body?.string().orEmpty(), videoId)
            }
        }
    }

    /** Submit an explicit up/down vote for a loaded SponsorBlock segment. */
    suspend fun submitSponsorSegment(
        videoId: String, userId: String, startSeconds: Double, endSeconds: Double,
        category: String, videoDurationSeconds: Double? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        safeResult {
            require(isValidSponsorSegmentDraft(videoId, userId, startSeconds, endSeconds, category, videoDurationSeconds)) {
                "Invalid SponsorBlock segment"
            }
            val body = JSONObject()
                .put("videoID", videoId).put("userID", userId).put("service", "YouTube")
                .put("segments", JSONArray().put(JSONObject()
                    .put("segment", JSONArray().put(startSeconds).put(endSeconds)).put("category", category)))
            if (videoDurationSeconds != null) body.put("videoDuration", videoDurationSeconds)
            val request = Request.Builder().url("https://sponsor.ajay.app/api/skipSegments")
                .header("User-Agent", "VidXtube/0.1.0 (Android)")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) {
                    val detail = response.body?.string()?.take(240).orEmpty()
                    "SponsorBlock submission HTTP ${response.code}${if (detail.isBlank()) "" else ": $detail"}"
                }
            }
        }
    }

    suspend fun voteOnSponsorSegmentCategory(uuid: String, userId: String, category: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                val url = sponsorCategoryVoteUrl(uuid, userId, category)
                    ?: throw IllegalArgumentException("Invalid SponsorBlock category vote")
                val request = Request.Builder().url(url)
                    .header("User-Agent", "VidXtube/0.1.0 (Android)")
                    .post(ByteArray(0).toRequestBody()).build()
                HttpClientProvider.client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "SponsorBlock category vote HTTP ${response.code}" }
                }
            }
        }

    suspend fun voteOnSponsorSegment(uuid: String, userId: String, upvote: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                val url = sponsorVoteUrl(uuid, userId, upvote)
                    ?: throw IllegalArgumentException("Invalid SponsorBlock vote identity")
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "VidxSrot/1.0.0 (Android)")
                    .post(ByteArray(0).toRequestBody())
                    .build()
                HttpClientProvider.client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "SponsorBlock vote HTTP ${response.code}" }
                }
            }
        }

    suspend fun returnDislikeStats(videoId: String): Result<ReturnDislikeStats?> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val url = "https://returnyoutubedislikeapi.com/votes".toHttpUrl().newBuilder()
                .addQueryParameter("videoId", videoId).build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "VidxSrot/1.0.0 (Android)").build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val json = JSONObject(response.body?.string().orEmpty())
                val likes = json.optLong("likes", -1L)
                val dislikes = json.optLong("dislikes", -1L)
                if (likes < 0L || dislikes < 0L || json.optBoolean("deleted", false)) null
                else ReturnDislikeStats(likes, dislikes, json.optDouble("rating").takeIf { it.isFinite() })
            }
        }
    }

    suspend fun deArrowBranding(videoId: String): Result<DeArrowBranding?> = withContext(Dispatchers.IO) {
        try {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            deArrowCache.get(videoId, System.currentTimeMillis())?.let {
                return@withContext Result.success(it)
            }
            val url = "https://sponsor.ajay.app/api/branding".toHttpUrl().newBuilder()
                .addQueryParameter("videoID", videoId).build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "VidxSrot/1.0.0 (Android)").build()
            var lastFailure: Exception? = null
            repeat(3) { attempt ->
                try {
                    HttpClientProvider.client.newCall(request).execute().use { response ->
                        if (response.code == 404) return@withContext Result.success(null)
                        if (response.isSuccessful) {
                            val parsed = parseDeArrowBranding(response.body?.string().orEmpty())
                            deArrowCache.put(videoId, parsed, System.currentTimeMillis())
                            return@withContext Result.success(parsed)
                        }
                        if (response.code != 429 && response.code !in 500..599) {
                            return@withContext Result.success(null)
                        }
                        lastFailure = IOException("DeArrow HTTP ${response.code}")
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    lastFailure = error
                }
                if (attempt < 2) delay(200L * (attempt + 1))
            }
            Result.failure(lastFailure ?: IOException("DeArrow request failed"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun voteDeArrowTitle(videoId: String, userId: String, title: String, downvote: Boolean, original: Boolean = false): Result<Unit> =
        postDeArrowBranding(videoId, userId, JSONObject().put("title", JSONObject().put("title", title).put("original", original)), downvote)

    suspend fun submitDeArrowTitle(videoId: String, userId: String, title: String): Result<Unit> =
        postDeArrowBranding(videoId, userId, JSONObject().put("title", JSONObject().put("title", title).put("original", false)), false)

    suspend fun voteDeArrowThumbnail(videoId: String, userId: String, candidate: DeArrowThumbnailCandidate, downvote: Boolean): Result<Unit> {
        val thumbnail = if (candidate.original) JSONObject().put("original", true)
            else JSONObject().put("original", false).put("timestamp", candidate.timestampSeconds)
        return postDeArrowBranding(videoId, userId, JSONObject().put("thumbnail", thumbnail), downvote)
    }

    suspend fun submitDeArrowThumbnail(videoId: String, userId: String, timestampSeconds: Double): Result<Unit> {
        if (!timestampSeconds.isFinite() || timestampSeconds < 0.0) {
            return Result.failure(IllegalArgumentException("Invalid thumbnail timestamp"))
        }
        val thumbnail = JSONObject().put("original", false).put("timestamp", timestampSeconds)
        return postDeArrowBranding(videoId, userId, JSONObject().put("thumbnail", thumbnail), false)
    }

    private suspend fun postDeArrowBranding(videoId: String, userId: String, submission: JSONObject, downvote: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            safeResult {
                require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
                require(userId.matches(Regex("[A-Fa-f0-9-]{36}"))) { "Invalid local user identity" }
                val body = JSONObject()
                    .put("videoID", videoId)
                    .put("userID", userId)
                    .put("userAgent", "VidXtube/0.1.0 (Android)")
                    .put("service", "YouTube")
                    .put("downvote", downvote)
                    .put("autoLock", false)
                    .put("wasWarned", true)
                    .put("casualMode", false)
                submission.keys().forEach { key -> body.put(key, submission.get(key)) }
                val request = Request.Builder()
                    .url("https://sponsor.ajay.app/api/branding")
                    .header("User-Agent", "VidXtube/0.1.0 (Android)")
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                HttpClientProvider.client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "DeArrow submission HTTP ${response.code}: ${response.body?.string()?.take(240).orEmpty()}" }
                }
            }
        }

    fun deArrowThumbnailUrl(videoId: String, timestampSeconds: Double): String? {
        if (!videoId.matches(Regex("[A-Za-z0-9_-]{6,20}")) ||
            !timestampSeconds.isFinite() || timestampSeconds < 0.0) return null
        return "https://dearrow-thumb.ajay.app/api/v1/getThumbnail".toHttpUrl().newBuilder()
            .addQueryParameter("videoID", videoId)
            .addQueryParameter("time", timestampSeconds.toString())
            .build().toString()
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private inline fun <T> safeResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
}

/** Pure response parser so the exact-video filter can be regression-tested. */
internal fun parseSponsorSegments(payload: String, requestedVideoId: String): List<SponsorSegment> {
    // kotlinx.serialization is a real JVM JSON implementation. Android's platform
    // org.json stubs throw "Method ... not mocked" in local unit tests.
    val videos = Json.parseToJsonElement(payload).jsonArray
    val output = ArrayList<SponsorSegment>()
    for (entry in videos) {
        val video = entry as? JsonObject ?: continue
        val returnedVideoId = (video["videoID"] as? JsonPrimitive)?.contentOrNull
        if (returnedVideoId != requestedVideoId) continue
        val segments = video["segments"] as? JsonArray ?: continue
        for (segmentElement in segments) {
            val item = segmentElement as? JsonObject ?: continue
            val action = (item["actionType"] as? JsonPrimitive)?.contentOrNull
            if (action != "skip") continue
            val range = item["segment"] as? JsonArray ?: continue
            if (range.size < 2) continue
            val start = (range.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: continue
            val end = (range.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: continue
            if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) continue
            val category = (item["category"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val uuid = (item["UUID"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            output += SponsorSegment(start, end, category, uuid)
        }
    }
    return output.sortedBy { it.startSeconds }
}

internal fun sponsorVoteUrl(uuid: String, userId: String, upvote: Boolean): okhttp3.HttpUrl? {
    if (!uuid.matches(Regex("[A-Fa-f0-9-]{16,128}"))) return null
    if (!userId.matches(Regex("[A-Fa-f0-9-]{36}"))) return null
    return "https://sponsor.ajay.app/api/voteOnSponsorTime".toHttpUrl().newBuilder()
        .addQueryParameter("UUID", uuid)
        .addQueryParameter("userID", userId)
        .addQueryParameter("type", if (upvote) "1" else "0")
        .build()
}

internal fun parseDeArrowBranding(payload: String): DeArrowBranding {
    val root = Json.parseToJsonElement(payload) as? JsonObject ?: return DeArrowBranding(null, null, true)
    val titles = (root["titles"] as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val title = (item["title"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        val clean = cleanDeArrowTitle(title) ?: return@mapNotNull null
        DeArrowTitleCandidate(
            clean,
            (item["original"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
            (item["votes"] as? JsonPrimitive)?.intOrNull ?: -1,
            (item["locked"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
            (item["UUID"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        )
    }
    val thumbnails = (root["thumbnails"] as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val original = (item["original"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
        val timestamp = (item["timestamp"] as? JsonPrimitive)?.doubleOrNull
        if (!original && (timestamp == null || !timestamp.isFinite() || timestamp < 0.0)) return@mapNotNull null
        DeArrowThumbnailCandidate(
            timestamp, original,
            (item["votes"] as? JsonPrimitive)?.intOrNull ?: -1,
            (item["locked"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
            (item["UUID"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        )
    }
    val trustedTitle = titles.firstOrNull { (it.locked || it.votes >= 0) && !it.original }?.title
    val trustedThumbnail = thumbnails.firstOrNull { it.locked || it.votes >= 0 }
    return DeArrowBranding(trustedTitle, trustedThumbnail?.timestampSeconds?.takeUnless { trustedThumbnail.original },
        trustedThumbnail?.original ?: true, titles, thumbnails)
}

internal fun cleanDeArrowTitle(raw: String): String? {
    val cleaned = raw.replace(Regex("(^|\\s)>(?=\\S)"), "\$1").trim()
    return cleaned.takeIf { it.isNotBlank() }
}


fun isValidSponsorSegmentDraft(
    videoId: String, userId: String, startSeconds: Double, endSeconds: Double,
    category: String, videoDurationSeconds: Double? = null
): Boolean {
    if (!videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) return false
    if (!userId.matches(Regex("[A-Fa-f0-9-]{36}"))) return false
    if (category !in SponsorCategories.all) return false
    if (!startSeconds.isFinite() || !endSeconds.isFinite() || startSeconds < 0.0 || endSeconds <= startSeconds) return false
    if (videoDurationSeconds != null &&
        (!videoDurationSeconds.isFinite() || videoDurationSeconds <= 0.0 || endSeconds > videoDurationSeconds)) return false
    return true
}

internal fun sponsorCategoryVoteUrl(uuid: String, userId: String, category: String): okhttp3.HttpUrl? {
    if (!uuid.matches(Regex("[A-Fa-f0-9-]{16,128}"))) return null
    if (!userId.matches(Regex("[A-Fa-f0-9-]{36}"))) return null
    if (category !in SponsorCategories.all) return null
    return "https://sponsor.ajay.app/api/voteOnSponsorTime".toHttpUrl().newBuilder()
        .addQueryParameter("UUID", uuid).addQueryParameter("userID", userId)
        .addQueryParameter("category", category).build()
}

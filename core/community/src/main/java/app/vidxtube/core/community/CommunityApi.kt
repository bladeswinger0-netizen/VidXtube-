package app.vidxtube.core.community

import app.vidxtube.core.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class SponsorSegment(
    val startSeconds: Double,
    val endSeconds: Double,
    val category: String,
    val uuid: String = ""
)

object SponsorCategories {
    val all = listOf("sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "music_offtopic")
    val defaults = setOf("sponsor", "selfpromo", "interaction", "intro", "outro")
}

/** Optional community services. Failures are isolated and never block playback. */
class CommunityApi {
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
                .header("User-Agent", "VidXtube/0.2.0 (Android)")
                .build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use emptyList()
                check(response.isSuccessful) { "SponsorBlock HTTP ${response.code}" }
                parseSponsorSegments(response.body?.string().orEmpty(), videoId)
            }
        }
    }

    suspend fun returnDislike(videoId: String): Result<Long?> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val url = "https://returnyoutubedislikeapi.com/votes".toHttpUrl().newBuilder()
                .addQueryParameter("videoId", videoId)
                .build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "VidXtube/0.2.0 (Android)").build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONObject(response.body?.string().orEmpty()).optLong("dislikes").takeIf { it > 0L }
            }
        }
    }

    suspend fun deArrowTitle(videoId: String): Result<String?> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val url = "https://sponsor.ajay.app/api/branding".toHttpUrl().newBuilder()
                .addQueryParameter("videoID", videoId).build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "VidXtube/0.2.0 (Android)").build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val candidate = JSONObject(response.body?.string().orEmpty())
                    .optJSONArray("titles")?.optJSONObject(0) ?: return@use null
                if (candidate.optBoolean("original", false)) return@use null
                cleanDeArrowTitle(candidate.optString("title"))
            }
        }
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

internal fun cleanDeArrowTitle(raw: String): String? {
    val cleaned = raw.replace(Regex("(^|\\s)>(?=\\S)"), "\$1").trim()
    return cleaned.takeIf { it.isNotBlank() }
}

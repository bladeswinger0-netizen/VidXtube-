package app.vidxtube.core.community

import app.vidxtube.core.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

 data class SponsorSegment(val startSeconds: Double, val endSeconds: Double, val category: String)

/** Optional community services. Failures are isolated and never block playback. */
class CommunityApi {
    suspend fun sponsorSegments(videoId: String): Result<List<SponsorSegment>> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val hash = sha256(videoId).take(4)
            val url = HttpUrl.Builder().scheme("https").host("sponsor.ajay.app")
                .addPathSegments("api/skipSegments/$hash")
                .addQueryParameter("categories", "[\"sponsor\",\"selfpromo\",\"intro\",\"outro\",\"interaction\"]")
                .build()
            val request = Request.Builder().url(url).header("User-Agent", "VidXtube/1.0 (Android)").build()
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use emptyList()
                check(response.isSuccessful) { "SponsorBlock HTTP ${response.code}" }
                val array = JSONArray(response.body?.string().orEmpty())
                (0 until array.length()).mapNotNull { i ->
                    val item = array.optJSONObject(i) ?: return@mapNotNull null
                    val segment = item.optJSONArray("segment") ?: return@mapNotNull null
                    if (segment.length() < 2) return@mapNotNull null
                    val start = segment.optDouble(0, Double.NaN)
                    val end = segment.optDouble(1, Double.NaN)
                    if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) return@mapNotNull null
                    SponsorSegment(start, end, item.optString("category"))
                }.sortedBy { it.startSeconds }
            }
        }
    }

    suspend fun returnDislike(videoId: String): Result<Long?> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val url = HttpUrl.Builder().scheme("https").host("returnyoutubedislikeapi.com")
                .addPathSegments("votes").addQueryParameter("videoId", videoId).build()
            val req = Request.Builder().url(url).header("User-Agent", "VidXtube/1.0 (Android)").build()
            HttpClientProvider.client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONObject(response.body?.string().orEmpty()).optLong("dislikes").takeIf { it > 0L }
            }
        }
    }

    suspend fun deArrowTitle(videoId: String): Result<String?> = withContext(Dispatchers.IO) {
        safeResult {
            require(videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) { "Invalid video ID" }
            val url = HttpUrl.Builder().scheme("https").host("sponsor.ajay.app")
                .addPathSegments("api/branding").addQueryParameter("videoID", videoId).build()
            val req = Request.Builder().url(url).header("User-Agent", "VidXtube/1.0 (Android)").build()
            HttpClientProvider.client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONObject(response.body?.string().orEmpty()).optJSONArray("titles")
                    ?.optJSONObject(0)?.optString("title")?.takeIf { it.isNotBlank() }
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

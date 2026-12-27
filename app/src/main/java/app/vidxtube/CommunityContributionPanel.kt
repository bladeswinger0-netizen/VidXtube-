package app.vidxtube

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.vidxtube.core.community.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

@Composable
internal fun CommunityContributionPanel(
    videoId: String, userId: String, currentPositionMs: Long, durationSeconds: Double?,
    branding: DeArrowBranding?, sponsorSegments: List<SponsorSegment>, api: CommunityApi,
    onBrandingRefresh: (DeArrowBranding?) -> Unit,
    onSponsorSegmentsRefresh: (List<SponsorSegment>) -> Unit
) {
    var titleDraft by remember(videoId, branding?.title) { mutableStateOf(branding?.title.orEmpty()) }
    var status by remember(videoId) { mutableStateOf<String?>(null) }
    var startSeconds by remember(videoId) { mutableStateOf("") }
    var endSeconds by remember(videoId) { mutableStateOf("") }
    var category by remember(videoId) { mutableStateOf("sponsor") }
    var categoryMenu by remember { mutableStateOf(false) }
    var preview by remember(videoId) { mutableStateOf<Bitmap?>(null) }
    var previewStatus by remember(videoId) { mutableStateOf("Preparing DeArrow preview…") }
    val scope = rememberCoroutineScope()
    val previewTimestamp = branding?.thumbnailTimestampSeconds

    suspend fun refreshBranding() { api.deArrowBranding(videoId).onSuccess(onBrandingRefresh) }
    suspend fun loadPreview() {
        val timestamp = previewTimestamp
        if (timestamp == null) {
            preview = null
            previewStatus = "No trusted custom thumbnail is available; the original remains in use."
            return
        }
        val url = api.deArrowThumbnailUrl(videoId, timestamp) ?: run {
            previewStatus = "Thumbnail preview URL is invalid."
            return
        }
        preview = null
        previewStatus = "Loading thumbnail preview…"
        var lastError = "Thumbnail preview unavailable."
        for (attempt in 0..2) {
            val bitmap = fetchDeArrowPreview(url)
            if (bitmap != null) {
                preview = bitmap
                previewStatus = "DeArrow thumbnail preview"
                return
            }
            lastError = "Preview is not ready yet (attempt ${attempt + 1}/3)."
            if (attempt < 2) delay(450L * (attempt + 1))
        }
        previewStatus = lastError
    }
    LaunchedEffect(videoId, previewTimestamp) { loadPreview() }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("DeArrow community", style = MaterialTheme.typography.titleSmall)
            Text("Community-selected titles and thumbnails. New contributions may need verification before they are trusted.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            preview?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = "DeArrow thumbnail preview",
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
            }
            Text(previewStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (previewTimestamp != null && preview == null) {
                TextButton(onClick = { scope.launch { loadPreview() } }) { Text("Retry thumbnail preview") }
            }
            OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it.take(180) },
                modifier = Modifier.fillMaxWidth(), label = { Text("Suggested video title") }, maxLines = 2)
            Button(enabled = titleDraft.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    status = "Submitting title…"
                    api.submitDeArrowTitle(videoId, userId, titleDraft.trim())
                        .onSuccess { status = "Title submitted; community verification may be required."; refreshBranding() }
                        .onFailure { status = it.localizedMessage ?: "Title submission rejected." }
                }
            }) { Text("Submit title") }
            branding?.titles?.take(5)?.forEach { candidate ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(candidate.title, style = MaterialTheme.typography.bodySmall)
                        Text("${candidate.votes} votes${if (candidate.locked) " · locked" else ""}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { scope.launch {
                        api.voteDeArrowTitle(videoId, userId, candidate.title, false, candidate.original)
                            .onSuccess { status = "Title upvote sent." }.onFailure { status = it.localizedMessage }
                    } }) { Text("↑") }
                    TextButton(onClick = { scope.launch {
                        api.voteDeArrowTitle(videoId, userId, candidate.title, true, candidate.original)
                            .onSuccess { status = "Title downvote sent." }.onFailure { status = it.localizedMessage }
                    } }) { Text("↓") }
                }
            }
            branding?.thumbnails?.take(5)?.forEach { candidate ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (candidate.original) "Original thumbnail" else "Frame at ${candidate.timestampSeconds}s",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { scope.launch {
                        api.voteDeArrowThumbnail(videoId, userId, candidate, false)
                            .onSuccess { status = "Thumbnail upvote sent." }.onFailure { status = it.localizedMessage }
                    } }) { Text("↑") }
                    TextButton(onClick = { scope.launch {
                        api.voteDeArrowThumbnail(videoId, userId, candidate, true)
                            .onSuccess { status = "Thumbnail downvote sent." }.onFailure { status = it.localizedMessage }
                    } }) { Text("↓") }
                }
            }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { scope.launch {
                val timestamp = currentPositionMs.coerceAtLeast(0L) / 1000.0
                status = "Submitting frame timestamp…"
                api.submitDeArrowThumbnail(videoId, userId, timestamp)
                    .onSuccess { status = "Thumbnail timestamp submitted; preview generation is asynchronous."; refreshBranding() }
                    .onFailure { status = it.localizedMessage ?: "Thumbnail submission rejected." }
            } }) { Text("Submit current playback frame") }
            status?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("SponsorBlock contributions", style = MaterialTheme.typography.titleSmall)
            Text("Mark a precise start and end, then submit one reviewed segment. Nothing is submitted automatically.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    startSeconds = String.format(java.util.Locale.US, "%.2f", currentPositionMs.coerceAtLeast(0L) / 1000.0)
                }) { Text("Mark start") }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    endSeconds = String.format(java.util.Locale.US, "%.2f", currentPositionMs.coerceAtLeast(0L) / 1000.0)
                }) { Text("Mark end") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = startSeconds, onValueChange = { startSeconds = it.take(12) },
                    modifier = Modifier.weight(1f), label = { Text("Start (s)") }, singleLine = true)
                OutlinedTextField(value = endSeconds, onValueChange = { endSeconds = it.take(12) },
                    modifier = Modifier.weight(1f), label = { Text("End (s)") }, singleLine = true)
            }
            Box {
                OutlinedButton(onClick = { categoryMenu = true }) { Text("Category: $category") }
                DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                    SponsorCategories.all.forEach { option ->
                        DropdownMenuItem(text = { Text(option.replace('_', ' ')) }, onClick = {
                            category = option; categoryMenu = false
                        })
                    }
                }
            }
            val start = startSeconds.toDoubleOrNull()
            val end = endSeconds.toDoubleOrNull()
            val validDraft = start != null && end != null &&
                isValidSponsorSegmentDraft(videoId, userId, start, end, category, durationSeconds)
            Button(enabled = validDraft, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    status = "Submitting SponsorBlock segment…"
                    api.submitSponsorSegment(videoId, userId, start!!, end!!, category, durationSeconds)
                        .onSuccess {
                            status = "Segment submitted. Moderation and community voting determine whether it appears."
                            startSeconds = ""; endSeconds = ""
                            api.sponsorSegments(videoId).onSuccess(onSponsorSegmentsRefresh)
                        }
                        .onFailure { status = it.localizedMessage ?: "Segment submission rejected." }
                }
            }) { Text("Submit segment") }
            sponsorSegments.take(8).forEach { segment ->
                var menu by remember(segment.uuid) { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${segment.category}: %.1f–%.1fs".format(segment.startSeconds, segment.endSeconds),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { menu = true }) { Text("Suggest category") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        SponsorCategories.all.filter { it != segment.category }.forEach { option ->
                            DropdownMenuItem(text = { Text(option.replace('_', ' ')) }, onClick = {
                                menu = false
                                scope.launch {
                                    api.voteOnSponsorSegmentCategory(segment.uuid, userId, option)
                                        .onSuccess { status = "Category vote submitted." }
                                        .onFailure { status = it.localizedMessage ?: "Category vote failed." }
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}

private suspend fun fetchDeArrowPreview(url: String): Bitmap? = withContext(Dispatchers.IO) {
    val connection = (URL(url).openConnection() as? HttpURLConnection) ?: return@withContext null
    try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 7_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "VidXtube/0.1.0 (Android)")
        connection.connect()
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
        if (!connection.contentType.orEmpty().startsWith("image/")) return@withContext null
        val declaredLength = connection.contentLengthLong
        if (declaredLength > 3L * 1024L * 1024L) return@withContext null
        val bytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > 3 * 1024 * 1024) return@use null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: return@withContext null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    } finally { connection.disconnect() }
}

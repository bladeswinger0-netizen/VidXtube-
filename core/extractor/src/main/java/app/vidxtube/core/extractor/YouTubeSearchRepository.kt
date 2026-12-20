package app.vidxtube.core.extractor

import app.vidxtube.core.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem

class YouTubeSearchRepository {

    suspend fun search(query: String): List<Video> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            require(cleanQuery.isNotEmpty()) {
                "Search query cannot be empty"
            }

            NewPipeRuntime.initialize()

            val service = ServiceList.YouTube
            val handler = service.searchQHFactory.fromQuery(cleanQuery)
            val extractor = service.getSearchExtractor(handler)

            extractor.fetchPage()

            val page = extractor.initialPage

            page.items
                .asSequence()
                .filter { it.infoType == InfoItem.InfoType.STREAM }
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { item ->
                    val url = item.url.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null

                    val thumbnails = item.thumbnails
                    val thumbnail = thumbnails.firstOrNull()?.url

                    val uploadDate = item.uploadDate
                        ?.instant
                        ?.toEpochMilli()

                    val duration = item.duration
                        .takeIf { it >= 0L }

                    val views = item.viewCount
                        .takeIf { it >= 0L }

                    val channelUrl = item.uploaderUrl
                    val channelId = channelUrl
                        ?.substringAfter("/channel/", "")
                        ?.substringBefore("/")
                        ?.takeIf { it.isNotBlank() }

                    val videoId = Regex(
                        """(?:youtu\.be/|youtube\.com/(?:watch\?v=|shorts/|embed/))([A-Za-z0-9_-]{11})"""
                    ).find(url)?.groupValues?.get(1) ?: url

                    Video(
                        id = videoId,
                        title = item.name,
                        channelId = channelId,
                        channelName = item.uploaderName
                            .takeIf { it.isNotBlank() },
                        thumbnailUrl = thumbnail,
                        durationSeconds = duration,
                        publishedAtEpochMs = uploadDate,
                        viewCount = views,
                        url = url
                    )
                }
                .toList()
        }
}

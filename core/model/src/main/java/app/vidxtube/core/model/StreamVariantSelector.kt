package app.vidxtube.core.model

/**
 * Resolves a previously selected resolution against a freshly extracted stream list.
 * Exact resolution wins; otherwise prefer the nearest lower resolution to avoid
 * silently increasing data use, then the nearest available resolution.
 */
object StreamVariantSelector {
    private val standardQualityHeights = listOf(4320, 2880, 2160, 1440, 1080, 720, 480, 360, 240, 144)

    /**
     * Maps extractor-reported dimensions to familiar YouTube quality tiers.
     * The original StreamVariant.height is never changed; playback still uses
     * the exact rendition returned by the provider.
     */
    fun standardQualityHeight(height: Int?): Int? {
        val actualHeight = height?.takeIf { it >= 144 } ?: return null
        return standardQualityHeights.firstOrNull { actualHeight >= it }
    }

    /** User-facing label for a familiar tier; never exposes extractor-specific heights. */
    fun standardQualityLabel(height: Int?): String? =
        standardQualityHeight(height)?.let { "${it}p" }

    /**
     * Returns the adaptive Auto option followed by one best rendition per
     * standard quality tier. This keeps odd source dimensions and duplicate
     * codec/frame-rate variants out of the user-facing quality list.
     */
    fun qualityOptionIndices(streams: List<StreamVariant>): List<Int> {
        val adaptive = streams.indices.firstOrNull { index ->
            isAdaptiveAuto(streams[index])
        }
        val fixed = streams.indices.filter { index -> isUsableFixedVideo(streams[index]) }
        // Preserve every extractor-provided rendition, including same-resolution
        // alternatives with different frame rates, codecs, or bitrates.
        val fixedOptions = fixed.sortedWith(
            compareByDescending<Int> { standardQualityHeight(streams[it].height) ?: 0 }
                .thenByDescending { streams[it].frameRate ?: 0 }
                .thenByDescending { streams[it].bitrate ?: 0L }
                .thenByDescending { streams[it].height ?: 0 }
        )
        return listOfNotNull(adaptive) + fixedOptions
    }
    /**
     * Auto prefers a real adaptive DASH/HLS manifest. If the provider only
     * supplies fixed renditions, choose the highest usable video rendition
     * instead of trusting extractor list order.
     */
    fun autoIndex(streams: List<StreamVariant>): Int {
        if (streams.isEmpty()) return -1
        val adaptive = streams.indices.filter { isAdaptiveAuto(streams[it]) }
        adaptive.firstOrNull { streams[it].deliveryType == DeliveryType.DASH }?.let { return it }
        adaptive.firstOrNull()?.let { return it }
        return streams.indices
            .filter { isUsableFixedVideo(streams[it]) }
            .maxWithOrNull(
                compareBy<Int> { streams[it].height ?: 0 }
                    .thenBy { streams[it].frameRate ?: 0 }
                    .thenBy { streams[it].bitrate ?: 0L }
            ) ?: -1
    }

    private fun isAdaptiveAuto(stream: StreamVariant): Boolean =
        stream.url.isNotBlank() && !stream.isAudioOnly && stream.height == null &&
            stream.deliveryType in setOf(DeliveryType.DASH, DeliveryType.HLS)

    private fun isUsableFixedVideo(stream: StreamVariant): Boolean =
        stream.url.isNotBlank() && !stream.isAudioOnly && (stream.height ?: 0) >= 144

    fun selectIndex(streams: List<StreamVariant>, preferredHeight: Int?): Int {
        if (streams.isEmpty()) return -1
        if (preferredHeight == null || preferredHeight <= 0) return autoIndex(streams)
        val usable = streams.indices.filter { isAdaptiveAuto(streams[it]) || isUsableFixedVideo(streams[it]) }
        if (usable.isEmpty()) return -1
        return usable.minWithOrNull(
            compareBy<Int> { index ->
                val height = streams[index].height ?: 0
                when {
                    height == preferredHeight -> 0
                    height in 1 until preferredHeight -> 1
                    height > preferredHeight -> 2
                    else -> 3
                }
            }.thenBy { index ->
                kotlin.math.abs((streams[index].height ?: 0) - preferredHeight)
            }.thenByDescending { index -> streams[index].frameRate ?: 0 }
        ) ?: 0
    }

    /**
     * Chooses a bounded fallback after the current rendition fails. Prefer the
     * next adaptive manifest when an adaptive source fails; for fixed quality,
     * step down to the closest lower resolution before trying an adaptive source.
     */
    fun fallbackIndex(streams: List<StreamVariant>, currentIndex: Int): Int? {
        if (currentIndex !in streams.indices) return null
        val current = streams[currentIndex]
        val otherAdaptive = streams.indices.filter { index ->
            index != currentIndex && isAdaptiveAuto(streams[index])
        }
        val fixed = streams.indices.filter { index ->
            index != currentIndex && isUsableFixedVideo(streams[index])
        }

        if (current.height == null) {
            return otherAdaptive.firstOrNull()
                ?: fixed.maxByOrNull { streams[it].height ?: 0 }
        }

        val lower = fixed.filter { (streams[it].height ?: 0) < current.height }
            .minByOrNull { current.height - (streams[it].height ?: 0) }
        return lower ?: otherAdaptive.firstOrNull()
    }
}

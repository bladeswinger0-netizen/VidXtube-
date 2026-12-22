package app.vidxtube.core.model

/**
 * Resolves a previously selected resolution against a freshly extracted stream list.
 * Exact resolution wins; otherwise prefer the nearest lower resolution to avoid
 * silently increasing data use, then the nearest available resolution.
 */
object StreamVariantSelector {
    fun selectIndex(streams: List<StreamVariant>, preferredHeight: Int?): Int {
        if (streams.isEmpty()) return -1
        if (preferredHeight == null || preferredHeight <= 0) return 0
        return streams.indices.minWithOrNull(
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
            index != currentIndex && streams[index].height == null &&
                streams[index].deliveryType in setOf(DeliveryType.DASH, DeliveryType.HLS)
        }
        val fixed = streams.indices.filter { index ->
            index != currentIndex && (streams[index].height ?: 0) > 0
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

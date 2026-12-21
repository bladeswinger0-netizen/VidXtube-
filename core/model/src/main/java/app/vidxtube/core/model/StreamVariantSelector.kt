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
}

package app.vidxtube

/** Typed top-level navigation for the independent Swarlyx shell. */
enum class SwarlyxRoute { DISCOVER, LIBRARY, QUEUE, HISTORY, PLAYLISTS }

object SwarlyxNavigationPolicy {
    fun navigate(route: SwarlyxRoute): List<SwarlyxRoute> =
        if (route == SwarlyxRoute.DISCOVER) listOf(SwarlyxRoute.DISCOVER)
        else listOf(SwarlyxRoute.DISCOVER, route)

    fun back(stack: List<SwarlyxRoute>): List<SwarlyxRoute> =
        if (stack.size > 1) listOf(SwarlyxRoute.DISCOVER)
        else stack.ifEmpty { listOf(SwarlyxRoute.DISCOVER) }
}

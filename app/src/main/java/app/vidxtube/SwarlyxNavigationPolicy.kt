package app.vidxtube

/**
 * Typed navigation contract for every Swarlyx in-shell destination.
 * Top-level sections stay rooted at Discover; detail and player surfaces are
 * pushed above the active section so Back returns to the exact prior context.
 */
enum class SwarlyxRoute {
    DISCOVER,
    LIBRARY,
    QUEUE,
    HISTORY,
    PLAYLISTS,
    PLAYLIST_DETAIL,
    ARTIST_DETAIL,
    COLLECTION_DETAIL,
    NOW_PLAYING,
    IMMERSIVE_LYRICS
}

object SwarlyxNavigationPolicy {
    private val topLevelRoutes = setOf(
        SwarlyxRoute.DISCOVER,
        SwarlyxRoute.LIBRARY,
        SwarlyxRoute.QUEUE,
        SwarlyxRoute.HISTORY,
        SwarlyxRoute.PLAYLISTS
    )

    fun navigate(route: SwarlyxRoute): List<SwarlyxRoute> =
        if (route == SwarlyxRoute.DISCOVER) listOf(SwarlyxRoute.DISCOVER)
        else listOf(SwarlyxRoute.DISCOVER, route)

    fun push(stack: List<SwarlyxRoute>, route: SwarlyxRoute): List<SwarlyxRoute> {
        val base = stack.ifEmpty { listOf(SwarlyxRoute.DISCOVER) }
        return if (base.lastOrNull() == route) base else base + route
    }

    fun back(stack: List<SwarlyxRoute>): List<SwarlyxRoute> =
        if (stack.size > 1) stack.dropLast(1)
        else listOf(SwarlyxRoute.DISCOVER)

    fun section(stack: List<SwarlyxRoute>): SwarlyxRoute =
        stack.lastOrNull { it in topLevelRoutes } ?: SwarlyxRoute.DISCOVER
}

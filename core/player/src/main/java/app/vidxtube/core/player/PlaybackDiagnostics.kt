package app.vidxtube.core.player

/**
 * Bounded, process-local playback events. Events carry no media identity, title,
 * URL, headers, exception text, or user/account data. Nothing is persisted or sent.
 */
enum class PlaybackDiagnosticEvent {
    BUFFERING, READY, ENDED, MEDIA_TRANSITION, PLAYER_ERROR, RECOVERY_REQUESTED
}

class PlaybackDiagnosticsBuffer(private val capacity: Int = DEFAULT_CAPACITY) {
    init { require(capacity > 0) }
    private val events = ArrayDeque<PlaybackDiagnosticEvent>(capacity)

    @Synchronized
    fun record(event: PlaybackDiagnosticEvent) {
        if (events.size == capacity) events.removeFirst()
        events.addLast(event)
    }

    @Synchronized
    fun snapshot(): List<PlaybackDiagnosticEvent> = events.toList()

    @Synchronized
    fun clear() = events.clear()

    companion object { const val DEFAULT_CAPACITY = 32 }
}

/** Shared in-memory diagnostics for the service and attached UI controller. */
object PlaybackDiagnostics {
    private val buffer = PlaybackDiagnosticsBuffer()
    fun record(event: PlaybackDiagnosticEvent) = buffer.record(event)
    fun snapshot(): List<PlaybackDiagnosticEvent> = buffer.snapshot()
}

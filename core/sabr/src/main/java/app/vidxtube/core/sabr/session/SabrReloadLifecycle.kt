package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata

/** Stable logical track identity; transient URLs and inventory positions are excluded. */
data class SabrFormatIdentityKey(
    val itag: Int,
    val mimeType: String?,
    val codecs: String?,
    val audioTrackId: String? = null
) {
    companion object {
        fun from(format: SabrPlaybackFormat) = SabrFormatIdentityKey(
            format.itag, format.mimeType, format.codecs, format.audioTrackId
        )
    }
}

/** Typed terminal reason so the app's waterfall can distinguish safe fallback causes. */
class SabrTerminalException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null
) : SabrSessionUnavailableException(message, cause) {
    enum class Reason {
        MISSING_RELOADER,
        RELOAD_BUDGET_EXHAUSTED,
        RELOAD_FAILED,
        INVALID_METADATA,
        TRACK_MISSING,
        GEOMETRY_MISMATCH
    }
}

/** Deterministic per-session finite state machine for bounded player-response reloads. */
class SabrReloadLifecycle(maxReloadAttempts: Int = SabrPlaybackSessionCoordinator.DEFAULT_MAX_RELOAD_ATTEMPTS) {
    enum class State { ACTIVE, RELOAD_REQUIRED, RELOADING, EXHAUSTED }

    private val initialBudget = maxReloadAttempts.also {
        require(it in 0..SabrPlaybackSessionCoordinator.MAX_RELOAD_ATTEMPTS) {
            "Invalid reload attempt limit"
        }
    }
    var remainingAttempts: Int = initialBudget
        private set
    var attemptsStarted: Int = 0
        private set
    var state: State = State.ACTIVE
        private set

    fun requireReload() {
        check(state == State.ACTIVE || state == State.RELOAD_REQUIRED) {
            "Reload cannot be requested from $state"
        }
        state = State.RELOAD_REQUIRED
    }

    fun beginReload() {
        if (state == State.EXHAUSTED && remainingAttempts == 0) {
            throw SabrTerminalException(
                SabrTerminalException.Reason.RELOAD_BUDGET_EXHAUSTED,
                "SABR reload retry budget exhausted"
            )
        }
        check(state == State.RELOAD_REQUIRED) { "Reload is not required" }
        if (remainingAttempts == 0) {
            state = State.EXHAUSTED
            throw SabrTerminalException(
                SabrTerminalException.Reason.RELOAD_BUDGET_EXHAUSTED,
                "SABR reload retry budget exhausted"
            )
        }
        remainingAttempts--
        attemptsStarted++
        state = State.RELOADING
    }

    fun succeed() {
        check(state == State.RELOADING) { "No reload is in progress" }
        state = State.ACTIVE
    }

    fun retryOrExhaust() {
        check(state == State.RELOADING) { "No reload is in progress" }
        state = if (remainingAttempts > 0) State.RELOAD_REQUIRED else State.EXHAUSTED
    }

    fun exhaust() { state = State.EXHAUSTED }
}

/**
 * Rebinds transport metadata only when every currently selected logical track
 * remains identical and its initialization/index geometry remains compatible.
 */
object SabrReloadTrackValidator {
    fun validate(
        currentMetadata: SabrPlaybackMetadata,
        refreshed: SabrReloadMaterial,
        audioItag: Int,
        videoItag: Int?
    ) {
        validateOne(currentMetadata, refreshed.metadata, audioItag)
        if (videoItag != null) validateOne(currentMetadata, refreshed.metadata, videoItag)
        if (refreshed.audioItag != audioItag || refreshed.videoItag != videoItag) {
            throw SabrTerminalException(
                SabrTerminalException.Reason.TRACK_MISSING,
                "Reloaded SABR selection changed an attached Media3 track"
            )
        }
    }

    private fun validateOne(
        current: SabrPlaybackMetadata,
        refreshed: SabrPlaybackMetadata,
        itag: Int
    ) {
        val old = current.formats.firstOrNull { it.itag == itag }
            ?: throw SabrTerminalException(
                SabrTerminalException.Reason.TRACK_MISSING,
                "Active SABR track $itag is missing from the current inventory"
            )
        val replacement = refreshed.formats.firstOrNull { it.itag == itag }
            ?: throw SabrTerminalException(
                SabrTerminalException.Reason.TRACK_MISSING,
                "Active SABR track $itag is missing after reload"
            )
        if (SabrFormatIdentityKey.from(old) != SabrFormatIdentityKey.from(replacement)) {
            throw SabrTerminalException(
                SabrTerminalException.Reason.TRACK_MISSING,
                "Reload changed the logical identity of active track $itag"
            )
        }
        if (old.initializationRange != replacement.initializationRange ||
            old.indexRange != replacement.indexRange ||
            old.endTimeTimescale != replacement.endTimeTimescale
        ) {
            throw SabrTerminalException(
                SabrTerminalException.Reason.GEOMETRY_MISMATCH,
                "Reload changed initialization/index geometry for active track $itag"
            )
        }
    }
}

# Swarlyx playback engine — recovery and transition status

## Current playback ownership

- One service-owned Media3 ExoPlayer and MediaSession serve both VidxSrot and Swarlyx.
- Swarlyx resolves and validates the immediate next audio track ahead of time. The resolved stream recipe is held only in memory and discarded when the queue context changes.
- Expiring stream URLs are not stored in Room, but the current service checkpoint does persist the active stream URI and request headers to restore a sticky service restart. That checkpoint behaviour is a known privacy/expiry-policy gap; it must be replaced with canonical-ID re-resolution before the app can claim that stream URLs are memory-only.
- A queue-end transition currently installs the next item through the app playback-command path. This is prepared-next-track playback, not a verified gapless Media3 playlist transition.
- Crossfade is not implemented. It must not be simulated with a second player or described as gapless.

## Bounded recovery

A recoverable stream failure is classified as either:
- an expired/forbidden signed stream (HTTP 403 or 410), which can trigger a fresh extraction; or
- a transient transport/server failure (HTTP 408, 425, 429, 5xx, or an I/O failure), which can enter the bounded recovery path.

For each media item, the app allows one fresh extraction followed by at most two available alternate-rendition attempts. The shared StreamRecoveryPolicy owns this budget for both Swarlyx and VidxSrot. Ordinary permanent 4xx responses do not qualify as transient failures. Recovery preserves the captured playhead and play/pause intent.

## Privacy-safe diagnostics

Playback diagnostics are held in a bounded process-local buffer. Events contain only coarse state transitions; no track title, canonical media ID, stream URL, request headers, user/account identifier, or exception message is retained. The buffer is not uploaded or persisted.

## Gapless implementation gate

The current service command accepts one media recipe and calls setMediaSource, replacing the active source. True gapless playback requires a coordinated playlist/source-queue contract: queue-item source construction with per-item headers and metadata, transition-driven UI/queue synchronization, stale-prefetch invalidation, and explicit protection against the existing end-of-item callback advancing the same queue twice. Until those pieces are implemented and tested together on the single player, gapless and crossfade remain unclaimed.

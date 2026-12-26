# Swarlyx playback engine — recovery, privacy and transition status

## Playback ownership and stream lifetime

- One service-owned Media3 ExoPlayer and MediaSession serve both VidxSrot and Swarlyx.
- Swarlyx resolves and validates one immediate successor ahead of time. The successor is inserted into the same service-owned Media3 playlist immediately after the current item; an older staged successor is removed before replacement.
- A successor must have a canonical 11-character YouTube media identity, differ from the active identity, and use an HTTPS stream URL. Recording matching and playable-audio filtering happen before the command is sent.
- In-memory prefetched stream recipes are bound to the active media ID, active stream URL and next queue identity, and expire after a conservative 15-minute monotonic-time window. A stale or clock-inconsistent entry is discarded and resolved again before playback; no signed URL is persisted.
- Signed stream URLs and request headers travel only in transient in-memory service commands and MediaItems. They are not written to the playback checkpoint, Room or diagnostics. The checkpoint stores stable identity/metadata, audio-only state, position and play intent. A sticky service restart without a fresh command is non-sticky so the Activity can re-resolve the stream.
- Media3 media-item transition callbacks synchronize the active Swarlyx selection and listening history. The staged playlist avoids manually replacing the active source at the natural end of each track.
- Repeat-one uses Media3 repeat-one. Repeat-all stages the next item in queue order, including wrap-around; a one-track repeat-all queue uses native repeat-one because no distinct successor exists. Shuffle order remains owned by the audio queue.
- This is a single-player playlist-transition foundation, **not a guarantee of bit-perfect or gapless playback**. Network buffering, decoder reinitialization, source/container behavior and device scheduling can still create audible gaps. Crossfade is not implemented and must not be simulated with a second player.

## Swarlyx seed radio and Up Next diversity

- Radio candidates come from YouTube Music's seed-based mix; the app does not invent genre labels or claim to infer a listener's mood.
- Candidate order is retained within each artist group, while groups are interleaved so one prolific artist does not cluster the top of Up Next.
- Stable artist/channel IDs are preferred for grouping, with normalized artist-name aliases retained as a cross-check when older queue entries lack IDs.
- Existing queue/seed tracks count toward the artist cap; duplicate media IDs and normalized duplicate uploads are removed while meaningful live, remix, cover and slowed versions remain distinct.
- The policy changes ordering only for diversity; YouTube Music remains the source of candidate relevance.

## Bounded recovery

A recoverable stream failure is classified as either an expired/forbidden signed stream (HTTP 403 or 410), which can trigger a fresh extraction, or a transient transport/server failure (HTTP 408, 425, 429, 5xx, or I/O failure), which can enter the bounded recovery path.

For each media item, the app allows one fresh extraction followed by at most two available alternate-rendition attempts. The shared StreamRecoveryPolicy owns this budget for both Swarlyx and VidxSrot. Ordinary permanent 4xx responses do not qualify as transient failures. Recovery preserves the captured playhead and play/pause intent.

## Privacy-safe diagnostics

Playback diagnostics are held in a bounded process-local buffer. Events contain only coarse state transitions; no track title, canonical media ID, stream URL, request headers, user/account identifier or exception message is retained. The buffer is not uploaded or persisted.

## Validation boundary

Unit tests and CI source/build gates cover queue policy, successor identity/URL validation, insertion position and playlist command wiring. GitHub CI cannot prove real-world gapless playback, YouTube stream availability, Bluetooth/headset behavior, OEM DSP compatibility, audio-focus behavior or process-death restoration. Those remain physical-device checks.


## Peak limiting

Swarlyx attempts Android API 28+ `DynamicsProcessing` as a post-EQ peak limiter on the active Media3 audio session (−0.5 dBFS threshold, 5 ms attack, 80 ms release, 20:1 ratio). Availability and enabled state are reported separately. This is platform DSP, not a software PCM limiter; actual limiter behaviour remains subject to OEM implementation and physical-device verification.

- Swarlyx additionally installs a per-player Media3 PCM sample-peak limiter before output. It links channels per frame, applies immediate gain reduction and a smooth 80 ms release, with a -1 dBFS sample ceiling. It does not add look-ahead latency and is not advertised as a true-peak/inter-sample limiter. Unsupported PCM encodings pass through; encoded passthrough/offload paths are not processed by this PCM chain. The optional Android DynamicsProcessing limiter remains a separate OEM effect, not the sole protection path.


## Transport URL hardening

- Media HTTP data sources retain Media3's same-protocol redirect behavior; cross-protocol redirects are not enabled, preventing an HTTPS stream from silently downgrading to HTTP.
- Caption resources are accepted only when they parse as HTTPS URLs with a real host, no embedded user-info credentials, a valid port, and no localhost/local hostname. Plain HTTP, malformed and local-host caption URLs are rejected before Media3 receives them.
- These are source-level safeguards; provider redirect behavior and playback still require device/network validation.

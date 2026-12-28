# Release roadmap and completion gates

## Included in this consolidated source package
- [x] Multi-module Android project and version catalog
- [x] Compose OLED-dark navigation shell, search, watch, home, explore, subscriptions and library
- [x] NewPipe search and watch extraction
- [x] Progressive combined streams, paired DASH video/audio streams, and HLS fallback
- [x] Media3 service-owned ExoPlayer and MediaSession; Compose MediaController connection
- [x] Mini-player collapse/expand, mini-player play/pause/stop and PiP source wiring
- [x] Quality menu sourced from actual extractor renditions, including explicit audio-only variants
- [x] Compatible NewPipe subtitle tracks attached to Media3 items for native caption selection
- [x] yt-dlp Android fallback adapter using the documented `getInfo(request)` path via reflection
- [x] Format-specific HTTP headers carried to the playback data source
- [x] NewPipe related items mapped to watch-page recommendations
- [x] Public channel RSS uploads and local subscriptions
- [x] Room-backed queue persistence, queue reorder/remove/play-next, history/resume, saved items and playlists
- [x] Explicit Room migrations 1 → 2 → 3
- [x] SponsorBlock segment retrieval and service-side automatic skipping
- [x] DeArrow title lookup, candidate voting, title submission and timestamp-thumbnail voting/submission; Return YouTube Dislike count display
- [x] Source tests, static source checks and Termux build verification script
- [x] Morphe static APK audit and VidXtube reconstruction/gap report

## Still required before a functional beta or release
- [x] Resolve dependencies and pass Android Gradle CI on GitHub Actions (2026-12-21)
- [x] Run unit tests, Android lint, debug APK assembly and unsigned release APK assembly in CI
- [ ] Re-run the verified CI build in the user's Termux/Android SDK environment if a local build is required
- [ ] Verify NewPipe `StreamInfo` API behavior and actual DASH URLs on device
- [ ] Verify yt-dlp 0.18.1 runtime initialization, QuickJS/native ABI, format metadata and stream headers on target ARM64 device
- [ ] Test merged DASH audio/video synchronization, seeking, quality switching, codecs and expired URL recovery on the target device
- [ ] Test background playback, notification controls, audio focus, task removal and PiP lifecycle
- [ ] Test Room migrations from real v1/v2 databases and process-death queue restoration
- [ ] Verify SponsorBlock segment timing, category preferences, seek-back behavior and no false skips
- [ ] Implement custom caption styling, bilingual captions, transcript export and caption preference persistence
- [x] Implement explicit SponsorBlock up/down voting for loaded community segments with a locally generated anonymous voter ID
- [x] Implement DeArrow candidate up/down voting, title submission and playback-timestamp thumbnail submission using the locally generated anonymous voter ID
- [x] Implement explicit SponsorBlock segment submission and category voting; bounded DeArrow thumbnail preview retry and watch-page preview rendering\n- [ ] Apply trusted DeArrow titles and thumbnails to feed cards with bounded caching/retry
- [ ] Implement RYD voting (read-only counts and like-ratio display are present)
- [ ] Implement full channel pages, channel search, broader discovery/trending and feed paging
- [ ] Consider casting, Shorts-specific controls, gesture overlays and thumbnail storyboard scrubbing
- [ ] Run network/device matrix on supported Android versions and ARM ABIs
- [ ] Restore Gradle dependency metadata verification after generating and reviewing complete trusted metadata/checksums
- [ ] Complete dependency/SBOM, native-license and GPL compliance audit

## Explicit non-claims
- No guarantee of every video, resolution, account-gated item or region-restricted item.
- No BotGuard/PoToken/IP-block/access-control bypass promise.
- No claim that this source package has passed Android compilation or device playback.
- No claim of YouTube's private personalized recommendation ranking.

## Explicitly out of scope
- Modifying/repackaging proprietary YouTube or Morphe APKs
- Google identity spoofing, signature bypass, root modules or GmsCore replacement
- Automatic downloading/offline storage until product, policy and licensing requirements are reviewed


## Sprint 9 — local discovery feed experience

- [x] Add deterministic Latest, Unwatched and Mix channels views to the subscriptions-backed Home feed.
- [x] Use local watch history only to filter watched videos; do not upload history or claim hidden YouTube personalization.
- [x] Deduplicate cached feed items and keep channel-mixed ordering stable and testable.
- [ ] Add feed refresh scheduling and per-channel freshness state after background lifecycle and network constraints are designed.
- [x] Add topic-based Explore results with explicit continuation paging, refresh, loading, empty and recoverable error states.
- [ ] Validate feed ordering, refresh concurrency and process recreation on Android devices.

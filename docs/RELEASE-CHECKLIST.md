# VidxSrot : Peak + Swarlyx release checklist

This checklist separates automated source/build validation from live-network, device, legal and distribution checks. Do not mark device gates complete based on CI.

## Automated gates

- [x] Latest push workflow passes on the exact validated commit.
- [x] Latest pull-request workflow passes on the exact validated commit.
- [x] Unit tests and Android lint pass.
- [x] Debug APK and unsigned release APK assemble and pass package/integrity verification.
- [x] Gradle dependency metadata checksum verification remains enabled.
- [x] Consolidated source archive, build reports, APK inventory and release dependency graph are retained.
- [x] Record exact commit SHA and SHA-256 hashes of both APK artifacts below.
- [x] APK inventory reports package `app.vidxtube` and records native libraries for arm64-v8a, armeabi-v7a, x86 and x86_64.

Validated commit: `68f8fd96bdaeaaeab257afbc4d2ff0b218d22254`

- Push CI: https://github.com/bladeswinger0-netizen/VidXtube-/actions/runs/51939226537
- Pull-request CI: https://github.com/bladeswinger0-netizen/VidXtube-/actions/runs/51939231633
- Debug APK SHA-256: `967d94b64e6b7519fcda0353302fd3af29182a992786b409656ed7f1a168f6ac`
- Unsigned release APK SHA-256: `f09e3c81b32046be615185d572b2a5317af99bc868be0023968b36c122a95563`
- APK identity: `app.vidxtube`, `1.0.6-peak`, versionCode `9`.
- CI artifacts: https://github.com/bladeswinger0-netizen/VidXtube-/actions/runs/51937078669

## Physical-device and network gates

These require supported physical Android hardware and cannot be substituted by GitHub Actions.

### VidxSrot : Peak

- [ ] Install over an existing `app.vidxtube` package and confirm upgrade compatibility.
- [ ] Test YouTube video search, channel pages/tabs, playlist continuation and current upstream extraction.
- [ ] Validate progressive, paired DASH audio/video, HLS fallback, seeking, quality switching and stream-expiry recovery.
- [ ] Validate yt-dlp initialization, QuickJS/native ABI compatibility and returned stream headers on ARM64.
- [ ] Test foreground playback, notification actions, audio focus, process death, task removal and playback restoration.
- [ ] Verify PiP shows the actual video surface, supports expected actions and restores correctly.
- [ ] Validate SponsorBlock category selection and seek/skip boundaries against live examples.
- [ ] Validate DeArrow title/thumbnail behavior, Return YouTube Dislike values and community-service failure isolation.
- [ ] Validate caption language selection, VTT/SRT/TTML playback and transcript clipboard export.
- [ ] Exercise Room migrations from existing user databases, queue persistence and resume history.

### Swarlyx

- [ ] Test YouTube Music search, artist/album/playlist browsing, radio continuation and current upstream extraction.
- [ ] Verify track-identity matching rejects incorrect recordings and audio-only selection never creates a merged video/audio source.
- [ ] Test staged Media3 successor transitions for normal, shuffled, repeat-one, repeat-all and one-track repeat-all queues.
- [ ] Listen for audible gaps and validate seek, buffering, 403/410 refresh, alternate-rendition recovery and paused-track restoration.
- [ ] Validate lyrics source fallback, synced/word-timed lyrics, offline lyrics cache, FTS search and on-device romanization.
- [ ] Test equalizer/effect availability, audio focus, Bluetooth/headset buttons, notification controls and mode-switch continuity.

## Privacy and security

- [ ] Confirm no cookies, OAuth tokens, account credentials or private watch/listening history are added to logs or requests.
- [ ] Confirm third-party lookups are limited to the public identifiers required for the selected feature.
- [ ] Review network destinations, redirects, response-size limits and timeout policies.
- [ ] Confirm no in-app downloads, hidden telemetry, proxy rotation or access-control bypass has been added.
- [ ] Review Android manifest permissions and exported components for the final target SDK.
- [ ] Verify expiring stream URLs and request headers are not persisted in Room, checkpoints, logs or diagnostics.

## Legal and release operations

- [ ] Generate a complete SBOM from the exact release dependency graph.
- [ ] Verify GPL-3.0 corresponding-source obligations for NewPipeExtractor and yt-dlp Android components.
- [ ] Inspect bundled FFmpeg/native ABI binaries and exact codec/license configuration.
- [ ] Bundle third-party license notices and required source references.
- [ ] Confirm app branding, privacy disclosures and distribution-store policy compliance.
- [ ] Decide whether to sign; if so, use a protected release key and independently verify package/version/hash.
- [ ] Keep PR #5 draft/open and do not merge without explicit approval. Keep PR #4 untouched.

## Current known limitations

- No physical Android device, emulator or ADB validation was available during this source/CI work.
- CI produces an unsigned release APK; no signing key or signed release artifact is configured.
- The dependency inventory is not yet a complete generated SBOM or native-license audit.
- Crossfade, offline audio downloads, playlist import, podcast tools, AGSL visualizers, AutoEQ, Android Auto/Wear OS/widget integrations, community voting/submission, bilingual simultaneous captions, casting and in-app video downloads are not implemented.
- Playlist staging is implemented but **true gapless playback is not claimed** until measured on physical devices.
- YouTube extraction, PiP, background playback and native yt-dlp behavior remain subject to real-device and upstream-service validation.

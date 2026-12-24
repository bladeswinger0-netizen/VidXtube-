# VidxSrot : Peak release checklist

This checklist distinguishes source/CI validation from requirements that cannot be proven by GitHub Actions alone.

## Automated gates

- [ ] Latest push workflow passes on the exact release commit.
- [ ] Latest pull-request workflow passes on the exact release commit.
- [ ] Unit tests and Android lint pass.
- [ ] Debug APK and unsigned release APK assemble and pass artifact verification.
- [ ] Gradle dependency metadata checksum verification remains enabled.
- [ ] The consolidated source archive and build reports are retained with the release record.
- [ ] Record the exact commit SHA and SHA-256 hashes of both APK artifacts.

## Device and network gates

These require a supported physical Android device and cannot be substituted by CI:

- [ ] Install over the existing `app.vidxtube` package and confirm upgrade compatibility.
- [ ] Test YouTube video search, channel pages/tabs, playlist continuation and current upstream extraction.
- [ ] Validate progressive, paired DASH audio/video, HLS fallback, seeking, quality switching and stream-expiry recovery.
- [ ] Validate yt-dlp initialization, QuickJS/native ABI compatibility and returned stream headers on ARM64.
- [ ] Test foreground playback, notification actions, audio focus, process death, task removal and playback restoration.
- [ ] Verify that PiP shows the actual video surface, supports expected actions and restores correctly.
- [ ] Validate SponsorBlock category selection and seek/skip boundaries against live examples.
- [ ] Validate DeArrow title/thumbnail behavior, Return YouTube Dislike values and community-service failure isolation.
- [ ] Validate caption language selection, VTT/SRT/TTML playback and transcript clipboard export.
- [ ] Exercise Room migrations from existing user databases, queue persistence and resume history.

## Privacy and security

- [ ] Confirm no cookies, OAuth tokens, account credentials or private watch history are added to logs or requests.
- [ ] Confirm all third-party lookups are user-visible and limited to required public video/channel identifiers.
- [ ] Review network destinations, redirects, response-size limits and timeout policies.
- [ ] Confirm no downloads, hidden telemetry, proxy rotation or access-control bypass has been added.
- [ ] Review Android manifest permissions and exported components for the final target SDK.

## Legal and release operations

- [ ] Generate a complete SBOM from the exact release dependency graph.
- [ ] Verify GPL-3.0 corresponding-source obligations for NewPipeExtractor and yt-dlp Android components.
- [ ] Inspect the bundled FFmpeg/native ABI binaries and exact codec/license configuration.
- [ ] Bundle third-party license notices and required source references.
- [ ] Confirm app branding, privacy disclosures and distribution-store policy compliance.
- [ ] Decide whether to sign; if so, use a protected release key and independently verify package/version/hash.
- [ ] Keep PR #4 open until the release owner explicitly approves merge.

## Current known limitations

- No physical Android device, emulator or ADB validation was available during this source/CI work.
- CI produces an unsigned release APK; no signing key or signed release artifact is configured.
- The dependency inventory is not yet a complete SBOM.
- Community voting/submission, bilingual simultaneous captions, casting and in-app downloads are not implemented.
- YouTube extraction, PiP, background playback and native yt-dlp behavior remain subject to real-device and upstream-service validation.

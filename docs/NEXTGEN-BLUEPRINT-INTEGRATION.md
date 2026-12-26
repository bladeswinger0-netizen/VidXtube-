# VidXtube NextGen blueprint integration

This branch starts the v2.0 engineering blueprint against the latest consolidated VidXtube/Swarlyx source branch.

## Sprint 1 — playback request identity and decoder fallback

Implemented in this branch:

- NewPipeExtractor dependency updated from v0.27.1 to v0.27.2.
- A shared `HttpRequestHeaderPolicy` supplies consistent YouTube User-Agent, Referer and Origin defaults.
- NewPipe downloader preserves provider-supplied headers and adds defaults only when the provider omitted them.
- Media3 uses the same header policy and honors a per-stream User-Agent when one is supplied.
- Media3's `DefaultRenderersFactory` enables decoder fallback.
- Unit tests cover defaults, case-insensitive provider overrides, cookie preservation and invalid blank headers.

## Safety and reliability boundaries

The extraction cascade is intended for media that is publicly accessible through ordinary, permitted requests. The project will not implement account/session theft, CAPTCHA or anti-bot challenge circumvention, access-control bypass, private/member-only/age-restricted content workarounds, or proxy rotation intended to evade platform restrictions. Any optional provider must honor the same boundaries and must not silently change the user's network route.

A provider result is not considered playable merely because it contains a URL. Later sprints must validate scheme, media identity, response status where appropriate, MIME/codec compatibility, and bounded expiry/retry behavior. Secrets and signed media URLs must remain in memory and must not be written to diagnostics or durable playback checkpoints.

## Remaining blueprint work

- Sprint 2 (in progress): audited the existing `YtDlpFallbackProvider` wired through `youtubedl-android`; it is the actual secondary tier and already maps direct audio/video formats, headers and paired DASH renditions into the shared stream model. Runtime initialization is now process-scoped, returned media/thumbnail/page URLs are parsed as real HTTP(S) URLs, and fallback diagnostics redact signed URLs, tokens, authorization and cookie values. Unit tests cover diagnostic redaction. Remaining Sprint 2 verification: physical-device native ABI/runtime initialization, real permitted public-media extraction, request-header parity and cancellation behavior. The PDF's proposed Chaquopy + Deno runtime is not being duplicated alongside the existing yt-dlp runtime; any runtime migration needs a reproducible, licensed ARM64 artifact and a measured device test first.
- Sprint 3: bounded stream refresh and recovery using the existing checkpoint/error policies; evaluate Cronet only after dependency and device compatibility tests.
- Sprint 4: complete UMP/SABR only against documented, lawful protocol behavior and with parser fixtures; do not assume that a custom DataSource can safely consume unverified binary payloads.
- Sprint 5: audit existing SponsorBlock/DeArrow/RYD coverage and add only missing, tested features. Downloads require a separate legal/licensing and user-consent review.
- Sprint 6: incremental Compose/Swarlyx UX work, retaining existing navigation, player service, accessibility and state restoration.

## Verification

GitHub Actions is the authoritative build gate for this branch. The required checks are source/security checks, unit tests, lint, debug APK assembly, unsigned release APK assembly and APK inventory. A green workflow does not replace physical-device playback tests across codecs, network handoffs, background playback, subtitles and database migrations.

# Architecture

## Runtime ownership

`VidXtubePlaybackService` owns the sole ExoPlayer and MediaSession instance. UI surfaces connect through MediaController. The Compose player view is a client surface; it must never construct a second ExoPlayer. Playback commands carry media identity, stream URLs, resume position and per-format HTTP headers.

## Extraction pipeline

`VideoExtractionRepository` invokes `NewPipeProvider` first. A failure can be sent to the optional yt-dlp Android adapter only when classified as eligible for an alternate extractor. The fallback calls the wrapper's `getInfo(YoutubeDLRequest)` API, reads its format list and maps combined formats or separate video/audio formats into `StreamVariant` objects. The pinned `youtubedl-android` 0.18.1 runtime supplies QuickJS, so the adapter explicitly selects `--js-runtimes quickjs` and enables the official yt-dlp EJS scripts through `--remote-components ejs:github`. The Android manifest opts into native-library extraction as required by the wrapper. This deliberately uses the supported Android QuickJS integration instead of adding a second Python/Chaquopy runtime or shipping an unverified Deno binary. EJS script retrieval requires network access to GitHub; if that source is unavailable, yt-dlp may still fail to solve YouTube's JavaScript challenges.

A `StreamVariant` may be:

- `PROGRESSIVE`: one combined audio/video URL.
- `HLS`: a manifest URL consumed by Media3's HLS source implementation.
- `DASH_MERGED`: a video-only URL plus a separate audio URL, merged by Media3.

The model carries HTTP headers for each resource. A missing or invalid audio companion is not silently treated as a valid video-only playback item.

## Persistence

Room stores subscriptions, feed cache, history/resume positions, saved videos, playlists, playlist item metadata and playback queue. Database versions 1→2 and 2→3 use explicit migrations. Destructive migration fallback is prohibited.

## Community enhancements

SponsorBlock, DeArrow and Return YouTube Dislike are optional external lookups. Failure of a community endpoint must not block playback. SponsorBlock segments are handed to the service, so auto-skip continues while the watch UI is collapsed. DeArrow title and RYD dislike count are currently watch-page display integrations; full voting, thumbnail replacement and preference controls remain roadmap work.

## Discovery

Search results come from NewPipe. Watch recommendations come from NewPipe related items. Same-channel recent uploads and Subscriptions feed come from public YouTube RSS. This is not equivalent to private YouTube personalization and does not upload raw watch history.

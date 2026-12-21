# VidXtube playback and thumbnail integration patch

This update connects the existing NewPipe search results to a first-pass watch/playback flow.

## Included
- Search result cards are tappable.
- NewPipe `StreamInfo` resolution is implemented using the same initialized downloader as search.
- The resolver prefers combined audio/video streams, sorted from highest reported height down.
- HLS master URL is used only as a fallback when no combined progressive stream is exposed.
- Media3 ExoPlayer and PlayerView render playback inside the app.
- Player is released when the watch view is dismissed or navigated away from.
- Search result thumbnails are loaded asynchronously from the thumbnail URL, with a placeholder while loading or if unavailable.
- `media3-ui` is added to the app dependencies.

## Important limitations
- This is a first-pass integration, not a claim of production-ready playback.
- NewPipe/YouTube may reject anonymous requests based on IP, anti-bot checks, or changes to YouTube. No bypass is included or promised.
- The simple player intentionally selects combined audio+video streams. Separate video-only DASH streams require a multi-track DASH implementation and are not selected.
- The optional yt-dlp fallback remains disabled/unintegrated.
- Device testing is still required. This ZIP was created from the source ZIP supplied in this conversation; it has not been built on the user's Termux device in this session.
- Thumbnail URLs can fail independently of search, including due to network restrictions or upstream changes.
- No GitHub changes are made.

## Apply
Extract this ZIP over a copy of the current project, or replace the project files with this archive after keeping a backup. The original nine-module structure and existing Gradle/SDK settings are retained.

## Superseding consolidated service integration (2026-12-21)
The earlier in-composable ExoPlayer described above has been superseded in the consolidated source update. The watch surface now connects to `VidXtubePlaybackService` using `MediaController`; the service owns the player and HTTP data source. The controller connection is released with the Compose surface, while the player remains service-owned until the explicit Stop command. This integration still requires Gradle compilation and physical-device verification.

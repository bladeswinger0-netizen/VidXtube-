# YouTube SABR integration assessment

Status: research complete; runtime integration is not yet implemented.

## What the current application has

The current extractor dependency is the upstream TeamNewPipe NewPipeExtractor release. Its current public stream model used by VidxSrot exposes direct progressive/video-only/audio URLs and an HLS URL. The application does not currently receive the SABR server URL or UStreamer configuration required to start a SABR session.

The current player is Media3-based. It merges direct video and audio resources with ProgressiveMediaSource + MergingMediaSource. This is not a DASH MPD parser and is not a SABR/UMP client.

## Verified upstream reference

PipePipeExtractor contains a YouTube SABR extractor implementation and exposes YoutubeSabrInfo, including serverAbrStreamingUrl and videoPlaybackUstreamerConfig. Its extractor also implements the UMP request/session protocol. LibreTube's player has a separate Media3 SABR implementation (manifest, media period, chunk source and UMP parser).

## Integration constraints

- Do not substitute PipePipeExtractor as a drop-in dependency without a compatibility build. Its current project build targets Java 25 and brings a changed extractor API plus protobuf/Wire dependencies; VidxSrot's Android modules target Java 17.
- SABR playback requires both the extractor-side session metadata and a complete UMP client/player data-source implementation. Adding only the server URL or a Media3 dependency would not make playback work.
- Keep live streams on the existing supported path until SABR live behavior is independently implemented and tested.
- Preserve the current progressive and HLS fallback paths.
- Do not claim SABR support until format initialization, UMP part parsing, segment delivery, seek, track selection, token/session handling and real YouTube playback have been validated.

## Next implementation boundary

Port or adapt the extractor protocol in an isolated YouTube-only module with explicit API compatibility and license review. Implement a Media3 MediaSource/MediaPeriod/ChunkSource backed by the UMP client. Add deterministic protocol fixtures and integration tests before routing normal playback to SABR.

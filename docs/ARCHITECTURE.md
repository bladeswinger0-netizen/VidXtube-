# Srot × Infinity runtime architecture

## Independent organ playback ownership

VidxLY and Swarlyx have separate Media3 service owners. `VidxlyPlaybackService` owns the video ExoPlayer and `vidxly_session` (`1001` notification); `SwarlyxPlaybackService` owns the audio ExoPlayer and `swarlyx_session` (`1002` notification). A controller attached to one service never controls the other service's player. `PlaybackFocusManager` coordinates mutual pause when either organ begins playback.

`VidxlyViewModel` owns VidxLY selected-video identity, adaptive video renditions, the attached player surface and watch-history flow. `SwarlyxViewModel` owns the independent audio queue/current track, audio service controller, extraction lifecycle, search/radio state, playback position and lyrics state. Swarlyx persists queue metadata in its own Room vault; expiring stream URLs are resolved at playback time and are not stored.

## VidxLY extraction pipeline

`VideoExtractionRepository` invokes `NewPipeProvider` first. A failure can be sent to the optional yt-dlp Android adapter only when classified as eligible for an alternate extractor. The fallback maps combined formats or separate video/audio formats into `StreamVariant` objects. VidxLY supports progressive, HLS and merged DASH video/audio playback. Stream request headers remain attached to the live MediaItem recipe, not durable playback checkpoints.

## Swarlyx extraction, search and lyrics

`SwarlyxAudioExtractor` uses the shared `NewPipeRuntime` and accepts progressive audio-only NewPipe streams. `YtMusicInnerTubeSearchClient` uses the WEB_REMIX songs filter; `YtMusicRadioQueueClient` requests `RDAMVM{videoId}` and appends unique recommendations to the persistent audio queue. `LrclibLyricsRepository` is the primary lyrics source; `YtMusicInnerTubeLyricsClient` is the fallback for timed/plain lyrics. Search, extraction, radio and lyrics run off the main thread and keep canonical video IDs as identity.

## Persistence

VidxLY and Swarlyx use separate Room vaults. VidxLY stores video history, saved videos, playlists and video queue state. Swarlyx stores audio library, audio queue, listening history, playlists and lyrics cache. Database migrations are explicit and destructive migration fallback is prohibited.

## Community enhancements

SponsorBlock, DeArrow and Return YouTube Dislike are optional external lookups. Failure of a community endpoint must not block VidxLY playback. SponsorBlock segments are handed to the VidxLY service, so auto-skip continues while the watch UI is collapsed.

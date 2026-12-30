# Swarlyx — independent audio organ

**Swarlyx tagline:** “Your Sound. Your World. Unbound.”

## Product direction

VidxLY is the video-first YouTube experience. Swarlyx is the audio-first YouTube Music-style experience, with independent discovery, artist and collection browsing, saved library, local playlists, listening history, audio queue, lyrics and Now Playing controls. Both live in one APK but do not share playback state or a MediaSession.

## Non-negotiable constraints

1. VidxLY and Swarlyx own independent Media3 services, players and sessions.
2. VidxLY uses `VidxlyPlaybackService` / `vidxly_session` / notification `1001`.
3. Swarlyx uses `SwarlyxPlaybackService` / `swarlyx_session` / notification `1002`.
4. `PlaybackFocusManager` pauses the other organ when playback starts.
5. Swarlyx song search uses YouTube Music InnerTube WEB_REMIX song filtering; radio uses RDAMVM.
6. Swarlyx audio extraction uses NewPipeExtractor and genuine progressive audio-only streams.
7. Lyrics resolve LRCLIB first, then YouTube Music InnerTube.
8. Persist canonical metadata and IDs, never expiring stream URLs.
9. No login, account or listening-telemetry requirement is introduced.

## Current source implementation

- `VidxlyPlaybackService` is the renamed video-only MediaSession service. Its ID is `vidxly_session`, and its notification ID is `1001`. Audio-only mode state and Swarlyx EQ command handling were removed from this service.
- `SwarlyxPlaybackService` owns a separate ExoPlayer and MediaSession with ID `swarlyx_session` and notification ID `1002`. It owns the audio DSP effects and receives the sound-profile commands.
- `PlaybackFocusManager` registers each organ's MediaController and pauses the opposite organ when playback starts.
- `VidxlyViewModel` owns selected video, adaptive video stream list, attached VidxLY player surface and the VidxLY watch-history flow.
- `SwarlyxViewModel` owns the Swarlyx service controller, current track, persistent queue, extraction, search, radio, playback controls and lyrics state.
- Swarlyx single-song selection routes through `playTrackWithRadio`; playlist/collection queue selection routes through `playNewQueue`; Next and Previous route through the Swarlyx ViewModel.
- Swarlyx song search uses the PDF's WEB_REMIX songs filter. Artist, album and playlist catalogue pages continue to use the existing provider-neutral catalogue gateway.
- Swarlyx audio extraction reuses the app's initialized `NewPipeRuntime`, avoiding a second global NewPipe downloader initialization.
- LRCLIB is queried first; when it has no synced result, YouTube Music InnerTube lyrics are requested as fallback. Existing Room lyric cache and UI rendering remain in place.
- NewPipeExtractor is pinned to the PDF's `v0.27.1` version in the version catalog. `coreLibraryDesugaring` is enabled with `desugar_jdk_libs_nio:2.1.4`.

## Verification boundary

The source-only integrity script has been updated for the dual-service architecture. A full Android Gradle compile, unit-test run, lint, workflow build, generated APK inspection and physical-device verification have not yet been completed. Source presence is not proof that network extraction, InnerTube responses, notification behaviour or mutual-pause timing works on-device. Do not mark this refactor verified until those checks pass.

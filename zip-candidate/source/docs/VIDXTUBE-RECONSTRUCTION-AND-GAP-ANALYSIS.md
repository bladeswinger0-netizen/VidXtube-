# VidXtube reconstruction and feature-gap analysis

## Baseline used

The supplied `VidXtube-Complete-Build.zip` was used as the only VidXtube source baseline. Its source contained an Android multi-module project, Compose app, NewPipe search/stream layer, Media3 service foundation, Room entities, RSS and community API wrappers. The embedded debug APK was treated as a historical build artifact, not proof that current source compiles or that every dependency is integrated.

## Baseline weaknesses found before reconstruction

- Stream resolution exposed combined A/V renditions and HLS only; video-only DASH and audio-only streams were not paired.
- A yt-dlp dependency was present, but the fallback provider was a placeholder.
- The MediaSession service existed separately from the UI's earlier player surface, creating a risk of duplicate player ownership.
- Related-video recommendations were not mapped from the NewPipe watch response.
- The queue was in-memory and did not survive process death.
- History wrote an initial zero position and did not periodically persist real progress.
- SponsorBlock, DeArrow and RYD HTTP wrappers were not connected end-to-end to playback/watch UI.
- Playlist entities existed without a complete create/add/browse/play user flow.
- The library lacked full playback entry points from saved/history views.

## Reconstruction in this source package

### Extraction and stream selection

- NewPipe remains primary.
- Progressive combined streams are retained.
- NewPipe video-only renditions are paired with the highest-average-bitrate available audio rendition.
- The paired video/audio URLs are carried through the domain model and passed to the playback service.
- Media3 uses `MergingMediaSource` for paired progressive resources.
- HLS remains an explicit fallback when no direct stream rendition is returned.
- Stream metadata carries HTTP headers so the yt-dlp fallback can preserve format-specific request headers.
- The yt-dlp Android wrapper is invoked through its `getInfo(YoutubeDLRequest)` interface via reflection, and returned formats are mapped into combined or paired stream variants. Runtime initialization, ABI/QuickJS support and format URL viability remain device-test gates.
- Fallback is attempted for alternate-extractor-eligible NewPipe errors, including bot-check/extractor compatibility failures; explicitly private, removed, age-gated and unavailable content is not blindly retried.

### Player and watch experience

- MediaSessionService owns the single ExoPlayer instance.
- Compose surfaces attach via MediaController.
- Paired DASH resources are merged by the service.
- The player surface can collapse to an anchored mini-player while the underlying discovery page remains visible.
- Mini-player exposes play/pause and stop controls.
- PiP entry and restoration source wiring remains in the app.
- Quality choices are derived from returned stream metadata; no unsupported resolution labels are synthesized.

### Queue and library

- Queue items are stored in Room and restored after app process recreation.
- Queue UI supports add, remove, reorder, play-next and automatic next-item transition.
- Room migration 1 → 2 adds the queue table.
- Room migration 2 → 3 adds playlist item metadata.
- Watch progress is persisted periodically and previous positions are restored when reopening a video.
- Saved videos and history can be reopened from the library.
- Playlists can be created, populated from the watch screen, browsed and played from the library.

### Discovery and community enhancements

- NewPipe related stream items are mapped into a recommended-for-this-video section.
- Public channel RSS uploads remain available as a separate channel section.
- SponsorBlock segments are fetched and passed to the service; a service-owned ticker skips active segments even when the watch surface is collapsed.
- DeArrow title lookup and Return YouTube Dislike counts are displayed on the watch page.
- Community failures are isolated and do not prevent playback.

## Remaining gaps / explicit non-claims

- The yt-dlp reflection adapter must be validated against the exact resolved 0.18.1 artifact and the target device's native libraries. It does not promise bypass of YouTube restrictions.
- NewPipe and yt-dlp stream URLs expire and can fail due to IP/network/consent/age/private restrictions.
- Media3 direct-resource DASH merging must be validated across codecs, adaptive formats, seek behavior, headers and Android hardware decoders.
- HLS master-playlist quality selection and separate audio track selection are not yet exposed as a complete custom quality/track picker.
- Caption track selection/styling and transcript export are not yet implemented as a full custom feature set.
- SponsorBlock preferences, category configuration, voting, segment submission and visual timeline markers are not yet equivalent to Morphe's full workflow.
- DeArrow thumbnail replacement, quality selection, retry/backoff and voting are not implemented; current integration is title lookup only.
- RYD voting and like-ratio UI are not implemented; current integration displays the dislike count.
- Casting, Shorts-specific UX, feed thumbnail storyboard scrubbing, channel search, comment overlays, and detailed player gesture overlays are not implemented in this reconstruction.
- Recommendations are NewPipe related items plus same-channel RSS uploads, not YouTube's private personalized recommendation ranking.
- No Android Gradle build, Gradle test run, lint, APK assembly or physical-device test was possible in the packaging workspace. These remain mandatory user-side verification gates.

## Regression policy

Future work must preserve the current combined/progressive, paired-DASH, HLS and yt-dlp fallback paths. Do not replace them with a combined-only resolver. Community integrations must remain optional and isolated. Database schema changes require explicit migrations; destructive migration fallbacks are prohibited.

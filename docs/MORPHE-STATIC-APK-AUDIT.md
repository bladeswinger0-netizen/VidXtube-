# Morphe YouTube 21.35.448 — static APK audit

## Scope and confidence

Reference inspected: `youtube-universal-morphe-v21.35.448.apk` supplied for this project. Static inspection included APK ZIP inventory, manifest parsing, DEX extraction, class/method/field inventories and native-library inventory. The supplied reference contains 16 DEX files and 2,325 classes under `app.morphe.extension`.

This is a static reverse-engineering report. It identifies implementation surfaces and architectural responsibilities from class names, fields, method signatures and package organization. It does **not** prove the exact runtime behavior of every method, reveal original source code, or expose server-side logic. Obfuscated lambdas and upstream YouTube code make some semantics uncertain. Runtime observation would be needed to confirm timing, settings defaults and edge cases.

## Architectural observation

Morphe is an extension layer integrated into a modified YouTube application, not a clean-room standalone player. The APK contains substantial YouTube application code and a separately namespaced Morphe extension package. Its features often hook into native YouTube UI, Innertube models, player state, and native playlist/queue flows. VidXtube cannot reproduce those internal hooks one-for-one; it must implement equivalent user-facing behavior against its own Media3/NewPipe architecture.

## Confirmed extension surfaces from DEX inventory

### Player presentation and mini-player

- `MinimalMiniplayerPatch` includes state and controls for docking, glass styling, blur radius, title visibility, close/expand controls, slide/fade animation, player bounds, and position morphing.
- `MiniplayerPatch` includes draggable and dockable player state, side snapping, fling velocity, rounded corners, opacity, drag-and-drop, double-tap behavior, and position preservation during layout changes.
- The separation between a minimal docked presentation and a draggable floating mini-player is an important UX distinction.

### Queue and playlist operations

- `AddToQueuePatch` exposes add-to-queue entry points, native queue actions, button insertion, list binding, and playlist item click replacement.
- `NativePlaylistQueuePatch` contains queue state, playlist navigation, drag sessions, metadata cache, pending queue start, pending undo, playlist additions, notification controls, Shorts queue session state, and watch-next response tracking.
- `LocalQueuePatch`, `LocalQueueSheet`, and Innertube queue card/fullscreen renderer models are also present, indicating both local and native queue presentation paths.
- The field/method inventory strongly indicates more than a simple FIFO list: queue mutations, reorder/drag operations, native playlist integration, undo windows, metadata resolution and notification/session controls are all represented.

### SponsorBlock

- `SponsorBlockUtils` contains segment time parsing/formatting, seek handling, previewing, publishing, category sheets, vote rows, segment sheets, and time-saved/skip-count formatting.
- `SponsorBlockViewController` includes inline sponsor overlay state.
- The APK also contains shared SponsorBlock model/request packages. This indicates a richer user workflow than a background auto-skip toggle alone.

### DeArrow

- `DeArrowPatch` includes title cleanup, thumbnail URL construction, decoded thumbnail URL models, thumbnail-quality selection, API availability/backoff timing, retry timing for unavailable thumbnails, and thumbnail load tracking.
- This suggests both title and thumbnail presentation paths, not merely a title replacement endpoint.

### Quality and playback controls

- `VideoQualityDialogButton` contains a quality dialog, current quality label updates, and a `VideoQualityInterface` adapter.
- `CustomPlaybackSpeedPatch` and related Shorts speed flyout classes are present.
- `HoldGestureController` and `HoldGestureOverlayView` expose speed adjustment, gesture lock/unlock, swipe actions, haptics, gesture launcher actions, player-type changes and overlay drawing.
- `CustomSeekbarThumbPatch` and `FeedThumbnailScrubPatch` expose custom seekbar thumbnails and chapter-segmented scrubbing.

### Return YouTube Dislike

- `ReturnYouTubeDislikePatch` and `ReturnYouTubeDislikeVideoDetailsPatch` are present in the extension class inventory.
- The APK also contains native YouTube dislike/rating UI model classes under its Innertube model package. This confirms a dedicated extension integration surface, but the static inventory alone does not reveal exact RYD request/response behavior or voting policy.

### Captions and transcript

- Caption classes include `CaptionMenu`, `CaptionTracks`, `CaptionAppearanceStyle`, `NativeCaptionFormatting`, `CopyTranscriptPatch`, and `TranscriptExportActivity`.
- The inventory indicates caption selection, styling, language-related handling and transcript export surfaces.

### Feed and discovery

- Feed-related classes include `FeedCardLayoutPatch`, `FeedEngagementCountsPatch`, `FeedViewCountPatch`, `FeedThumbnailScrubPatch`, `FeedVideoActionsPatch`, `DailyLimitFeedBlocker`, and Shorts-specific patches.
- `ChannelSearchPatch` includes in-channel search and sort-bar construction.
- These are UI/data integration surfaces; the APK class inventory alone does not establish which features are enabled by default.

### Casting and platform integration

- A substantial `cast` package contains cast service/session, stream server, codec and quality classes, media file handling, stream representations, caption support and virtual MP4 support.
- PiP action customization is represented by `ChangePipActionsPatch`.
- This indicates casting is a significant separate subsystem, not a minor player button.

## What this audit does not claim

- It does not claim every listed patch is enabled in the supplied APK's active configuration.
- It does not reconstruct private YouTube backend protocols or provide credentials/tokens.
- It does not provide Morphe's original source or permission to copy it.
- It does not prove runtime success on a particular Android device.
- It does not establish exact defaults, API endpoints, anti-bot behavior or server-side recommendation ranking unless independently visible in the static evidence.

## Engineering takeaway

The most reusable lessons for VidXtube are the subsystem boundaries and interaction details: a player presentation state machine, persistent/native queue model, segment-aware playback controller, quality metadata model, caption subsystem, gesture controller and distinct discovery/feed surfaces. VidXtube should implement those concepts independently with Media3, NewPipe, Room and its own Compose UI.

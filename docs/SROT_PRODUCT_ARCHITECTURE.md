# Srot — Product Architecture

**Srot is one Android application with three planned internal organs.** The first two are active product goals; the third is explicitly deferred.

## 1. Srot — the body

Srot owns the application identity, Android package continuity, navigation shell, shared storage, networking, extraction infrastructure, Media3 playback service, background execution, diagnostics and release process.

The existing Android application ID `app.vidxtube`, Kotlin package namespace `app.vidxtube`, Room database identity and legacy preference keys are intentionally retained during the branding transition. They are implementation identifiers, not user-facing product names. Keeping them avoids breaking installed upgrades, persisted data and service bindings. A future package migration would require a separately planned data migration.

## 2. VidxLY — video organ

VidxLY is Srot's YouTube video experience, drawing product inspiration from ReVanced, Flow and Morphe.

Its responsibilities include video search and discovery, channels and playlists, watch experience, adaptive video playback, captions, video queue/autoplay, PiP, subscriptions, watch history and video-specific enhancements.

## 3. Swarlyx — music organ

Swarlyx is Srot's YouTube Music-powered music experience, drawing product inspiration from premium music services such as Spotify, JioSaavn and Flowmusic.

Its responsibilities include music discovery, audio-only playback, immersive lyrics, queue/radio, library and playlists, audio effects, equalizer and music-specific controls.

## Shared infrastructure

VidxLY and Swarlyx are not separate applications and must not grow duplicate extractor or playback stacks.

- One shared extraction repository and provider-health/recovery policy.
- Shared NewPipe and yt-dlp/CPython extraction providers where their capabilities apply.
- Shared URL/stream validation, diagnostics and network transport.
- One service-owned Media3 player and MediaSession; the active experience supplies the appropriate playback intent and stream constraints.
- Shared persistence primitives with experience-specific queue semantics and clear separation between video autoplay and music queue state.
- Python is an optional, isolated local runtime for catalogue adapters and intelligence tasks. It must never block UI or real-time audio. Kotlin remains the safe fallback if Python fails.

Video resolution must preserve video-capable renditions and adaptive sources. Music resolution must require genuine audio-only renditions. Shared infrastructure does not mean mixing the two experiences' queues, autoplay rules or UI state.

## 4. Bhavishya — future brain (deferred)

Bhavishya is the planned shared intelligence layer for learning preferences and improving discovery, recommendations and coordination across VidxLY and Swarlyx.

**Do not begin Bhavishya implementation until VidxLY and Swarlyx are both complete and working.** It is intentionally out of the current delivery scope.

## Preservation and completion policy

This is an evolution of the existing repository, not a rewrite from zero. Preserve working functionality, Room data and migrations, playback behavior, extractor adapters, lyrics providers, queue/library features, audio effects, tests and Python work. Replace old public-facing branding with Srot/VidxLY/Swarlyx while retaining legacy technical identifiers where changing them would break compatibility.

A product feature is not complete merely because its source code exists. It requires automated validation and, where device behavior is material, real-device testing by the project owner. CI success must be reported against the exact commit that was built.

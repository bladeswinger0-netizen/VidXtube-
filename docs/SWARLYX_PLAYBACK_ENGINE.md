# Swarlyx playback engine

- Swarlyx owns its own `SwarlyxPlaybackService`, ExoPlayer and MediaSession (`swarlyx_session`, notification `1002`). VidxLY owns the separate `VidxlyPlaybackService` and session (`vidxly_session`, notification `1001`).
- `SwarlyxViewModel` resolves fresh progressive audio-only renditions through the shared NewPipe runtime and sends them only to the Swarlyx MediaController.
- A selected song starts immediately. A selected collection persists the ordered queue and starts at the chosen index. Next/Previous use the Swarlyx queue policy and never route through VidxLY.
- Radio requests use the RDAMVM InnerTube endpoint and append unique recommendations to the persistent Swarlyx queue.
- `PlaybackFocusManager` pauses the other organ when either service starts playback.
- Room stores canonical track IDs and metadata only. Expiring stream URLs are transient and are resolved again when needed.
- LRCLIB is the primary lyrics provider; YouTube Music InnerTube is the fallback. Lyrics and user sync offsets remain keyed to canonical media ID.

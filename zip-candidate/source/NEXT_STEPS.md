# NEXT_STEPS
1. FIRST: build in Termux (`./gradlew :app:assembleDebug`). All edits since the supplied repo are uncompiled; fix compile errors, then run tests and lint.
2. Device-test: background playback, auto-recovery after URL expiry, double-tap/brightness/volume gestures, PiP, Home feed.
3. Not done: Compose AnchoredDraggable single-surface mini-player (the existing swipe-down collapse to a mini-player bar is kept), Palette ambient glow, DeArrow thumbnails, WorkManager downloads, in-service (rather than app-level) re-extraction.
4. If the 10s gestures conflict with PlayerView taps on a real device, move them into a transparent Compose overlay.

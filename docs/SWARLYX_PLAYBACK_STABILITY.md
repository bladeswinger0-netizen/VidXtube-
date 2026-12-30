# Swarlyx playback stability hardening

This note records the stability boundary implemented in the Swarlyx organ.

## Transition ownership

- Every requested track transition increments a monotonic request generation.
- Extraction and lyrics results are applied only while their generation remains current.
- The extractor rethrows coroutine cancellation and checks coroutine activity after blocking NewPipe extraction.
- Playback fallback is iterative and bounded by the set of attempted track IDs; a failed queue cannot recursively cascade without a limit.
- MediaController mutations run on the main dispatcher after the generation and connection checks.

## Controller lifecycle

- The asynchronous MediaController connection is ignored after ViewModel teardown.
- The attached Player.Listener is retained and detached before releasing the active controller.
- An unfinished connection future is released when the ViewModel is cleared before connection completion.
- Position polling reads only a connected controller.

## Cross-organ focus

- PlaybackFocusManager uses an atomic re-entrancy guard and isolates peer-controller failures.
- Swarlyx service callbacks no longer call back into PlaybackFocusManager when ExoPlayer reports that playback started.
- VidxLY and Swarlyx continue to own separate ExoPlayer instances and MediaSessions.

## Verification boundary

CI verifies source integrity, dependency resolution, unit tests, lint, APK assembly, and configured database instrumentation tests. It cannot prove the on-device Next/Previous interaction; that remains a manual runtime check on the generated debug APK.

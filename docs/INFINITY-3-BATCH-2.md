# Srot × Infinity 3.0 — Batch 2 implementation record

**Branch:** `srot-infinity-3.0-engineering-20261229`  
**Application version:** `3.0.0-infinity-dev`  
**Status:** Source implementation written; automated verification and device validation remain pending.

## Scope delivered in source

### Horizon Capsule and organ transition
- Added a shared `HorizonCapsule` surface driven by the existing Media3 `Player` interface. It does not instantiate a second player or take ownership of playback.
- Added play/pause, current-track identity, progress-reactive micro-waveform, search handoff, close control and upward expansion.
- Added horizontal drag-to-seek with bounded duration mapping and invalid/tiny gesture rejection.
- Connected the VidxLY capsule's morph action to the app-level organ transition coordinator.
- Kept the same service-owned Media3 session across VidxLY and Swarlyx transitions. Video-to-music handoff pauses video when required; returning to VidxLY can resolve a video rendition while preserving the intended playhead and play state.

### Quantum Morph and refraction
- Added the 350 ms transition overlay and a tick-then-thud haptic detent, with a legacy waveform fallback.
- Added an AGSL RuntimeShader and attached it as a runtime shader RenderEffect to the root content layer on Android 13+; the shader samples the layer through its `content` input and applies a moving radial displacement and organ-colour blend.
- Older supported Android versions use the lightweight Canvas shockwave fallback.
- The transition's NavHost/organ change is aligned to the 180 ms midpoint, while the morph interaction guard is bounded to the 350 ms visual timeline.

### Auto PiP on Morph
- Added a user-controlled setting in the player settings UI.
- Persists the setting across app restarts using the existing UI-state preferences.
- Enters native PiP only when switching from VidxLY to Swarlyx with an actively playing video; audio-only items are excluded.
- PiP remains opt-in and uses the existing Activity/player session rather than creating a parallel playback service.

### Swarlyx PCM-reactive visuals
- Added `PcmSpectrumTap` as a pass-through Media3 AudioProcessor for PCM 16-bit and PCM float.
- Computes a Hann-windowed radix-2 FFT, 48 display bands and bass RMS from the decoded playback PCM stream.
- Publishes read-only in-process spectrum frames through `PcmSpectrumBus`; no microphone permission, microphone capture or audio recording is involved.
- Injects the processor through the supported `DefaultRenderersFactory.buildAudioSink` extension point, preserving Media3 float-output and playback-parameter configuration.
- Connects the signal to the Swarlyx Chrono-Disc waveform ring and the AGSL Fluid Nebula; unsupported devices use a lightweight Canvas nebula fallback.

## Tests present in source
- `HorizonCapsuleGesturePolicyTest`: upward expansion threshold, seek mapping, clamping and invalid gesture rejection.
- `ChronoDiscPolicyTest`: circular progress and seek target mapping.
- `PcmSpectrumTapTest`: PCM 16-bit and float pass-through, spectrum/bass publication and unsupported encoding behavior.
- Existing organ handoff/coordinator tests cover the pure transition policy and playback coordinator behavior.

## Corrective source change
The initial Batch 2 playback service attempted to call a non-existent `DefaultRenderersFactory.setAudioSink()` method. This was replaced with an override of `buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)`, returning a `DefaultAudioSink` configured with the PCM processor. The correction is committed as `a0ab0108094e6d57a3c0dee5aacdaa14e34c2a3e`.

## Verification boundary
- The earlier CI run failed in `core:player:compileDebugKotlin` at the unsupported audio-sink setter. The source correction above addresses that reported API mismatch.
- The corrected branch has **not** yet been rebuilt. No passing CI result, APK, runtime rendering, audio-reactive playback, PiP lifecycle or physical-device behavior is claimed.
- The next verification pass must run the complete branch workflow, resolve every compiler/test/lint failure, and only then inspect the generated debug APK and artifacts.
- Device checks remain necessary for Android 13+ AGSL rendering, legacy fallback, audio sink processor lifecycle, PiP handoff and playback continuity.

Batch 2 is therefore recorded as **written**, not **verified** or **release complete**.

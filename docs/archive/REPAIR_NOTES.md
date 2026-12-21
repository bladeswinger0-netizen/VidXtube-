# VidXtube playback crash-containment repair

This patch is based on the uploaded `VidXtube-current-project.zip`.

## Changes
- Wraps video extraction at the UI boundary so an unexpected resolver exception is shown in the watch screen instead of escaping the playback coroutine.
- Invalidates stale extraction requests when another video is selected or playback is dismissed.
- Guards synchronous Media3 player construction and displays initialization errors in the watch screen.
- Adds a Media3 playback error listener so decoder/network/unsupported-stream failures are visible instead of looking like a silent app exit.
- Uses the application context for ExoPlayer construction and safely stops, clears, and releases the player when the watch surface is removed.
- Adds YouTube Origin alongside Referer to the HTTP request properties.

## Important
The supplied crash log contains no `app.vidxtube`, `AndroidRuntime`, `FATAL EXCEPTION`, or native-crash entry. It therefore does not prove the exact crash cause. This patch is a defensive repair based on the source audit, not a claim that a device-specific crash has been reproduced.

The archive contains a replacement `MainActivity.kt` only. Apply it over the existing project, then build and test on the device. No GitHub changes are made.

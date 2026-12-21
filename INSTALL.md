# Install and build the VidXtube source project

This ZIP is the complete Android project source. It is not an APK and does not replace a previously installed app automatically.

## Termux

1. Extract the ZIP into a clean project directory, for example `$HOME/VidXtube`.
2. Enter the project directory and verify source structure:

```bash
cd "$HOME/VidXtube"
bash scripts/check_source_only.sh
```

3. Ensure a compatible JDK, Gradle, Android SDK Platform 36 and Build Tools are installed and configured. Do not blindly mix Gradle/AGP/Kotlin versions; the pinned versions are in `build.gradle.kts` and `gradle/libs.versions.toml`.
4. Build, run tests and lint:

```bash
gradle test :app:assembleDebug :app:lintDebug --no-daemon --console=plain
```

5. Confirm the APK exists:

```bash
ls -lh app/build/outputs/apk/debug/app-debug.apk
sha256sum app/build/outputs/apk/debug/app-debug.apk
```

Or run `bash scripts/verify_termux.sh` to perform the checks and print the APK hash.

## Important

- Keep a backup of your current source/repository before replacing it.
- Do not copy the old embedded `app-debug.apk` from the baseline; it was a historical build and is deliberately excluded from this source archive.
- Do not push or install until the Gradle build, tests and lint pass.
- After build success, test playback on the target device with both NewPipe and yt-dlp fallback, paired DASH audio/video, HLS, background playback, queue restoration, PiP, SponsorBlock and Room migrations.

# Termux build notes

This archive is a complete source project, not a prebuilt APK. It intentionally does not ship a Gradle wrapper JAR or Android SDK.

1. Install a JDK supported by the pinned Android Gradle Plugin and Gradle versions. Do not change AGP, Kotlin, Gradle and Compose versions independently.
2. Install Android SDK Platform 37.1 and Build Tools 37.0.0 (the app compiles against SDK 37.1; targetSdk remains 36). Configure `ANDROID_HOME`/`ANDROID_SDK_ROOT` and accept required SDK licenses.
3. Confirm `java -version`, `gradle --version`, `sdkmanager --list` and the SDK platform/build-tools directories.
4. From the project root, run the static source checks first:

```bash
bash scripts/check_source_only.sh
```

5. Then run the complete source test, APK assembly and lint gate:

```bash
gradle test :app:assembleDebug :app:lintDebug --no-daemon --console=plain
```

6. Verify `app/build/outputs/apk/debug/app-debug.apk` exists, install it on the target device, and run the playback/device matrix described in `docs/ROADMAP.md`.

`scripts/verify_termux.sh` performs steps 4–6 and prints the generated APK SHA-256. It exits non-zero if Gradle or the APK is missing. A static source check is not a build pass.

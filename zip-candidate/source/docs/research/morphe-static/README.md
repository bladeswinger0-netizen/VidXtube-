# Morphe APK static-analysis artifacts

These text inventories were generated from the supplied `youtube-universal-morphe-v21.35.448.apk` for this VidXtube project audit.

- `manifest-report.txt`: parsed Android manifest and declared components/permissions.
- `extension-class-inventory.txt`: 2,325 classes under `app.morphe.extension` with member-name inventories.
- `extension-deep-signatures.txt`: detailed fields and method signatures for selected Morphe extension classes.
- `full-dex-report.txt`: extracted DEX class/method/signature report for the reference APK.

These are static artifacts, not source code. Obfuscation, inlining and native/server-side behavior limit what can be inferred. Use `docs/MORPHE-STATIC-APK-AUDIT.md` for the interpreted findings and confidence boundaries. The original APK is not redistributed in this source archive.

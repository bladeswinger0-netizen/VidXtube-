# Third-party dependency inventory

| Component | Pinned version | License / note |
|---|---:|---|
| NewPipeExtractor | v0.27.1 | GPL-3.0; JitPack coordinate |
| youtubedl-android library | 0.18.1 | GPL-3.0; includes native/runtime components |
| youtubedl-android ffmpeg | 0.18.1 | Verify bundled FFmpeg build configuration and codec licenses |
| AndroidX / Jetpack | versions catalog | Apache-2.0 |
| OkHttp | 5.3.2 | Apache-2.0 |
| Kotlin Coroutines | 1.10.2 | Apache-2.0 |
| Kotlinx Serialization | 1.9.0 | Apache-2.0 |

This is an initial inventory, not a complete SBOM. CI retains the resolved releaseRuntimeClasspath dependency graph as a separate artifact for review, but that text report is not an SPDX/CycloneDX SBOM and does not enumerate every packaged native binary or license notice. Generate a complete SBOM from the exact release build and reconcile it with the APK contents before distribution. Verify native binary notices and GPL source obligations. Never copy proprietary YouTube assets or source.


## Distribution and compliance gates

- NewPipeExtractor is distributed under GPL-3.0-or-later. Keep its license text, notices and the exact corresponding source for the version used in the shipped build available to recipients.
- The youtubedl-android library is GPL-3.0. Review the wrapper's bundled native libraries and runtime components as shipped for the exact Android ABIs; preserve all included notices and provide the corresponding source or a compliant written offer where required.
- The youtubedl-android FFmpeg artifact must be audited independently. FFmpeg's effective license depends on the build configuration and enabled codecs; do not assume LGPL-only without inspecting the exact bundled binary's configuration and notices.
- AndroidX, OkHttp, Kotlin Coroutines and Kotlinx Serialization are listed as Apache-2.0 in their upstream project notices. Include their applicable license texts in a generated third-party notices bundle.
- This inventory is intentionally conservative and is not a complete Software Bill of Materials (SBOM). Generate an SBOM from the exact release dependency graph, inspect transitive/native components, and reconcile every shipped artifact before public distribution.
- Do not distribute a signed APK until the signing identity, update-key custody, package ID, versioning, and release artifact hashes are independently verified.

## Integrity verification

`gradle/verification-metadata.xml` now enables Gradle metadata checksum verification and records SHA-256 checksums for the resolved dependency artifacts. Signature verification remains disabled because not every repository/artifact publishes verifiable signatures. The narrowly scoped trusted-artifact entries for the pinned Media3 DASH module and Android resource compiler are documented inline in that file; review them whenever those versions change.

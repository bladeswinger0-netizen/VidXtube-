#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
python3 - <<'PY'
from pathlib import Path
import tomllib
import xml.etree.ElementTree as ET

manifest = ET.parse("app/src/main/AndroidManifest.xml").getroot()
services = {node.attrib.get("{http://schemas.android.com/apk/res/android}name"): node
            for node in manifest.findall(".//service")}
assert "app.vidxtube.core.player.VidxlyPlaybackService" not in services, "VidxLY is declared by core:player only"
assert "app.vidxtube.swarlyx.service.SwarlyxPlaybackService" in services
player_manifest = ET.parse("core/player/src/main/AndroidManifest.xml").getroot()
player_services = {node.attrib.get("{http://schemas.android.com/apk/res/android}name") for node in player_manifest.findall(".//service")}
assert "app.vidxtube.core.player.VidxlyPlaybackService" in player_services

catalog = tomllib.loads(Path("gradle/libs.versions.toml").read_text())
assert catalog["versions"]["newpipe"] == "v0.27.1"
assert "desugar-jdk-libs" in catalog["libraries"]
app_gradle = Path("app/build.gradle.kts").read_text()
assert "isCoreLibraryDesugaringEnabled = true" in app_gradle
assert "coreLibraryDesugaring(libs.desugar.jdk.libs)" in app_gradle

vidxly = Path("core/player/src/main/java/app/vidxtube/core/player/VidxlyPlaybackService.kt").read_text()
swarlyx = Path("app/src/main/java/app/vidxtube/swarlyx/service/SwarlyxPlaybackService.kt").read_text()
manager = Path("core/player/src/main/java/app/vidxtube/core/player/organ/PlaybackFocusManager.kt").read_text()
assert 'SESSION_ID = "vidxly_session"' in vidxly and "NOTIFICATION_ID = 1001" in vidxly
assert 'SESSION_ID = "swarlyx_session"' in swarlyx and "NOTIFICATION_ID = 1002" in swarlyx
assert "audioOnlyActive" not in vidxly and "EXTRA_AUDIO_ONLY" not in vidxly
assert "PlaybackFocusManager.onVidxlyPlaybackStarting()" in vidxly
assert "PlaybackFocusManager.onSwarlyxPlaybackStarting()" in swarlyx
assert "registerVidxly" in manager and "registerSwarlyx" in manager

screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text()
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text()
assert "SwarlyxPlaybackService::class.java" in Path("app/src/main/java/app/vidxtube/swarlyx/SwarlyxViewModel.kt").read_text()
assert "VidxlyPlaybackService::class.java" not in screen
assert "SwarlyxViewModel.Factory(context, dao)" in screen
assert "val selectedVideo by vidxlyViewModel.selectedVideo.collectAsState()" in main
assert "val streamVariants by vidxlyViewModel.adaptiveStreams.collectAsState()" in main

vm = Path("app/src/main/java/app/vidxtube/swarlyx/SwarlyxViewModel.kt").read_text()
extractor = Path("app/src/main/java/app/vidxtube/swarlyx/extraction/SwarlyxAudioExtractor.kt").read_text()
search = Path("app/src/main/java/app/vidxtube/swarlyx/search/YtMusicInnerTubeClients.kt").read_text()
lyrics = Path("app/src/main/java/app/vidxtube/swarlyx/lyrics/SwarlyxLyricsClients.kt").read_text()
assert "extractor.extractBestAudio(track.watchUrl)" in vm
assert "dao.replaceAudioQueue" in vm and "AudioQueuePolicy.nextAfterFailure" in vm
assert "NewPipeRuntime.initialize()" in extractor
assert "DeliveryMethod.PROGRESSIVE_HTTP" in extractor
assert '"WEB_REMIX"' in search and '"RDAMVM$seedVideoId"' in search
assert "LrclibLyricsRepository" in vm and "YtMusicInnerTubeLyricsClient" in vm
assert "https://lrclib.net/api/get" in lyrics and "https://music.youtube.com/youtubei/v1/browse" in lyrics

commands = Path("core/player/src/main/java/app/vidxtube/core/player/PlaybackCommands.kt").read_text()
assert '"app.vidxtube.swarlyx.service.SwarlyxPlaybackService"' in commands
print("PASS: PDF dual-service architecture, independent ViewModels, extraction, InnerTube, lyrics and dependencies")
PY

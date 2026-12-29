#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

required=(
  scripts/apk_inventory.py
  settings.gradle.kts app/build.gradle.kts app/src/main/AndroidManifest.xml
  app/src/main/java/app/vidxtube/MainActivity.kt
  app/src/main/java/app/vidxtube/FluidNebula.kt
  core/player/src/main/java/app/vidxtube/core/player/PcmSpectrumTap.kt
  core/player/src/test/java/app/vidxtube/core/player/PcmSpectrumTapTest.kt
  app/src/main/java/app/vidxtube/AboutScreen.kt
  app/src/main/res/layout/player_view_texture.xml
  app/src/main/res/layout/player_view_pip.xml
  core/model/src/main/java/app/vidxtube/core/model/VideoModels.kt
  core/model/src/main/java/app/vidxtube/core/model/AudioStreamSelector.kt
  core/model/src/main/java/app/vidxtube/core/model/AudioQueuePolicy.kt
  core/model/src/test/java/app/vidxtube/core/model/AudioQueuePolicyTest.kt
  core/player/src/main/java/app/vidxtube/core/player/AudioSuccessorPolicy.kt
  core/player/src/test/java/app/vidxtube/core/player/AudioSuccessorPolicyTest.kt
  core/model/src/main/java/app/vidxtube/core/model/AudioStreamHealthPolicy.kt
  core/model/src/main/java/app/vidxtube/core/model/AudioTrackMatchPolicy.kt
  core/model/src/test/java/app/vidxtube/core/model/AudioStreamSelectorTest.kt
  core/model/src/test/java/app/vidxtube/core/model/AudioStreamHealthPolicyTest.kt
  core/model/src/test/java/app/vidxtube/core/model/AudioTrackMatchPolicyTest.kt
  core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt
  core/player/src/main/java/app/vidxtube/core/player/PlaybackCommands.kt
  core/extractor/src/main/java/app/vidxtube/core/extractor/VideoExtractionRepository.kt
  core/database/src/main/java/app/vidxtube/core/database/VidXtubeDatabase.kt
  core/community/src/main/java/app/vidxtube/core/community/CommunityApi.kt
  core/sabr/build.gradle.kts
  core/model/src/main/java/app/vidxtube/core/model/SabrPlaybackMetadata.kt
  core/extractor/src/main/java/app/vidxtube/core/extractor/InnerTubeXProvider.kt
  core/player/src/main/java/app/vidxtube/core/player/SabrPlaybackSourceFactory.kt
  core/player/src/main/java/app/vidxtube/core/player/SabrOkHttpDataSource.kt
  core/player/src/main/java/app/vidxtube/core/player/SabrPlaybackRegistry.kt
  core/sabr/src/main/java/app/vidxtube/core/sabr/protocol/UmpPartReader.kt
  core/sabr/src/test/java/app/vidxtube/core/sabr/protocol/UmpPartReaderTest.kt
  core/extractor/src/test/java/app/vidxtube/core/extractor/VideoExtractionRepositoryTest.kt
  core/network/src/test/java/app/vidxtube/core/network/LyricsRepositoryTest.kt
  core/network/src/main/java/app/vidxtube/core/network/LyricsPlusProvider.kt
  core/network/src/main/java/app/vidxtube/core/network/BetterLyricsProvider.kt
  core/network/src/main/java/app/vidxtube/core/network/SwarlyxLyricsEngineProvider.kt
  core/network/src/test/java/app/vidxtube/core/network/SwarlyxLyricsEngineProviderTest.kt
  lyrics-service/main.py lyrics-service/requirements.txt lyrics-service/tests/test_policy.py
  core/network/src/main/java/app/vidxtube/core/network/LyricsSelectionPolicy.kt
  core/network/src/test/java/app/vidxtube/core/network/BetterLyricsProviderTest.kt
  app/src/main/java/app/vidxtube/SwarlyxRomanizer.kt
  core/network/src/test/java/app/vidxtube/core/network/LyricsPlusProviderTest.kt
  core/network/src/test/java/app/vidxtube/core/network/LyricsSelectionPolicyTest.kt
)
for file in "${required[@]}"; do
  test -s "$file" || { echo "FAIL: missing or empty $file"; exit 1; }
done

assert_contains() {
  grep -Fq -- "$2" "$1" || { echo "FAIL: expected '$2' in $1"; exit 1; }
}
APP=app/src/main/java/app/vidxtube/MainActivity.kt
PLAYER=core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt
EXTRACT=core/extractor/src/main/java/app/vidxtube/core/extractor/VideoExtractionRepository.kt
DB=core/database/src/main/java/app/vidxtube/core/database/VidXtubeDatabase.kt
COMM=core/community/src/main/java/app/vidxtube/core/community/CommunityApi.kt
SWARLYX=app/src/main/java/app/vidxtube/SwarlyxScreen.kt

# Audio playback must validate the resolved recording before accepting its stream.
python3 - <<'PY'
from pathlib import Path
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
model = Path("core/model/src/main/java/app/vidxtube/core/model/AudioTrackMatchPolicy.kt").read_text(encoding="utf-8")
test = Path("core/model/src/test/java/app/vidxtube/core/model/AudioTrackMatchPolicyTest.kt").read_text(encoding="utf-8")
resolved = activity.index("is ResolveOutcome.Resolved -> {")
match = activity.index("AudioTrackMatchPolicy.evaluate(video, outcome.video)", resolved)
stream_select = activity.index("streamVariants = if (audioOnlyMode)", match)
assert match < stream_select, "Swarlyx must validate track identity before accepting stream variants"
assert "if (requestId == playbackRequest && audioOnlyMode)" in activity[resolved:match]
assert "DEFAULT_DURATION_TOLERANCE_SECONDS = 5L" in model
assert "requested.id != resolved.id" in model
assert "requestedTitle != resolvedTitle" in model
assert "requestedArtist != resolvedArtist" in model
assert "difference > tolerance" in model
for case in ("acceptsExactRecordingAndFiveSecondDurationDifference",
             "rejectsDurationDifferenceGreaterThanFiveSeconds",
             "rejectsDifferentCanonicalRecordingId",
             "rejectsTitleMismatch",
             "rejectsArtistMismatchButNormalizesTopicChannelSuffix",
             "toleratesUnavailableOptionalMetadata"):
    assert case in test, f"Missing audio match test: {case}"
print("PASS: Swarlyx recording identity and ±5-second duration gate precede stream acceptance")
PY

# Selecting a Swarlyx track must not race ahead of its durable queue update.
python3 - <<'PY'
from pathlib import Path
source = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
start = source.index("fun playTracks(")
end = source.index("\n    fun search()", start)
block = source[start:end]
assert block.index("dao.replaceAudioQueue") < block.index("onPlay(queue, index)"), (
    "Swarlyx must persist its replacement queue before starting the selected track"
)
assert "catch (cancelled: CancellationException)" in block, (
    "Swarlyx queue persistence must propagate coroutine cancellation"
)
assert "The audio queue could not be saved" in block, (
    "Swarlyx must surface queue persistence failures"
)

# Audio-only Swarlyx handoffs must never construct a merged video/audio source.
player = Path("core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt").read_text(encoding="utf-8")
audio_source_branch = player.index("if (audioOnly || audioUri == null)")
merge_branch = player.index("MergingMediaSource(videoSource, audioSource)")
assert audio_source_branch < merge_branch
assert "if (audioOnly || audioUri == null)" in player, (
    "Audio-only playback must use one genuine audio source, not a merged source pair"
)
assert "val audioQueueMutex = remember { Mutex() }" in source, (
    "Swarlyx queue mutations must share a composition-scoped mutex"
)
enqueue_start = source.index("fun enqueueTrack(")
play_start = source.index("fun playTracks(", enqueue_start)
enqueue_block = source[enqueue_start:play_start]
assert "audioQueueMutex.withLock" in enqueue_block, (
    "Swarlyx enqueue must serialize its read-modify-write operation"
)
assert "dao.getAudioQueue()" in enqueue_block, (
    "Swarlyx enqueue must read the latest persisted queue while holding the lock"
)
assert source.count("audioQueueMutex.withLock") >= 3, (
    "Swarlyx enqueue, play-selection, and removal must share the queue mutex"
)
assert "val remaining = dao.getAudioQueue()" in source, (
    "Swarlyx queue removal must read the latest persisted queue, not a stale Compose snapshot"
)
assert "onQueueChanged(queue)" in block, (
    "Swarlyx must publish the exact queue snapshot that was persisted before playback"
)

# Every audio queue handoff must preserve VidxSrot's independent video Up Next context.
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
audio_failure_start = activity.index("if (audioOnlyRequested) {")
audio_failure_end = activity.index("val failedIndex = autoplayItems.indexOfFirst", audio_failure_start)
audio_failure = activity[audio_failure_start:audio_failure_end]
assert "updateAutoplayContext = false" in audio_failure, (
    "Skipping an unavailable Swarlyx track must not replace VidxSrot's video Up Next state"
)
ended_start = activity.index("if (audioOnlyMode) {", activity.index("fun handleVideoEnded()"))
ended_end = activity.index("} else {", ended_start)
audio_ended = activity[ended_start:ended_end]
assert "updateAutoplayContext = false" in audio_ended, (
    "Natural Swarlyx queue advance must not replace VidxSrot's video Up Next state"
)
assert "autoplayItemsForVideo = autoplayItems" not in audio_failure + audio_ended, (
    "Audio queue transitions must not pass the video autoplay list as their queue"
)
open_video_start = activity.index("fun openVideo(")
open_video_end = activity.index("LaunchedEffect(playbackSessionChecked", open_video_start)
open_video = activity[open_video_start:open_video_end]
reset_guard = open_video.index("if (updateAutoplayContext && !isAutomaticRefresh)")
reset_assignment = open_video.index("recommendationsOwnUpNext = false")
assert reset_guard < reset_assignment, (
    "Swarlyx track selection must preserve VidxSrot's recommendations-owned Up Next mode"
)
print("PASS: Swarlyx queue persistence, playback ordering, mutation serialization, and cross-queue isolation")
PY

# The two personalities must be separate conditional shell roots, not nested scaffolds.
python3 - <<'PY'
from pathlib import Path
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
music_root = activity.index("if (experienceMode == ExperienceMode.MUSIC) {")
music_shell = activity.index("SwarlyxExperienceShell(onTransform = { switchExperience() })", music_root)
video_provider = activity.index('SaveableStateProvider("vidxsrot")', music_shell)
video_scaffold = activity.index("Scaffold(", video_provider)
assert music_root < music_shell < video_provider < video_scaffold
assert "experienceMode == ExperienceMode.MUSIC -> {" not in activity, (
    "Swarlyx must not remain a branch nested inside the VidxSrot Scaffold"
)
assert 'SaveableStateProvider("swarlyx")' in activity[music_root:video_provider]
assert 'SaveableStateProvider("vidxsrot")' in activity[video_provider:video_scaffold]
print("PASS: VidxSrot and Swarlyx compose as independent conditional shell roots with separate saveable-state namespaces")
PY

# Keep Activity-level shell scopes closed before file-level composables.
# The Quantum Morph overlay is the final child of the shared MaterialTheme/Box,
# so validate its placement and the final enclosing scope closures independently
# of the number of conditional organ branches above it.
python3 - <<'PY'
from pathlib import Path
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
search = activity.index("@Composable\nprivate fun SearchContent")
prefix = activity[:search].rstrip()
overlay = prefix.index("QuantumMorphOverlay(")
box = prefix.index("Modifier.fillMaxSize().graphicsLayer")
assert box < overlay, "Quantum Morph overlay must be drawn inside the shared root Box"
assert prefix.endswith("        }\n    }\n}"), (
    "The root Box, MaterialTheme and Activity composable must close before file-level composables"
)
assert activity.index("@Composable\nprivate fun SearchResultCard") > search
print("PASS: Activity root scopes close and Quantum Morph overlay stays inside the shared root Box")
PY

assert_contains "$APP" 'MediaController.Builder'
assert_contains "$APP" 'AboutScreen(modifier = Modifier.fillMaxSize().padding(padding))'
assert_contains 'feature/home/src/main/java/app/vidxtube/feature/home/HomeScreens.kt' 'SrotInfinityBrandMark(modifier = Modifier.size(58.dp))'
assert_contains 'feature/home/src/main/java/app/vidxtube/feature/home/HomeScreens.kt' 'ic_vidxsrot_peak_foreground'
assert_contains 'app/src/main/java/app/vidxtube/AboutScreen.kt' 'SrotInfinityBrandMark(modifier = Modifier.size(52.dp))'
assert_contains "app/src/main/java/app/vidxtube/AboutScreen.kt" 'A² PRESENTS'
assert_contains "app/src/main/java/app/vidxtube/AboutScreen.kt" 'Watch Without Limits. Discover Without Boundaries.'
assert_contains 'feature/home/src/main/java/app/vidxtube/feature/home/HomeScreens.kt' 'Watch Without Limits. Discover Without Boundaries.'
assert_contains "app/src/main/java/app/vidxtube/AboutScreen.kt" 'Privacy & data'
assert_contains "app/src/main/java/app/vidxtube/AboutScreen.kt" 'Technology & acknowledgements'
assert_contains "app/src/main/java/app/vidxtube/AboutScreen.kt" 'SponsorBlock, DeArrow and Return YouTube Dislike'
if grep -Fqi 'AI-assisted development' app/src/main/java/app/vidxtube/AboutScreen.kt; then echo 'FAIL: removed AI-assisted wording has returned'; exit 1; fi
if grep -Fq 'installedVersion(context)' app/src/main/java/app/vidxtube/AboutScreen.kt; then echo 'FAIL: application details must remain omitted from About'; exit 1; fi
assert_contains "$APP" 'YtDlpFallbackProvider(context.applicationContext)'
assert_contains "$APP" 'PlaybackCommands.play'
assert_contains "$APP" 'Playback belongs to the shared app coordinator'
assert_contains "$APP" 'extractionRepository.resolveAudioOnly(video.url)'
assert_contains "$APP" 'livePositionMs, wasPlaying ->'
assert_contains "$APP" 'resumePositionMs = livePositionMs.coerceAtLeast(0L)'
assert_contains "$APP" 'currentPlaybackPositionMs = resumePositionMs'
assert_contains "$APP" 'attachToExistingSession = true'
assert_contains "$APP" 'onPlaybackPlayingChanged(wasPlaying)'
assert_contains "$APP" 'onExpand = { onExpand(active.currentPosition.coerceAtLeast(0L), active.playWhenReady) }'
assert_contains "$APP" 'startPlayback = false, // shared coordinator starts both video and audio experiences'
assert_contains "$APP" 'LaunchedEffect('
assert_contains "$APP" 'startPlayback = false, // shared coordinator starts both video and audio experiences'
assert_contains "$APP" 'audioOnlyMode = extras?.getBoolean('
assert_contains "$APP" 'PlaybackCommands.EXTRA_AUDIO_ONLY, audioOnlyMode'
assert_contains "$PLAYER" 'putBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, audioOnly)'
assert_contains "$APP" 'enterPictureInPictureMode(pictureInPictureParams())'
assert_contains "$APP" 'onPictureInPictureModeChanged'
if grep -Fq 'PipPlayerActivity' app/src/main/AndroidManifest.xml; then echo 'FAIL: duplicate PiP activity remains registered'; exit 1; fi
assert_contains "$APP" 'collapseOnDownSwipe'
assert_contains "$APP" 'vidxlyDao.getHistoryItem(video.id)'
assert_contains "$APP" 'QueueItemEntity'
assert_contains "$PLAYER" 'MediaSession.Builder'
assert_contains "$PLAYER" 'val resumePosition = requestedPosition'
assert_contains "$PLAYER" 'saveCheckpointRecipe(commandIntent, requestedPlayWhenReady, resumePosition)'
assert_contains "$PLAYER" 'private fun saveCheckpointRecipe(source: Intent, wasPlaying: Boolean, positionMs: Long)'
assert_contains "$PLAYER" 'PlaybackCheckpointPolicy.canonicalMediaId('
assert_contains "$PLAYER" '.putLong("position_ms", PlaybackCheckpointPolicy.positionMs(positionMs))'
assert_contains "$PLAYER" 'private fun migrateLegacyStreamCheckpoint()'
assert_contains "$PLAYER" 'editor.commit()'
python3 - <<'PY'
from pathlib import Path
service = Path("core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt").read_text(encoding="utf-8")
start = service.index("private fun saveCheckpointRecipe(")
end = service.index("\n    /**", start)
recipe = service[start:end]
for forbidden in ("EXTRA_MEDIA_URI", "EXTRA_AUDIO_URI", "EXTRA_VIDEO_HEADERS",
                  "EXTRA_AUDIO_HEADERS", "EXTRA_CAPTIONS", "EXTRA_ARTWORK_URI"):
    assert forbidden not in recipe, f"Durable checkpoint must not persist {forbidden}"
assert "PlaybackCheckpointPolicy.canonicalMediaId(" in recipe
assert "PlaybackCheckpointPolicy.positionMs(positionMs)" in recipe
print("PASS: durable checkpoint stores canonical identity and intent, never expiring stream secrets")
PY
recipe_line="$(grep -n 'saveCheckpointRecipe(commandIntent, requestedPlayWhenReady, resumePosition)' "$PLAYER" | head -n 1 | cut -d: -f1)"
source_lines="$(grep -n 'activePlayer.setMediaSource(source, resumePosition)' "$PLAYER" | cut -d: -f1)"
test -n "$recipe_line" && test -n "$source_lines" || {
  echo 'FAIL: replacement checkpoint recipe or media-source preparation call is missing'; exit 1
}
while IFS= read -r source_line; do
  test "$recipe_line" -lt "$source_line" || {
    echo 'FAIL: replacement checkpoint recipe must be committed before every media-source preparation path'; exit 1
  }
done <<< "$source_lines"
if grep -Fq 'activePlayer.currentPosition' "$PLAYER"; then
  echo 'FAIL: stream replacement must honor the explicit captured resume position'; exit 1
fi
assert_contains "$PLAYER" '.putBoolean("was_playing", wasPlaying)'
assert_contains "$PLAYER" 'prefs.getBoolean("was_playing", true)'
assert_contains "$PLAYER" 'override fun onPlayWhenReadyChanged('
assert_contains "$PLAYER" 'val requestedPlayWhenReady = commandIntent.getBooleanExtra(PlaybackCommands.EXTRA_PLAY_WHEN_READY, true)'
assert_contains "$PLAYER" 'private fun persistCheckpointPosition(commitToDisk: Boolean = false)'
assert_contains "$PLAYER" 'if (commitToDisk) editor.commit() else editor.apply()'
assert_contains "$PLAYER" 'persistCheckpointPosition(commitToDisk = true)'
assert_contains "$PLAYER" 'override fun onTaskRemoved(rootIntent: Intent?)'
assert_contains "$PLAYER" 'override fun onDestroy()'
assert_contains "$PLAYER" 'MergingMediaSource'
assert_contains "$PLAYER" 'SabrPlaybackSourceFactory.create(this, sabrMetadata, videoItem)'
assert_contains 'core/extractor/src/main/java/app/vidxtube/core/extractor/InnerTubeXProvider.kt' 'sabrFirst = true'
assert_contains 'core/extractor/src/main/java/app/vidxtube/core/extractor/InnerTubeXProvider.kt' 'allowSabr = true'
assert_contains 'core/extractor/src/main/java/app/vidxtube/core/extractor/InnerTubeXProvider.kt' 'SabrPlaybackMetadata('
assert_contains 'core/player/src/main/java/app/vidxtube/core/player/SabrOkHttpDataSource.kt' 'requestBuilder.post(requestBody)'
assert_contains 'core/player/src/main/java/app/vidxtube/core/player/SabrPlaybackRegistry.kt' 'fun take('
assert_contains "$PLAYER" 'sponsorTicker'
assert_contains "$PLAYER" 'ACTION_UPDATE_SPONSOR_SEGMENTS'
assert_contains "$APP" 'private fun VidxlyHorizonCapsule('
assert_contains "$APP" 'inflate(R.layout.player_view_texture, null, false)'
assert_contains "$APP" 'R.layout.player_view_texture'
assert_contains "$APP" 'R.layout.player_view_pip'
assert_contains "$APP" 'encodeVideoSnapshot(results)'
assert_contains "$APP" 'decodeVideoSnapshot(uiState.getString("watch_results", null))'
assert_contains "$APP" 'surfaceRebindVersion += 1'
assert_contains "$APP" 'key(surfaceRebindVersion) {'
assert_contains "$APP" 'pendingEndedMediaId'
assert_contains "$APP" 'setEnableComposeSurfaceSyncWorkaround(true)'
assert_contains 'app/src/main/res/layout/player_view_texture.xml' 'app:surface_type="surface_view"'
if grep -Fq 'setUseTextureView(true)' "$APP"; then echo 'FAIL: PlayerView has no runtime surface-type setter'; exit 1; fi
assert_contains "$APP" 'onEnded = ::handleVideoEnded'
assert_contains "$APP" 'isAutoplayTransition: Boolean = false'
assert_contains "$APP" 'skipUnavailableAutoplayItem'
assert_contains "$APP" 'Skipping an unavailable video and continuing.'
assert_contains "$APP" 'private val activityPlaybackListener = object : Player.Listener'
assert_contains "$APP" 'if (playbackState != Player.STATE_ENDED) return'
assert_contains "$APP" 'attachPictureInPictureSurface(activeController)'
assert_contains "$APP" 'pipSurfaceCallback = surfaceCallback'
assert_contains "$APP" 'holder?.addCallback(surfaceCallback)'
assert_contains "$APP" 'enterPlayerPictureInPicture()'
assert_contains "$APP" 'holder::removeCallback'
assert_contains "$APP" 'schedulePictureInPictureRetry'
assert_contains "$APP" 'pipEntryRetryCount >= 12'
assert_contains "$APP" 'onPlaybackEndedChanged = { callback ->'
assert_contains "$APP" 'private var pipSurfaceController: MediaController? = null'
assert_contains "$APP" 'onControllerChanged(controller)'
assert_contains "$APP" 'val activeController = pipSurfaceController'
assert_contains "$APP" 'val surfaceReady = (view.videoSurfaceView as? android.view.SurfaceView)'
assert_contains 'app/src/main/res/layout/player_view_pip.xml' 'app:surface_type="surface_view"'
assert_contains "$APP" 'Do not clear this controller when PiP starts.'
assert_contains "$APP" 'onSelectStream'
assert_contains "$APP" 'sponsorCategoriesExpanded'
assert_contains "core/model/src/main/java/app/vidxtube/core/model/CaptionTrackSelector.kt" 'startsWith("en-", ignoreCase = true)'
assert_contains "$APP" 'var settingsTab by remember(mediaId)'
assert_contains "$APP" 'rememberSaveable'
assert_contains "$APP" 'putBoolean("search_open", searchOpen)'
assert_contains "$APP" 'val enterPictureInPictureSafely: () -> Unit'
assert_contains "$APP" 'exact scroll position on return'
assert_contains "$APP" 'withFrameNanos { }'
if grep -Fq 'returnToSearchAfterPip' "$APP"; then echo 'FAIL: PiP return still collapses the watch page'; exit 1; fi
if grep -Fq 'Text("Minimise")' "$APP" || grep -Fq 'Text("Now playing")' "$APP" || grep -Fq 'Text("Close")' "$APP"; then
  echo 'FAIL: redundant player header actions or status text remain visible'; exit 1
fi
if grep -Fq 'Video quality ·' "$APP"; then
  echo 'FAIL: video quality is exposed outside player settings'; exit 1
fi
assert_contains "$APP" 'setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT)'
assert_contains "$APP" 'fullScreen && !inPipMode'
assert_contains "$APP" 'onToggleFullscreen'
assert_contains "$APP" 'Compact, video-first transport'
assert_contains 'app/src/main/res/layout/player_view_texture.xml' 'app:surface_type="surface_view"'
assert_contains "$APP" 'StreamVariantSelector.qualityOptionIndices(streamVariants).forEach { index ->'
assert_contains "$APP" 'AudioStreamSelector.bestIndex(streamVariants)'
assert_contains "$APP" 'AudioStreamSelector.fallbackIndex('
assert_contains "$SWARLYX" 'onRecoverableStreamError(player.currentPosition.coerceAtLeast(0L))'
assert_contains "$SWARLYX" 'StreamErrorClassifier.isRecoverable(error)'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/AudioStreamSelectorTest.kt" 'fallbackPrefersNearestLowerAudioBitrate'
assert_contains "$APP" 'streamPrimaryLabel(variant)'
assert_contains "$APP" 'StreamVariantSelector.standardQualityLabel(height)'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/StreamVariantSelectorTest.kt" 'nonStandardSourceHeightsMapToStandardQualityTiers'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/StreamVariantSelectorTest.kt" 'qualityOptionsKeepEveryAvailableRenditionIncludingSameTierVariants'
assert_contains "$APP" 'StreamVariantSelector.standardQualityLabel(height)'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/StreamVariantSelectorTest.kt" 'standardQualityLabel(1608)'
assert_contains "$APP" 'streamDetailLabel(variant)'
assert_contains "$APP" 'var queueExpanded by rememberSaveable'
assert_contains "$APP" 'if (queueExpanded)'
if grep -Fq 'streamVariants.chunked(2)' "$APP"; then echo 'FAIL: cramped two-column quality chips remain'; exit 1; fi
assert_contains "$APP" 'var controlsVisible by remember(mediaId)'
assert_contains "$APP" 'delay(4_500L)'
assert_contains "$APP" 'setOnClickListener { controlsVisible = !controlsVisible }'
assert_contains "$APP" 'ModalBottomSheet('
assert_contains "$APP" 'PLAYER CONTROL'
assert_contains "$APP" 'Playback speed'
assert_contains "$APP" 'High-contrast style'
assert_contains "$APP" 'AnimatedVisibility('
assert_contains "$APP" 'verticalScroll(rememberScrollState())'
assert_contains "$APP" 'var autoplayListIsExplicit by remember { mutableStateOf(uiState.getBoolean("autoplay_explicit", false)) }'
assert_contains "$APP" 'autoplayListIsExplicit = true'
assert_contains "$APP" 'if (!autoplayListIsExplicit) {'
assert_contains "$APP" 'autoplayItems = (listOf(outcome.video) + relatedVideos).distinctBy(Video::id)'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/AutoplayQueuePolicyTest.kt" 'returnsTheNextItemInVisibleOrder'
assert_contains "$APP" 'var recommendationsOwnUpNext by remember { mutableStateOf(uiState.getBoolean("recommendations_own_up_next", false)) }'
assert_contains "$APP" '{ openVideo(it) }, ::enqueueVideo, ::openPlaylist, ::openChannel,'
assert_contains "$APP" 'playFromList(suggestion, listOfNotNull(selectedVideo) + relatedVideos)'
assert_contains "$APP" 'if (!autoplayListIsExplicit && searchOpen && activeSearchQuery.isNotBlank()'
assert_contains "core/model/src/test/java/app/vidxtube/core/model/AutoplayQueuePolicyTest.kt" 'recommendationRailContinuesAfterTheTappedRecommendationInRailOrder'
assert_contains "$APP" 'The recommendation rail is the Up Next source'
assert_contains "$APP" 'SCREEN_ORIENTATION_SENSOR_LANDSCAPE'
assert_contains "$APP" 'WindowInsetsCompat.Type.systemBars()'
assert_contains "$APP" 'Recommended for this video'
assert_contains "$APP" 'captionTracks'
assert_contains "$APP" 'PlaylistVideoEntity'
videos_line="$(grep -n 'Text("VIDEOS ·' "$APP" | head -n1 | cut -d: -f1)"
playlists_line="$(grep -n 'Text("PLAYLISTS ·' "$APP" | head -n1 | cut -d: -f1)"
channels_line="$(grep -n 'Text("CHANNELS ·' "$APP" | head -n1 | cut -d: -f1)"
test -n "$videos_line" && test -n "$playlists_line" && test -n "$channels_line" &&
  test "$videos_line" -lt "$playlists_line" && test "$playlists_line" -lt "$channels_line" ||
  { echo 'FAIL: search sections must be videos, playlists, channels'; exit 1; }
assert_contains "$EXTRACT" 'info.videoOnlyStreams'
assert_contains "$EXTRACT" 'info.audioStreams'
assert_contains "$EXTRACT" 'info.subtitles'
assert_contains "$PLAYER" 'setSubtitleConfigurations'
assert_contains "$EXTRACT" 'info.relatedItems.asSequence()'
assert_contains "$EXTRACT" 'class YtDlpFallbackProvider'
assert_contains "core/extractor/src/test/java/app/vidxtube/core/extractor/VideoExtractionRepositoryTest.kt" 'audioOnlyResolutionUsesFallbackWhenPrimarySucceedsWithoutAudioFormats'
assert_contains "core/extractor/src/test/java/app/vidxtube/core/extractor/VideoExtractionRepositoryTest.kt" 'audioOnlyResolutionFailsClearlyWhenNeitherProviderReturnsAudio'
assert_contains "$EXTRACT" 'getInfo'
assert_contains "$EXTRACT" 'suspend fun resolveAudioOnly(url: String)'
assert_contains "$EXTRACT" '--no-playlist'
assert_contains "$DB" 'MIGRATION_1_2'
assert_contains "$DB" 'MIGRATION_2_3'
DAO=core/database/src/main/java/app/vidxtube/core/database/VidXtubeDao.kt
assert_contains "$DAO" 'suspend fun createAudioPlaylistWithTrack('
assert_contains "$DAO" 'return addAudioPlaylistTrack(track.copy(playlistId = playlist.playlistId, sortOrder = 0))'
assert_contains "$DAO" 'suspend fun addAudioPlaylistTrackToEnd('
assert_contains "$DAO" 'val nextOrder = nextAudioPlaylistSortOrder(track.playlistId)'
assert_contains "$DAO" 'return addAudioPlaylistTrack(track.copy(sortOrder = nextOrder))'
assert_contains "$DAO" '@Transaction'
assert_contains "$SWARLYX" 'dao.addAudioPlaylistTrackToEnd('
assert_contains "$SWARLYX" 'dao.createAudioPlaylistWithTrack('
assert_contains "$COMM" 'sponsorSegments'
assert_contains "$COMM" 'deArrowBranding'
assert_contains "$COMM" 'deArrowThumbnailUrl'
assert_contains "$COMM" 'cleanDeArrowTitle'
assert_contains "$COMM" 'returnDislike'
assert_contains "$COMM" 'returnedVideoId != requestedVideoId'
assert_contains "$COMM" 'Json.parseToJsonElement(payload).jsonArray'
assert_contains "$COMM" 'action != "skip"'
assert_contains "$COMM" 'if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) continue'
assert_contains "core/community/src/test/java/app/vidxtube/core/community/CommunityApiTest.kt" 'sponsorResponseFiltersOtherVideosAndNonSkipActions'
assert_contains "core/community/src/test/java/app/vidxtube/core/community/CommunityApiTest.kt" 'sponsorResponseRejectsInvalidRangesAndSortsValidSegments'
assert_contains "$COMM" 'parseSponsorSegments'
SABR=core/sabr/src/main/java/app/vidxtube/core/sabr/protocol/UmpPartReader.kt
assert_contains "$SABR" 'DEFAULT_MAX_PART_BYTES = 64 * 1024 * 1024'
assert_contains "$SABR" 'DEFAULT_MAX_PARTS = 4096'
assert_contains "core/sabr/src/test/java/app/vidxtube/core/sabr/protocol/UmpPartReaderTest.kt" 'decodesCompactIntegerWidthBoundaries'
test -s core/community/src/test/java/app/vidxtube/core/community/CommunityApiTest.kt

# Ensure old API-1 database installations have a migration path and no destructive fallback.
if grep -RIn 'fallbackToDestructiveMigration' app core --include='*.kt'; then
  echo 'FAIL: destructive Room migration fallback is not allowed'; exit 1
fi

# Obvious embedded credentials/private keys are not acceptable in source archives.
if grep -RInE 'AIza[0-9A-Za-z_-]{30,}|BEGIN PRIVATE KEY|BEGIN RSA PRIVATE KEY' \
  --exclude-dir=.gradle --exclude-dir=build --exclude='*.md' --exclude='check_source_only.sh' --exclude='check_project.sh' .; then
  echo 'FAIL: possible embedded credential found'; exit 1
fi

python3 - <<'PY'
from pathlib import Path
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
policy = Path("core/model/src/main/java/app/vidxtube/core/model/ExperienceHandoffPolicy.kt").read_text(encoding="utf-8")
assert "ExperienceHandoffPolicy.decide(" in main
assert "handoff.resolveVideoRendition" in main
assert "handoff.resumePositionMs" in main
assert "handoff.playWhenReady" in main
assert "enteringMusic = enteringSwarlyx" in main
assert "currentStreamIsAudioOnly = audioOnlyMode" in main
assert "currentPositionMs = currentPlaybackPositionMs" in main
assert "playWhenReady = currentPlaybackPlayWhenReady" in main
assert "if (enteringMusic) false else currentStreamIsAudioOnly" in policy
commands = Path("core/player/src/main/java/app/vidxtube/core/player/PlaybackCommands.kt").read_text(encoding="utf-8")
service = Path("core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt").read_text(encoding="utf-8")
assert "EXTRA_PLAY_WHEN_READY" in commands
assert "commandIntent.getBooleanExtra(PlaybackCommands.EXTRA_PLAY_WHEN_READY, true)" in service
assert "onPlaybackSnapshot = { positionMs, playWhenReady, isPlaying ->" in main
assert "onPlaybackPlayingChanged(isPlaying)" in main
print("PASS: experience handoff preserves the active session, live position, and play intent")
PY

python3 - <<'PY'
from pathlib import Path
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
music = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
assert "SwarlyxExperienceShell(onTransform = { switchExperience() })" in main
assert "fun SwarlyxExperienceShell(" in music
assert "Your Sound. Your World. Unbound." in music
assert 'Text("VIDXLY"' in music
assert "NavigationBarItem(destination == Destination.SWARLYX" not in main, (
    "Swarlyx is a whole-shell transformation, not a VidxSrot bottom-navigation tab"
)
print("PASS: Swarlyx has a dedicated shell and persistent transformation control")
PY

python3 - <<'PY'
from pathlib import Path
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
assert "private enum class ExperienceMode { VIDEO, MUSIC }" in main
assert "var experienceMode by rememberSaveable" in main
assert 'shellStateHolder.SaveableStateProvider("swarlyx")' in main
effect_start = main.index("    LaunchedEffect(\n        streamUrl, streamAudioUrl")
effect_end = main.index("    ) {", effect_start)
effect_keys = main[effect_start:effect_end]
assert "currentPlaybackPlayWhenReady" not in effect_keys, (
    "Pause/play snapshots must not restart the media-source coordinator effect"
)
assert "if (!inPipMode && !playerFullscreen && experienceMode == ExperienceMode.VIDEO) TopAppBar(" in main, (
    "The VidxSrot-to-Swarlyx transformation control must remain available on the watch page"
)
assert "Destination.SWARLYX" not in main
assert '.putString("experience_mode", experienceMode.name)' in main
print("PASS: shell mode is independent from the VidxSrot destination and Swarlyx state is saveable")
PY

python3 - <<'PY'
from pathlib import Path
service = Path("core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt").read_text(encoding="utf-8")
assert "override fun onPlayWhenReadyChanged(" in service
assert "persistCheckpointPosition()" in service.split("override fun onPlayWhenReadyChanged(", 1)[1].split("override fun onIsPlayingChanged", 1)[0]
assert "val requestedPlayWhenReady = commandIntent.getBooleanExtra(PlaybackCommands.EXTRA_PLAY_WHEN_READY, true)" in service
assert "saveCheckpointRecipe(commandIntent, requestedPlayWhenReady, resumePosition)" in service
assert "activePlayer.playWhenReady = requestedPlayWhenReady" in service
print("PASS: paused/buffering playback intent is checkpointed before service recovery")
PY

python3 - <<'PY'
from pathlib import Path
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
policy = Path("core/model/src/main/java/app/vidxtube/core/model/ExperienceHandoffPolicy.kt").read_text(encoding="utf-8")
assert "ExperienceHandoffPolicy.decide(" in main
assert "handoff.resolveVideoRendition" in main
assert "handoff.resumePositionMs" in main
assert "handoff.playWhenReady" in main
assert "enteringMusic = enteringSwarlyx" in main
assert "currentStreamIsAudioOnly = audioOnlyMode" in main
assert "currentPositionMs = currentPlaybackPositionMs" in main
assert "playWhenReady = currentPlaybackPlayWhenReady" in main
assert "if (enteringMusic) false else currentStreamIsAudioOnly" in policy
print("PASS: experience handoff decision is explicit and preserves live playback state")
PY

assert_contains "app/src/main/java/app/vidxtube/SwarlyxImmersiveLyrics.kt" 'LyricsTimeline.activeLineIndex(it.lines, effectivePositionMs)'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsTimeline.kt" 'fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int'
assert_contains "core/network/src/test/java/app/vidxtube/core/network/LyricsRepositoryTest.kt" 'manualSyncOffsetMovesTheHighlightedLineWithoutChangingLyrics'
assert_contains "core/network/src/test/java/app/vidxtube/core/network/LyricsRepositoryTest.kt" 'handlesUnsortedInputAndNegativePlayheadsSafely'


python3 - <<'PY'
from pathlib import Path
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
playback = main.split("onPlay = { tracks, selectedIndex ->", 1)[1].split("onPlaybackSnapshot =", 1)[0]
assert "audioOnlyRequested = true" in playback
assert "updateAutoplayContext = false" in playback
assert "autoplayItemsForVideo = autoplayItems" not in playback
open_video = main.split("fun openVideo(", 1)[1].split("fun closePlayer(", 1)[0]
assert "updateAutoplayContext: Boolean = true" in open_video
assert "if (updateAutoplayContext)" in open_video
print("PASS: Swarlyx playback preserves VidxSrot's independent autoplay context")
PY


python3 - <<'PY'
from pathlib import Path
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
queue_block = screen.split("val queuedTracks = remember(queuedEntities)", 1)[1].split("val savedTracks", 1)[0]
assert "LaunchedEffect(queuedTracks)" in queue_block
assert "onQueueChanged(queuedTracks)" in queue_block
print("PASS: persisted Swarlyx queue is rehydrated into the playback coordinator")
PY


python3 - <<'PY'
from pathlib import Path
music = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
handler = music.split("val hasSwarlyxBackStack", 1)[1].split("Column(\n        modifier = modifier.fillMaxSize()", 1)[0]
for route in ("IMMERSIVE_LYRICS", "NOW_PLAYING", "PLAYLIST_DETAIL",
              "ARTIST_DETAIL", "COLLECTION_DETAIL"):
    assert f"SwarlyxRoute.{route}" in handler, f"BackHandler omits {route}"
assert "routeStack.size > 1" in handler, "Swarlyx BackHandler must unwind the typed route stack"
for route in ("DISCOVER", "LIBRARY", "QUEUE", "HISTORY", "PLAYLISTS",
              "PLAYLIST_DETAIL", "ARTIST_DETAIL", "COLLECTION_DETAIL",
              "NOW_PLAYING", "IMMERSIVE_LYRICS"):
    assert f"SwarlyxRoute.{route}" in music, f"Missing typed Swarlyx destination: {route}"
assert "SwarlyxNavigationPolicy.back(routeStack)" in handler
assert "lyricsOpen" not in handler, "Lyrics are part of Now Playing and must not create a phantom BackHandler destination"
assert "BackHandler(enabled = hasSwarlyxBackStack)" in music
print("PASS: Swarlyx nested destinations unwind through their own BackHandler")
PY

assert_contains "$SWARLYX" 'PREAMP · HEADROOM'
assert_contains "$SWARLYX" 'PlaybackCommands.setAudioPreamp(context, preampMillibels)'
AUDIO_EFFECTS=core/player/src/main/java/app/vidxtube/core/player/AudioEngineEffects.kt
assert_contains "$AUDIO_EFFECTS" 'AudioEqualizerBands.applyPreampAndHeadroom(gains, preampMillibels)'
assert_contains "$PLAYER" 'ACTION_SET_AUDIO_PREAMP'
assert_contains "$PLAYER" 'audioEffects?.apply(audioEnginePreset, preampMillibels)'
echo 'PASS: source structure and required integrations are present'
LYRICS_UI=app/src/main/java/app/vidxtube/SwarlyxImmersiveLyrics.kt
assert_contains "$SWARLYX" 'lyricsFullScreenOpen'
assert_contains "$SWARLYX" 'SwarlyxImmersiveLyricsDialog('
assert_contains "$LYRICS_UI" 'withFrameNanos'
assert_contains "$LYRICS_UI" 'LaunchedEffect(player, isPlaying)'
assert_contains "$LYRICS_UI" 'delay(3_000L)'
assert_contains "$LYRICS_UI" 'InstrumentalBreakVisualizer()'
assert_contains "$LYRICS_UI" 'SwarlyxAmbientMesh(artworkUrl'
assert_contains "$LYRICS_UI" 'listState.animateScrollToItem('
assert_contains "$LYRICS_UI" 'userOffsetMs'
assert_contains "$LYRICS_UI" 'onOffsetChange(userOffsetMs)'
assert_contains "core/database/src/main/java/app/vidxtube/core/database/AudioEntities.kt" 'data class LyricsCacheEntity'
assert_contains "core/database/src/main/java/app/vidxtube/core/database/VidXtubeDao.kt" 'suspend fun getLyricsCache(videoId: String)'
assert_contains "core/database/src/main/java/app/vidxtube/core/database/VidXtubeDao.kt" 'suspend fun updateLyricsOffset(videoId: String, offsetMs: Long)'
assert_contains "core/database/src/main/java/app/vidxtube/core/database/VidXtubeDatabase.kt" 'val MIGRATION_5_6'
assert_contains "core/database/src/main/java/app/vidxtube/core/database/LegacySharedDatabaseMigrator.kt" 'VidXtubeDatabase.MIGRATION_5_6'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'fun parseCachedLyrics('
assert_contains "$LYRICS_UI" 'player.seekTo(timestamp)'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/SwarlyxLyricsEngineProvider.kt" 'if (url.scheme != "https")'
assert_contains "app/build.gradle.kts" 'SWARLYX_LYRICS_API_BASE_URL'
assert_contains "lyrics-service/main.py" 'CREATE TABLE IF NOT EXISTS lyrics_cache'
assert_contains "$LYRICS_UI" 'Tap a timed line to seek'
echo 'PASS: Swarlyx immersive lyrics uses the shared player clock and manual sync controls'

python3 - <<'PY'
from pathlib import Path
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
adapter = Path("core/extractor/src/main/java/app/vidxtube/core/extractor/YouTubeMusicRepository.kt").read_text(encoding="utf-8")
contract = Path("core/extractor/src/main/java/app/vidxtube/core/extractor/MusicCatalogueProvider.kt").read_text(encoding="utf-8")
gateway = Path("core/extractor/src/main/java/app/vidxtube/core/extractor/MusicSourceGateway.kt").read_text(encoding="utf-8")
assert "MusicSourceGateway(YouTubeMusicRepository())" in screen
assert "class YouTubeMusicRepository : MusicCatalogueProvider" in adapter
assert 'SOURCE_ID = "youtube_music"' in adapter
for operation in ("searchSongs", "searchArtists", "searchAlbums", "searchPlaylists", "loadArtistTracks", "loadPlaylistTracks", "loadRadioTracks", "searchMusicVideos"):
    assert f"fun {operation}(" in contract
    assert f"catalogue.{operation}(" in gateway
print("PASS: Swarlyx catalogue operations pass through the provider-neutral gateway; YouTube Music remains the sole configured provider")
PY

python3 - <<'PY'
from pathlib import Path
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
policy = Path("core/model/src/main/java/app/vidxtube/core/model/AudioStreamHealthPolicy.kt").read_text(encoding="utf-8")
tests = Path("core/model/src/test/java/app/vidxtube/core/model/AudioStreamHealthPolicyTest.kt").read_text(encoding="utf-8")
assert "AudioStreamHealthPolicy.filterPlayableAudio(outcome.streams)" in activity
assert "uri.scheme.equals(\"https\"" in policy
assert "mime.startsWith(\"audio/\")" in policy
assert "uri.rawUserInfo != null" in policy
for case in ("acceptsHttpsAudioRendition", "rejectsHttpAndMalformedUrls",
             "rejectsVideoMimeAndMergedAudioVariants",
             "toleratesMissingMimeAndBitrateButRejectsDuplicateUrls",
             "rejectsCredentialsAndLocalhost"):
    assert case in tests
print("PASS: Swarlyx filters insecure, malformed and non-audio stream candidates before playback")
PY
python3 - <<'PY'
from pathlib import Path
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
policy = Path("core/model/src/main/java/app/vidxtube/core/model/AudioQueuePolicy.kt").read_text(encoding="utf-8")
tests = Path("core/model/src/test/java/app/vidxtube/core/model/AudioQueuePolicyTest.kt").read_text(encoding="utf-8")
assert "extractionRepository.resolveAudioOnly(nextTrack.url)" in activity
assert "withTimeout(15_000L)" in activity
assert "preResolvedAudio = nextTrack.id to resolved" in activity
assert "prefetchedAudio?.second" in activity
assert "AudioTrackMatchPolicy.evaluate(nextTrack, resolved.video)" in activity
assert "val candidates = AudioStreamHealthPolicy.filterPlayableAudio(resolved.streams)" in activity
assert "AudioStreamSelector.bestIndex(candidates)" in activity
assert "PlaybackCommands.setAudioSuccessor(" in activity
assert "PlaybackCommands.clearAudioSuccessor(" in activity
assert "onTrackTransition = { mediaId ->" in activity
service = Path("core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt").read_text(encoding="utf-8")
commands = Path("core/player/src/main/java/app/vidxtube/core/player/PlaybackCommands.kt").read_text(encoding="utf-8")
assert "AudioSuccessorPolicy.insertIndex(" in service
assert "activePlayer.addMediaSource(insertIndex, source)" in service
assert "AudioSuccessorPolicy.isEligible(" in commands
assert "AudioQueuePolicy.nextAfterFailure(" in activity
assert "audioFailureHistory = audioFailureHistory + video.id" in activity
for case in ("unavailableTrackSkipsForwardWithoutRepeatingFailedItems",
             "unavailableTrackWrapsOnlyForRepeatAll",
             "unavailableTrackUsesValidatedShuffleOrder",
             "unavailableQueueTerminatesWhenEveryOtherTrackFailed"):
    assert case in tests, f"Missing queue failure test: {case}"
print("PASS: Swarlyx pre-resolves one verified next track and bounds unavailable-track skipping")
PY

# Swarlyx premium sound profiles expose only bounded ten-band curves and a persisted custom reset.
python3 - <<'PY'
from pathlib import Path
preset = Path("core/model/src/main/java/app/vidxtube/core/model/AudioEnginePreset.kt").read_text(encoding="utf-8")
test = Path("core/model/src/test/java/app/vidxtube/core/model/AudioEnginePresetTest.kt").read_text(encoding="utf-8")
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
for profile in ("PODCAST", "CLASSICAL", "ELECTRONIC", "NIGHT"):
    assert profile in preset, f"Missing Swarlyx sound profile: {profile}"
assert "expandedProfilesHaveDistinctIntentAndStableIds" in test
assert 'Text("RESET BANDS"' in screen
assert "PlaybackCommands.setCustomEqualizer(context, customEqGains)" in screen
print("PASS: Swarlyx sound profiles and custom EQ reset")
PY

# Swarlyx uses a typed, saveable stack for top-level and nested destinations.
python3 - <<'PY'
from pathlib import Path
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
policy = Path("app/src/main/java/app/vidxtube/SwarlyxNavigationPolicy.kt").read_text(encoding="utf-8")
tests = Path("app/src/test/java/app/vidxtube/SwarlyxNavigationPolicyTest.kt").read_text(encoding="utf-8")
for route in ("DISCOVER", "LIBRARY", "QUEUE", "HISTORY", "PLAYLISTS",
              "PLAYLIST_DETAIL", "ARTIST_DETAIL", "COLLECTION_DETAIL",
              "NOW_PLAYING", "IMMERSIVE_LYRICS"):
    assert f"SwarlyxRoute.{route}" in screen and route in policy, f"Missing route: {route}"
assert "rememberSaveable(stateSaver = SwarlyxRouteStackSaver)" in screen
assert "rememberSaveable(stateSaver = SwarlyxArtistSaver)" in screen
assert "rememberSaveable(stateSaver = SwarlyxCollectionSaver)" in screen
assert "SwarlyxNavigationPolicy.push(routeStack, route)" in screen
assert "SwarlyxNavigationPolicy.back(routeStack)" in screen
assert "SwarlyxNavigationPolicy.section(routeStack)" in screen
assert "nestedDestinationsPushAndBackRestoresExactParent" in tests
assert "sectionRemainsStableWhileNestedDestinationsAreOpen" in tests
assert "var libraryOpen by rememberSaveable" not in screen
print("PASS: Swarlyx typed saveable navigation covers sections, detail, Now Playing and lyrics")
PY

# Personality handoff consumes a frequently refreshed shared-session playhead snapshot.
python3 - <<'PY'
from pathlib import Path
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text(encoding="utf-8")
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
assert "onPlaybackSnapshot(positionMs, player.playWhenReady, player.isPlaying)" in screen
assert "delay(100L)" in screen, "Handoff snapshot cadence must remain at 10 Hz"
assert "currentPlaybackPositionMs = positionMs.coerceAtLeast(0L)" in main
assert "currentPlaybackPlayWhenReady = playWhenReady" in main
print("PASS: shared-session handoff snapshot refreshes position and play intent at 10 Hz")
PY

assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'lyricsPlus.findLyrics(title, it, duration)'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'LyricsPlusProvider.parsePayload'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsPlusProvider.kt" '/v2/lyrics/get'
assert_contains "core/network/src/test/java/app/vidxtube/core/network/LyricsPlusProviderTest.kt" 'parsesLyricsPlusWordTimedTimelineWithoutLosingPrecision'

assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'val nativeBest = LyricsSelectionPolicy.best(exact, searched, better, aggregated)'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'nativeBest?.lines?.any { it.words.isNotEmpty() }'
assert_contains "$LYRICS_UI" 'DisposableEffect(player)'
assert_contains "core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt" 'val aggregated = artist?.let { lyricsPlus.findLyrics(title, it, duration) }'
assert_contains "core/network/src/test/java/app/vidxtube/core/network/LyricsSelectionPolicyTest.kt" 'wordSyncedLyricsBeatLineSyncedAndPlainResults'
assert_contains "core/network/src/test/java/app/vidxtube/core/network/LyricsSelectionPolicyTest.kt" 'stableSourceOrderBreaksEqualQualityTies'

# LyricsPlus word-only responses retain their real timing and reject malformed negatives.
python3 - <<'PY'
from pathlib import Path
provider = Path("core/network/src/main/java/app/vidxtube/core/network/LyricsPlusProvider.kt").read_text(encoding="utf-8")
tests = Path("core/network/src/test/java/app/vidxtube/core/network/LyricsPlusProviderTest.kt").read_text(encoding="utf-8")
assert "words.firstOrNull()?.startTimeMs" in provider
assert "}.sortedBy { it.startTimeMs }" in provider
assert "line.words.any { it.startTimeMs >= 0L }" in provider
assert "wordOnlyTimelineIsSortedAndSuppliesItsRealFirstWordAsLineTime" in tests
assert "negativeWordTimestampsAreDiscardedAndCannotCreateSyncedLyrics" in tests
print("PASS: LyricsPlus word-only timing, ordering and negative timestamp validation")
PY

# Swarlyx lyrics cascade: documented Better Lyrics public endpoints only.
python3 - <<'PY'
from pathlib import Path
repo = Path("core/network/src/main/java/app/vidxtube/core/network/LyricsRepository.kt").read_text()
provider = Path("core/network/src/main/java/app/vidxtube/core/network/BetterLyricsProvider.kt").read_text()
tests = Path("core/network/src/test/java/app/vidxtube/core/network/BetterLyricsProviderTest.kt").read_text()
database = Path("core/database/src/main/java/app/vidxtube/core/database/VidXtubeDatabase.kt").read_text()
dao = Path("core/database/src/main/java/app/vidxtube/core/database/VidXtubeDao.kt").read_text()
screen = Path("app/src/main/java/app/vidxtube/SwarlyxScreen.kt").read_text()
lyrics_ui = Path("app/src/main/java/app/vidxtube/SwarlyxImmersiveLyrics.kt").read_text()
romanizer = Path("app/src/main/java/app/vidxtube/SwarlyxRomanizer.kt").read_text()
for endpoint in ('/getLyrics', '/qq/getLyrics', '/kugou/getLyrics'):
    assert endpoint in provider, f"Missing documented Better Lyrics endpoint: {endpoint}"
assert 'https://api.betterlyrics.org' in provider
assert 'lyrics.api.dacubeking.com' not in provider
assert 'X-API-Key' not in provider and 'Cookie' not in provider
assert 'MIN_MATCH_SCORE = 0.80' in provider
assert 'setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)' in provider
assert 'parseTtml(payload)' in provider and 'parseQrc(payload' in provider
assert 'BetterLyricsProvider(client)' in repo
assert 'LyricsSelectionPolicy.best(exact, searched, better, aggregated)' in repo
for case in ('parsesSyllableTimedTtmlAndPreservesSpanWhitespace',
             'rejectsLowConfidenceTtmlMatches',
             'parsesQrcWordDurationsAndDropsCreditsAndMetadata',
             'parsesKugouLrcFallbackWithoutInventingWordTiming',
             'rejectsLyricsOutsideRequestedRecordingDuration'):
    assert case in tests, f"Missing Better Lyrics regression test: {case}"
assert 'LyricsLineFtsEntity::class' in database and 'version = 8' in database
assert 'MIGRATION_6_7' in database and 'MIGRATION_7_8' in database
main_activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text()
legacy_migrator = Path("core/database/src/main/java/app/vidxtube/core/database/LegacySharedDatabaseMigrator.kt").read_text()
assert "VidXtubeDatabase.MIGRATION_6_7" in legacy_migrator, "Lyrics FTS migration must be registered on legacy database open"
assert 'searchCachedLyrics(matchQuery' in dao
assert 'replaceLyricsSearchLines' in screen
assert 'lyrics_line_fts MATCH' in dao or 'lyrics_line_fts.lineText MATCH' in dao
assert 'android.icu.text.Transliterator' in romanizer
assert 'Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q' in romanizer
assert '@RequiresApi(29)' in romanizer
assert 'romanizationEnabled' in lyrics_ui and 'CREDIT' in lyrics_ui
assert 'searchCachedLyrics' in screen
print("PASS: Better Lyrics TTML/QQ/KuGou, local FTS, and on-device romanization integration guards")
PY

# Media3 successor staging and repeat edge cases must remain covered by source checks.
python3 - <<'PY'
from pathlib import Path
queue = Path('core/model/src/main/java/app/vidxtube/core/model/AudioQueuePolicy.kt').read_text()
queue_tests = Path('core/model/src/test/java/app/vidxtube/core/model/AudioQueuePolicyTest.kt').read_text()
successor = Path('core/player/src/main/java/app/vidxtube/core/player/AudioSuccessorPolicy.kt').read_text()
successor_tests = Path('core/player/src/test/java/app/vidxtube/core/player/AudioSuccessorPolicyTest.kt').read_text()
screen = Path('app/src/main/java/app/vidxtube/SwarlyxScreen.kt').read_text()
service = Path('core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt').read_text()
assert 'shouldRepeatCurrent(queueSize: Int' in queue
assert 'repeatAllUsesNativeRepeatForASingleTrackQueue' in queue_tests
assert 'repeatOneUsesNativeRepeatForAnyNonEmptyQueue' in queue_tests
assert 'AudioQueuePolicy.shouldRepeatCurrent(queuedTracks.size, repeatMode)' in screen
assert 'it.startsWith("https://")' in successor and 'it.startsWith("http://")' not in successor
assert 'rejectsInvalidIdentityAndNonHttpsStream' in successor_tests
assert 'ACTION_SET_AUDIO_SUCCESSOR' in service and 'ACTION_CLEAR_AUDIO_SUCCESSOR' in service
assert 'onMediaItemTransition' in screen and 'onTrackTransition(videoId)' in screen
print('PASS: HTTPS-only successor validation, transition sync, and repeat edge cases')
PY

python3 - <<'PY'
from pathlib import Path
model = Path("core/model/src/main/java/app/vidxtube/core/model/BhavishyaPreferencePolicy.kt").read_text()
tests = Path("core/model/src/test/java/app/vidxtube/core/model/BhavishyaPreferencePolicyTest.kt").read_text()
db = Path("core/database/src/main/java/app/vidxtube/core/database/VidXtubeDatabase.kt").read_text()
dao = Path("core/database/src/main/java/app/vidxtube/core/database/VidXtubeDao.kt").read_text()
prefs = Path("app/src/main/java/app/vidxtube/PlaybackPreferences.kt").read_text()
activity = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text()
assert "enum class BhavishyaDomain" in model
assert "enum class BhavishyaFeedback" in model
assert "doesNotMixVideoAndAudio" in tests
assert "MIGRATION_7_8" in db and "version = 8" in db
assert "observeBhavishyaPreferences" in dao and "clearBhavishyaPreferences" in dao
assert "bhavishyaEnabled" in prefs and "?: false" in prefs
legacy_migrator = Path("core/database/src/main/java/app/vidxtube/core/database/LegacySharedDatabaseMigrator.kt").read_text()
assert "VidXtubeDatabase.MIGRATION_7_8" in legacy_migrator
print("PASS: Bhavishya explicit-feedback foundation is domain-isolated, local-first and opt-in by default")
PY

# Swarlyx legacy import is restart-safe: the destination data and completion
# marker must commit atomically, with an explicit non-destructive schema path.
python3 - <<'PY'
from pathlib import Path
vaults = Path("core/database/src/main/java/app/vidxtube/core/database/OrganVaults.kt").read_text(encoding="utf-8")
importer = Path("core/database/src/main/java/app/vidxtube/core/database/SwarlyxLegacyImporter.kt").read_text(encoding="utf-8")
main = Path("app/src/main/java/app/vidxtube/MainActivity.kt").read_text(encoding="utf-8")
assert "SwarlyxMigrationStateEntity::class" in vaults
assert "version = 2" in vaults
assert "MIGRATION_1_2" in vaults and "addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2)" in vaults
assert "migrationMutex = Mutex()" in importer
assert "legacy.withTransaction" in importer
assert "destination.withTransaction" in importer
assert "target.markMigrationComplete(" in importer
assert "imported = target.markMigrationComplete(" in importer
assert "!= -1L" in importer
assert "        imported" in importer
assert "target.isMigrationComplete(KEY)" in importer
legacy_migrator = Path("core/database/src/main/java/app/vidxtube/core/database/LegacySharedDatabaseMigrator.kt").read_text(encoding="utf-8")
assert "SwarlyxLegacyImporter.migrateIfNeeded(legacy, destinations.swarlyxDatabase)" in legacy_migrator
assert "fallbackToDestructiveMigration" not in vaults
print("PASS: Swarlyx migration marker is atomic, serialized and non-destructive")
PY

# Batch 2 spatial organ requirements: exact morph origin, gesture mini-player and Chrono-Disc.
assert_contains "app/src/main/java/app/vidxtube/QuantumMorphOverlay.kt" 'refractionShader.setFloatUniform("uCenter", centerX, centerY)'
assert_contains "app/src/main/java/app/vidxtube/QuantumMorphOverlay.kt" 'uniform shader content;'
assert_contains "app/src/main/java/app/vidxtube/QuantumMorphOverlay.kt" 'content.eval(warpedCoord)'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'createRuntimeShaderEffect(shader, "content")'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'remainingMorphMs'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'morphRefractionActive = false'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'delay(180L)' # NavHost swap at the exact morph midpoint
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'auto_pip_on_morph'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'Auto PiP on Morph'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'enterPictureInPictureSafely()'
assert_contains "app/src/main/java/app/vidxtube/MainActivity.kt" 'navigationBarsPadding().padding(bottom = 16.dp)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'spring(dampingRatio = 0.84f, stiffness = 1_350f)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'fullHeightScale'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'TransformOrigin(0.5f, 1f)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'onSearch(title.trim())'
assert_contains "app/src/main/java/app/vidxtube/SwarlyxScreen.kt" 'query = searchQuery'
assert_contains "app/src/main/java/app/vidxtube/SwarlyxScreen.kt" 'navigationBarsPadding().padding(bottom = 16.dp)'
assert_contains "core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt" 'duration = 250L'
assert_contains "core/player/src/main/java/app/vidxtube/core/player/VidXtubePlaybackService.kt" 'setAudioProcessors(arrayOf(pcmSpectrumTap))'
assert_contains "core/player/src/main/java/app/vidxtube/core/player/PcmSpectrumTap.kt" 'ENCODING_PCM_FLOAT'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'PcmSpectrumBus.frame.collectAsState()'
assert_contains "app/src/main/java/app/vidxtube/FluidNebula.kt" 'uBassEnergy'
assert_contains "core/player/src/test/java/app/vidxtube/core/player/PcmSpectrumTapTest.kt" 'floatPcmIsSupportedAndPassedThrough'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'onMorph(morphCenter)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'HorizonCapsuleGesturePolicy.shouldExpand(verticalDistance)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'HorizonCapsuleGesturePolicy.seekTarget('
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'Sensor.TYPE_ROTATION_VECTOR'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'rotationX = tiltY * 8f'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'rotationY = tiltX * 8f'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'ChronoDiscPolicy.targetMs(angle, safeDuration)'
assert_contains "app/src/main/java/app/vidxtube/SwarlyxScreen.kt" 'ChronoDisc('
assert_contains "app/src/main/java/app/vidxtube/SwarlyxScreen.kt" 'onSeek = { target -> activeController.seekTo(target) }'
assert_contains "app/src/test/java/app/vidxtube/ChronoDiscPolicyTest.kt" 'angleMapsAroundTheFullCircle'
assert_contains "app/src/test/java/app/vidxtube/ChronoDiscPolicyTest.kt" 'invalidDurationOrAngleCannotSeek'
echo 'PASS: Batch 2 morph origin, capsule gestures, gyro Chrono-Disc and circular seek guards'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'HorizonCapsuleGesturePolicy.shouldExpand(verticalDistance)'
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsule.kt" 'HorizonCapsuleGesturePolicy.seekTarget('
assert_contains "app/src/main/java/app/vidxtube/HorizonCapsuleGesturePolicy.kt" 'fun seekTarget('
assert_contains "app/src/test/java/app/vidxtube/HorizonCapsuleGesturePolicyTest.kt" 'horizontalSwipeMapsToBoundedPlaybackPosition'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'VelocityTracker()'
assert_contains "app/src/main/java/app/vidxtube/ChronoDisc.kt" 'HapticFeedbackConstants.CLOCK_TICK'
assert_contains "app/src/main/java/app/vidxtube/InfinityOrganTheme.kt" '0xFF070510'
assert_contains "app/src/main/java/app/vidxtube/InfinityOrganTheme.kt" '0xFF05070F'

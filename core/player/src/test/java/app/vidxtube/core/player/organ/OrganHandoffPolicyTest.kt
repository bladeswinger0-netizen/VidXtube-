package app.vidxtube.core.player.organ

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganHandoffPolicyTest {
    @Test
    fun playingVideoYieldsBeforeEnteringSwarlyx() {
        assertTrue(OrganHandoffPolicy.shouldPauseSource(
            MediaOrgan.VIDXLY, MediaOrgan.SWARLYX,
            sourceIsAudioOnly = false, sourceWasPlaying = true
        ))
    }

    @Test
    fun alreadyAudioOnlySessionDoesNotNeedVideoPauseOnMusicMorph() {
        assertFalse(OrganHandoffPolicy.shouldPauseSource(
            MediaOrgan.VIDXLY, MediaOrgan.SWARLYX,
            sourceIsAudioOnly = true, sourceWasPlaying = true
        ))
    }

    @Test
    fun playingSwarlyxAudioYieldsBeforeReturningToVidxly() {
        assertTrue(OrganHandoffPolicy.shouldPauseSource(
            MediaOrgan.SWARLYX, MediaOrgan.VIDXLY,
            sourceIsAudioOnly = true, sourceWasPlaying = true
        ))
    }

    @Test
    fun pausedPlaybackAndSameOrganMorphAreNoOps() {
        assertFalse(OrganHandoffPolicy.shouldPauseSource(
            MediaOrgan.VIDXLY, MediaOrgan.SWARLYX,
            sourceIsAudioOnly = false, sourceWasPlaying = false
        ))
        assertFalse(OrganHandoffPolicy.shouldPauseSource(
            MediaOrgan.VIDXLY, MediaOrgan.VIDXLY,
            sourceIsAudioOnly = false, sourceWasPlaying = true
        ))
    }
}

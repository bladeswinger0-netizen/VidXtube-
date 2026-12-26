package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperienceHandoffPolicyTest {
    @Test
    fun enteringMusicNeverReplacesTheCurrentVideoStream() {
        val handoff = ExperienceHandoffPolicy.decide(
            enteringMusic = true,
            currentStreamIsAudioOnly = false,
            currentPositionMs = 125_000L,
            playWhenReady = true
        )
        assertFalse(handoff.resolveVideoRendition)
        assertEquals(125_000L, handoff.resumePositionMs)
        assertTrue(handoff.playWhenReady)
    }

    @Test
    fun returningFromAudioOnlyResolvesVideoAtTheLivePlayhead() {
        val handoff = ExperienceHandoffPolicy.decide(
            enteringMusic = false,
            currentStreamIsAudioOnly = true,
            currentPositionMs = 754_321L,
            playWhenReady = false
        )
        assertTrue(handoff.resolveVideoRendition)
        assertEquals(754_321L, handoff.resumePositionMs)
        assertFalse(handoff.playWhenReady)
    }

    @Test
    fun returningFromAStreamThatAlreadyHasVideoDoesNotResolveAgain() {
        val handoff = ExperienceHandoffPolicy.decide(
            enteringMusic = false,
            currentStreamIsAudioOnly = false,
            currentPositionMs = 30_000L,
            playWhenReady = true
        )
        assertFalse(handoff.resolveVideoRendition)
    }

    @Test
    fun negativePlayheadIsClampedWithoutChangingPlaybackIntent() {
        val handoff = ExperienceHandoffPolicy.decide(
            enteringMusic = false,
            currentStreamIsAudioOnly = true,
            currentPositionMs = -10L,
            playWhenReady = false
        )
        assertEquals(0L, handoff.resumePositionMs)
        assertFalse(handoff.playWhenReady)
    }
}

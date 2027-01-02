package app.vidxtube.swarlyx.service

import org.junit.Assert.*
import org.junit.Test

class SwarlyxFreeInfinityPolicyTest {
    @Test fun moodClassificationIsDeterministic() {
        assertEquals(SwarlyxMood.INTENSE, SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(180f, .2f, .4f, .5f)))
        assertEquals(SwarlyxMood.CALM, SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(70f, .1f, .8f, .5f)))
        assertEquals(SwarlyxMood.DREAM, SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(70f, .1f, .1f, .5f)))
        assertEquals(SwarlyxMood.SPARK, SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(120f, .7f, .5f, .8f)))
        assertEquals(SwarlyxMood.FLOW, SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(110f, .4f, .5f, .5f)))
    }
    @Test fun orbPlacementIsRepeatableAndBounded() {
        val a = SwarlyxOrbLayout.place(12, 500f, 700f, 42)
        assertEquals(a, SwarlyxOrbLayout.place(12, 500f, 700f, 42))
        assertEquals(12, a.size)
        assertTrue(a.all { it.x >= it.radius && it.x <= 500f - it.radius && it.y >= it.radius && it.y <= 700f - it.radius })
    }
    @Test fun expiredStreamRefreshIsBounded() {
        assertTrue(SwarlyxStreamRecoveryPolicy.shouldRefresh(403, 0))
        assertTrue(SwarlyxStreamRecoveryPolicy.shouldRefresh(410, 1))
        assertFalse(SwarlyxStreamRecoveryPolicy.shouldRefresh(403, 2))
        assertFalse(SwarlyxStreamRecoveryPolicy.shouldRefresh(500, 0))
        assertEquals(350L, SwarlyxStreamRecoveryPolicy.backoffMs(0))
        assertEquals(900L, SwarlyxStreamRecoveryPolicy.backoffMs(1))
    }
}

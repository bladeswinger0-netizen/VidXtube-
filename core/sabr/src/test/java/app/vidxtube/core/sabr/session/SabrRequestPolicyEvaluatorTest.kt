package app.vidxtube.core.sabr.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrRequestPolicyEvaluatorTest {
    @Test fun initialRequestHonoursExplicitServerSuppression() {
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            null, null, null, null, null, null, null, false
        )
        assertEquals(
            SabrRequestDecision.SUPPRESS_INITIAL_REQUEST,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(null, null, 0, true))
        )
    }

    @Test fun initialRequestIsAllowedWhenPolicyIsAbsentOrPermitsIt() {
        assertEquals(
            SabrRequestDecision.REQUEST_INITIAL,
            SabrRequestPolicyEvaluator.evaluate(null, SabrRequestObservation(null, null, 0, true))
        )
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            null, null, null, null, null, null, null, true
        )
        assertEquals(
            SabrRequestDecision.REQUEST_INITIAL,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(null, null, 0, true))
        )
    }

    @Test fun backoffPrecedesReadaheadAndMaximumIntervalChecks() {
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            10_000, 10_000, 500, 1_000, null, null, null, null
        )
        assertEquals(
            SabrRequestDecision.WAIT_FOR_BACKOFF,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(0, 0, 499))
        )
    }

    @Test fun requestsWhenAudioOrVideoFallsBelowItsTarget() {
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            8_000, 12_000, null, null, null, null, null, null
        )
        assertEquals(
            SabrRequestDecision.REQUEST_FOR_AUDIO_READAHEAD,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(7_999, 20_000, 0))
        )
        assertEquals(
            SabrRequestDecision.REQUEST_FOR_VIDEO_READAHEAD,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(8_000, 11_999, 0))
        )
    }

    @Test fun maximumRequestIntervalPreventsIndefiniteIdleWhenReadaheadIsUnknown() {
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            null, null, 5_000, null, null, null, null, null
        )
        assertEquals(
            SabrRequestDecision.REQUEST_FOR_MAX_REQUEST_INTERVAL,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(null, null, 5_000))
        )
    }

    @Test fun missingMeasurementsNeverPretendThatReadaheadIsZero() {
        val policy = SabrSessionPolicyStore.NextRequestSnapshot(
            10_000, 10_000, null, null, null, null, null, null
        )
        assertEquals(
            SabrRequestDecision.WAIT_FOR_MORE_READAHEAD_DATA,
            SabrRequestPolicyEvaluator.evaluate(policy, SabrRequestObservation(null, null, 100))
        )
    }

    @Test fun noDataCancellationRequiresAnExplicitElapsedTimeout() {
        val policy = SabrSessionPolicyStore.CancellationSnapshot(1_000, emptyList(), 3_000)
        assertFalse(SabrRequestPolicyEvaluator.shouldCancelForNoData(policy, 2_999))
        assertTrue(SabrRequestPolicyEvaluator.shouldCancelForNoData(policy, 3_000))
        assertFalse(SabrRequestPolicyEvaluator.shouldCancelForNoData(null, 99_000))
    }
}

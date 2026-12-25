package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSuccessorPolicyTest {
    @Test fun acceptsCanonicalDistinctTrackAndHttpsStream() {
        assertTrue(AudioSuccessorPolicy.isEligible(
            "abcdefghijk", "https://stream.example/audio", "12345678901"
        ))
    }

    @Test fun rejectsInvalidIdentityAndNonHttpsStream() {
        assertFalse(AudioSuccessorPolicy.isEligible("short", "https://stream.example/audio", null))
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", "http://stream.example/audio", null))
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", "file:///tmp/audio", null))
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", null, null))
    }


    @Test fun rejectsMalformedHostlessAndCredentialBearingStreamUris() {
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", "https:///audio", null))
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", "https://user:pass@stream.example/audio", null))
        assertFalse(AudioSuccessorPolicy.isEligible("abcdefghijk", "https://stream example/audio", null))
    }

    @Test fun acceptsCaseInsensitiveHttpsSchemeWithARealHost() {
        assertTrue(AudioSuccessorPolicy.isEligible(
            "abcdefghijk", "HTTPS://stream.example/audio", null
        ))
    }

    @Test fun rejectsTheCurrentlyPlayingIdentity() {
        assertFalse(AudioSuccessorPolicy.isEligible(
            "abcdefghijk", "https://stream.example/audio", "abcdefghijk"
        ))
    }

    @Test fun invalidatesPrefetchWhenSourceTrackOrStreamChanges() {
        assertTrue(AudioSuccessorPolicy.isCacheReusable(
            "12345678901", "https://stream.example/current", "abcdefghijk",
            "12345678901", "https://stream.example/current", "abcdefghijk"
        ))
        assertFalse(AudioSuccessorPolicy.isCacheReusable(
            "12345678901", "https://stream.example/expired", "abcdefghijk",
            "12345678901", "https://stream.example/refreshed", "abcdefghijk"
        ))
        assertFalse(AudioSuccessorPolicy.isCacheReusable(
            "12345678901", "https://stream.example/current", "abcdefghijk",
            "abcdefghijk", "https://stream.example/current", "12345678901"
        ))
        assertFalse(AudioSuccessorPolicy.isCacheReusable(
            "12345678901", "https://stream.example/current", "abcdefghijk",
            "12345678901", "https://stream.example/current", "lmnopqrstuv"
        ))
    }

    @Test fun insertsImmediatelyAfterCurrentItemOnlyForValidPlayerIndex() {
        assertEquals(1, AudioSuccessorPolicy.insertIndex(0, 1))
        assertEquals(4, AudioSuccessorPolicy.insertIndex(3, 5))
        assertEquals(null, AudioSuccessorPolicy.insertIndex(-1, 5))
        assertEquals(null, AudioSuccessorPolicy.insertIndex(5, 5))
    }
}

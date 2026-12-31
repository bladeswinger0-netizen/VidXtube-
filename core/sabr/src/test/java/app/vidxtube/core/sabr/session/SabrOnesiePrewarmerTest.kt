package app.vidxtube.core.sabr.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrOnesiePrewarmerTest {
    private val prewarmer = SabrOnesiePrewarmer()

    @Test fun acceptsOnlyHttpsGoogleVideoHosts() {
        assertTrue(prewarmer.isEligible("https://rr1---sn.googlevideo.com/onesie"))
        assertTrue(prewarmer.isEligible("https://googlevideo.com/onesie"))
        assertFalse(prewarmer.isEligible("http://rr1---sn.googlevideo.com/onesie"))
        assertFalse(prewarmer.isEligible("https://example.com/onesie"))
        assertFalse(prewarmer.isEligible("https://googlevideo.com.evil.test/onesie"))
    }

    @Test fun asyncPrewarmRejectsUntrustedUrlsBeforeScheduling() {
        assertFalse(prewarmer.prewarmAsync("http://rr1---sn.googlevideo.com/onesie"))
        assertFalse(prewarmer.prewarmAsync("https://example.com/onesie"))
        assertFalse(prewarmer.prewarmAsync("https://user@googlevideo.com/onesie"))
    }

    @Test fun rejectsCredentialsFragmentsAndOversizedUrls() {
        assertFalse(prewarmer.isEligible("https://user@googlevideo.com/onesie"))
        assertFalse(prewarmer.isEligible("https://googlevideo.com/onesie#fragment"))
        assertFalse(prewarmer.isEligible("https://googlevideo.com/" + "x".repeat(8192)))
    }
}

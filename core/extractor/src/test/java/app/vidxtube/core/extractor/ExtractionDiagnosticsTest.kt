package app.vidxtube.core.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractionDiagnosticsTest {
    @Test
    fun removesSignedMediaUrlsFromMessages() {
        val result = ExtractionDiagnostics.safeMessage(
            IllegalStateException("HTTP 403 for https://cdn.example/videoplayback?token=secret&sig=private")
        )
        assertTrue(result.contains("HTTP 403"))
        assertFalse(result.contains("cdn.example"))
        assertFalse(result.contains("secret"))
        assertFalse(result.contains("private"))
    }

    @Test
    fun redactsAuthorizationAndCookieHeaders() {
        val result = ExtractionDiagnostics.safeMessage(
            IllegalStateException("Authorization: Bearer abc123 Cookie: SID=private; token=secret")
        )
        assertFalse(result.contains("abc123"))
        assertFalse(result.contains("SID=private"))
        assertFalse(result.contains("secret"))
        assertTrue(result.contains("[redacted]"))
    }

    @Test
    fun boundsLongErrorMessages() {
        val result = ExtractionDiagnostics.safeMessage(IllegalStateException("x".repeat(500)))
        assertTrue(result.length <= 240)
    }
}

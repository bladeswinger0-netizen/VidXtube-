package app.vidxtube.core.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeUrlValidatorTest {
 @Test fun acceptsSupportedYouTubeHosts() {
  listOf("https://www.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/shorts/abcdefghijk","https://youtu.be/abcdefghijk","https://youtube.com/embed/abcdefghijk","https://www.youtube-nocookie.com/embed/abcdefghijk").forEach {
   assertTrue("$it should be accepted",YouTubeUrlValidator.isValid(it))
  }
 }
 @Test fun rejectsNonYouTubeAndLookalikeHosts() {
  listOf("https://example.com/watch?v=abcdefghijk","https://youtube.com.example.org/watch?v=abcdefghijk","https://notyoutube.com/watch?v=abcdefghijk","https://youtube.com@evil.example/watch?v=abcdefghijk","file:///storage/video.mp4","javascript:alert(1)","https://youtube.com:8443/watch?v=abcdefghijk","").forEach {
   assertFalse("$it should be rejected",YouTubeUrlValidator.isValid(it))
  }
 }
}

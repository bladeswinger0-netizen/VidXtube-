package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptionTrackSelectorTest {
    private fun track(language: String, label: String, generated: Boolean = false) =
        CaptionTrack("https://example.invalid/$language.vtt", "text/vtt", language, label, generated)

    @Test fun savedOffAlwaysWins() {
        assertNull(CaptionTrackSelector.initialLanguage(listOf(track("en", "English")), "off"))
    }

    @Test fun restoresSavedLanguageIgnoringTagCase() {
        assertEquals("fr-CA", CaptionTrackSelector.initialLanguage(listOf(track("fr-CA", "French")), "FR-ca"))
    }

    @Test fun defaultsToEnglishThenFirstAvailableLanguage() {
        assertEquals("en-GB", CaptionTrackSelector.initialLanguage(
            listOf(track("hi", "Hindi"), track("en-GB", "English")), null))
        assertEquals("hi", CaptionTrackSelector.initialLanguage(listOf(track("hi", "Hindi")), null))
    }

    @Test fun emptyAndBlankLanguageListsHaveNoSelection() {
        assertNull(CaptionTrackSelector.initialLanguage(emptyList(), null))
        assertNull(CaptionTrackSelector.initialLanguage(listOf(track("", "Unknown")), null))
    }

    @Test fun optionsPreferManualTrackAndDeduplicateLanguageTags() {
        val options = CaptionTrackSelector.options(listOf(
            track("en", "English (auto)", true),
            track("EN", "English"),
            track("fr", "French")
        ))
        assertEquals(listOf("EN", "fr"), options.map { it.languageTag })
    }

    @Test fun generatedCaptionLabelIsExplicit() {
        assertEquals("English · auto", CaptionTrackSelector.displayLabel(track("en", "English", true)))
        assertEquals("English", CaptionTrackSelector.displayLabel(track("en", "English")))
    }
}

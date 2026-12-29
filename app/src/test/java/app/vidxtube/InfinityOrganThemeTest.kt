package app.vidxtube

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class InfinityOrganThemeTest {
    @Test
    fun vidxlyUsesAbyssalCyanPalette() {
        val scheme = InfinityOrganTheme.colors(InfinityOrgan.VIDXLY)
        assertEquals(Color(0xFF05070F), scheme.background)
        assertEquals(Color(0xFF06B6D4), scheme.primary)
    }

    @Test
    fun swarlyxUsesVoidVelvetVioletAndSolarAmberPalette() {
        val scheme = InfinityOrganTheme.colors(InfinityOrgan.SWARLYX)
        assertEquals(Color(0xFF070510), scheme.background)
        assertEquals(Color(0xFFA855F7), scheme.primary)
        assertEquals(Color(0xFFF59E0B), scheme.secondary)
    }

    @Test
    fun organPalettesRemainVisuallyDistinct() {
        val vidxly = InfinityOrganTheme.colors(InfinityOrgan.VIDXLY)
        val swarlyx = InfinityOrganTheme.colors(InfinityOrgan.SWARLYX)
        assertNotEquals(vidxly.primary, swarlyx.primary)
        assertNotEquals(vidxly.background, swarlyx.background)
        assertNotEquals(vidxly.surface, swarlyx.surface)
    }
}

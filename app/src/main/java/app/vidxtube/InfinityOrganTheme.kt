package app.vidxtube

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

internal enum class InfinityOrgan { VIDXLY, SWARLYX }

/** Independent visual token sets for the two organs; shared controls inherit the active palette. */
internal object InfinityOrganTheme {
    fun colors(organ: InfinityOrgan): ColorScheme = when (organ) {
        InfinityOrgan.VIDXLY -> darkColorScheme(
            primary = Color(0xFF06B6D4),
            onPrimary = Color(0xFF001D24),
            primaryContainer = Color(0xFF083B49),
            onPrimaryContainer = Color(0xFFB9F4FF),
            secondary = Color(0xFF7DD3FC),
            onSecondary = Color(0xFF06212B),
            background = Color(0xFF05070F),
            surface = Color(0xFF0A101B),
            surfaceVariant = Color(0xFF111D2A),
            onSurface = Color(0xFFEAFBFF),
            onSurfaceVariant = Color(0xFF9DBBC7),
            outline = Color(0xFF315568),
            outlineVariant = Color(0xFF1C3442)
        )
        InfinityOrgan.SWARLYX -> darkColorScheme(
            primary = Color(0xFFA855F7),
            onPrimary = Color(0xFF210B36),
            primaryContainer = Color(0xFF3B175B),
            onPrimaryContainer = Color(0xFFF1D9FF),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF2B1600),
            background = Color(0xFF070510),
            surface = Color(0xFF100B1C),
            surfaceVariant = Color(0xFF21152E),
            onSurface = Color(0xFFFFF7FF),
            onSurfaceVariant = Color(0xFFC3B1D1),
            outline = Color(0xFF67477D),
            outlineVariant = Color(0xFF382449)
        )
    }
}

package app.vidxtube

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.vidxtube.feature.home.SrotInfinityBrandMark
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun AboutScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF171022),
            border = BorderStroke(1.dp, Color(0xFF59432F))
        ) {
            Column(
                Modifier.background(Brush.linearGradient(
                    listOf(Color(0xFF21152D), Color(0xFF100D19), Color(0xFF21180F))
                )).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF3A2A48)) {
                        Text("A²", Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                            color = Color(0xFFFFC65A), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("A² PRESENTS", color = Color(0xFFFFC65A),
                            style = MaterialTheme.typography.labelLarge, letterSpacing = 1.8.sp)
                        Text("Independent Creative & Technology Initiative",
                            color = Color(0xFFD5C9E2), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SrotInfinityBrandMark(modifier = Modifier.size(52.dp))
                    Text("SROT × INFINITY", color = Color.White,
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                Text("A focused YouTube video experience, shaped around the way you discover, watch and continue.",
                    color = Color(0xFFE4DCEB), style = MaterialTheme.typography.bodyLarge)
                Text("Watch Without Limits. Discover Without Boundaries.",
                    color = Color(0xFFFFD48A), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                Text("THINK INDEPENDENTLY. ARCHITECT INTELLIGENTLY. BUILD BEYOND EXPECTATIONS.",
                    color = Color(0xFFFFD48A), style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 0.8.sp, lineHeight = 19.sp)
                Text("Conceived with curiosity. Engineered with purpose. Presented by A².",
                    color = Color(0xFFBDB0C9), style = MaterialTheme.typography.bodySmall)
            }
        }

        AboutSection(title = "SWARLYX") {
            Text("Your Sound. Your World. Unbound.",
                color = Color(0xFFFFD48A), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
            Text("A dedicated YouTube music experience with its own discovery, library, playlists, queue and immersive listening controls.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }

        AboutSection(title = "A² PRESENTS") {
            Text("A² Presents is an independent creative and technology initiative focused on turning original ideas into purposeful digital experiences.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("Independent Digital Architect & Creator",
                color = Color(0xFFFFC65A), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
        }

        AboutSection(title = "Privacy & data") {
            Text("Your personal library data—such as saved videos, subscriptions, playlists, queue entries and watch history—is stored in the app's local on-device database.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }

        AboutSection(title = "Technology & acknowledgements") {
            Text("Built with Android Jetpack and Jetpack Compose, Media3, Room, Kotlin and Coroutines, OkHttp, NewPipeExtractor and the youtubedl-android integration. Community-powered features acknowledge the SponsorBlock, DeArrow and Return YouTube Dislike projects.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }

        Text("Independent creation. YouTube-focused experience. A² PRESENTS.",
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AboutSection(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF120D1D),
        border = BorderStroke(1.dp, Color(0xFF33253F))
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title.uppercase(), color = Color(0xFFFFC65A),
                style = MaterialTheme.typography.labelLarge, letterSpacing = 1.25.sp)
            content()
        }
    }
}


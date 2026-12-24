package app.vidxtube

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.vidxtube.feature.home.VidxSrotBrandMark
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PROJECT_URL = "https://github.com/bladeswinger0-netizen/VidXtube-"

@Composable
internal fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) { installedVersion(context) }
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
                        Text("Independent Digital Product Initiative",
                            color = Color(0xFFD5C9E2), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    VidxSrotBrandMark(modifier = Modifier.size(52.dp))
                    Text("VidxSrot : Peak", color = Color.White,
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

        AboutSection(title = "The product") {
            Text("VidxSrot : Peak is an independently developed, YouTube-focused Android application. It brings video discovery, channel exploration, subscriptions, playlists, a personal library and continuous playback into one considered interface.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("The experience is designed to keep the video at the centre—with a flexible player, picture-in-picture, a floating mini-player, captions, playback controls and an Up Next flow that respects the list you are watching.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }

        AboutSection(title = "Built with intention") {
            AboutBullet("A focused interface for YouTube video discovery and viewing.")
            AboutBullet("Playback continuity with queue, recommendations and autoplay controls.")
            AboutBullet("Personal subscriptions, saved videos, playlists and watch history.")
            AboutBullet("Optional community-powered enhancements, including SponsorBlock, DeArrow and Return YouTube Dislike data.")
        }

        AboutSection(title = "A² PRESENTS") {
            Text("A² Presents is an independent digital product initiative focused on conceiving, designing, architecting and building original digital experiences—from applications and websites to games, software utilities and experimental technology.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("Driven by creative independence, engineering curiosity and AI-assisted development, the aim is to take ideas beyond the conceptual stage and shape them into functional, purposeful products with a distinct identity.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text("Independent Digital Product Architect & Creator",
                color = Color(0xFFFFC65A), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
        }

        AboutSection(title = "Privacy & data") {
            Text("Your personal library data—such as saved videos, subscriptions, playlists, queue entries and watch history—is stored in the app's local on-device database.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("VidxSrot makes network requests to YouTube services to search, resolve and display video content. Depending on enabled features and the current video, it may also contact community services for SponsorBlock segments, DeArrow metadata or dislike statistics. Those requests necessarily share the video identifier and ordinary connection information with the relevant service.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text("The app does not host YouTube videos. Network availability and third-party service responses can affect discovery or optional enhancements. Review the source and dependency notices for implementation details.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }

        AboutSection(title = "Technology & acknowledgements") {
            Text("Built with Android Jetpack and Jetpack Compose, Media3, Room, Kotlin and Coroutines, OkHttp, NewPipeExtractor and the youtubedl-android integration. Community-powered features acknowledge the SponsorBlock, DeArrow and Return YouTube Dislike projects.",
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("Third-party components retain their respective licences and terms. The repository includes a dependency inventory; it is an initial inventory, not a complete software bill of materials. Consult the project’s licence and notices before redistribution.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }

        AboutSection(title = "Application details") {
            AboutDetail("Application", "VidxSrot : Peak")
            AboutDetail("Version", version)
            AboutDetail("Package", "app.vidxtube")
            AboutDetail("Publisher", "A² PRESENTS")
            TextButton(onClick = { openExternal(context, PROJECT_URL) }) {
                Text("Project source & notices  ↗", color = Color(0xFFFFC65A))
            }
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

@Composable
private fun AboutBullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Text("✦", color = Color(0xFFFFC65A), style = MaterialTheme.typography.bodyMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AboutDetail(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
        Text(value, color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

private fun installedVersion(context: Context): String = runCatching {
    val info: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
    "${info.versionName ?: "Version unavailable"} · build $code"
}.getOrDefault("Version information unavailable")

private fun openExternal(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

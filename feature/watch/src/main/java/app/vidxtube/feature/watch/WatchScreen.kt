package app.vidxtube.feature.watch

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun WatchScreen(
    title: String,
    channel: String,
    onStopAndDismiss: () -> Unit,
    onQuality: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(Modifier.fillMaxWidth().aspectRatio(16f / 9f), color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("Video surface — waiting for a resolved stream")
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(channel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onQuality) { Text("Quality") }
            OutlinedButton(onClick = onStopAndDismiss) { Text("Stop & Dismiss") }
        }
        Text("Playback controls become active when the extractor returns a valid stream URL.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

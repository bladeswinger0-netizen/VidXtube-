package app.vidxtube.swarlyx.service

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun SwarlyxInfinityStudio(title: String, artist: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bpm by remember { mutableFloatStateOf(112f) }
    var energy by remember { mutableFloatStateOf(.56f) }
    var lyrics by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    // Keep discovery usable on phone-sized screens; expand the creative workspace on demand.
    var expanded by rememberSaveable { mutableStateOf(false) }
    val mood = SwarlyxMoodClassifier.classify(SwarlyxMoodFeatures(bpm, energy, .58f, .62f))
    val orbColor = when (mood) {
        SwarlyxMood.CALM -> Color(0xFF72C7B5)
        SwarlyxMood.DREAM -> Color(0xFF9C91E8)
        SwarlyxMood.FLOW -> Color(0xFF62B7E8)
        SwarlyxMood.SPARK -> Color(0xFFE8B45D)
        SwarlyxMood.INTENSE -> Color(0xFFE87878)
    }
    Column(modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .42f), RoundedCornerShape(22.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("INFINITY STUDIO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("FREE • ON-DEVICE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Open Studio") }
            }
        }
        if (!expanded) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Canvas(Modifier.size(42.dp)) {
                    val radius = size.minDimension * (.20f + energy * .15f)
                    drawCircle(orbColor.copy(alpha = .14f), radius * 1.65f)
                    drawCircle(orbColor.copy(alpha = .32f), radius * 1.25f)
                    drawCircle(orbColor, radius, style = Stroke(2.dp.toPx()))
                    drawCircle(orbColor.copy(alpha = .8f), radius * .48f)
                }
                Column(Modifier.weight(1f)) {
                    Text(mood.label.uppercase(), color = orbColor, style = MaterialTheme.typography.titleSmall)
                    Text("${bpm.toInt()} BPM • ${(energy * 100).toInt()}% energy", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.weight(1f).height(76.dp)) {
                val radius = size.minDimension * (.20f + energy * .15f)
                drawCircle(orbColor.copy(alpha = .14f), radius * 1.65f)
                drawCircle(orbColor.copy(alpha = .32f), radius * 1.25f)
                drawCircle(orbColor, radius, style = Stroke(3.dp.toPx()))
                drawCircle(orbColor.copy(alpha = .8f), radius * .48f)
            }
            Column(Modifier.weight(2f), verticalArrangement = Arrangement.Center) {
                Text(mood.label.uppercase(), color = orbColor, style = MaterialTheme.typography.titleMedium)
                Text("${bpm.toInt()} BPM • ${(energy * 100).toInt()}% energy", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Tempo")
        Slider(bpm, { bpm = it }, valueRange = 60f..190f)
        Text("Energy")
        Slider(energy, { energy = it }, valueRange = 0f..1f)
        Text("Kinetic lyric postcard", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(lyrics, { lyrics = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4, label = { Text("Paste 1–4 lyric lines") })
        Text("Use lyrics you have the right to export. Rendering is local; nothing is uploaded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(enabled = !exporting && lyrics.lineSequence().count { it.isNotBlank() } in 1..4, onClick = {
            exporting = true
            scope.launch {
                var saved: android.net.Uri? = null
                try {
                    val file = SwarlyxKineticPostcardExporter(context).export(title, artist, lyrics.lineSequence().filter { it.isNotBlank() }.take(4).toList())
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "Swarlyx-${System.currentTimeMillis()}.mp4")
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        if (Build.VERSION.SDK_INT >= 29) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Swarlyx")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                    }
                    saved = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not create the video.")
                    context.contentResolver.openOutputStream(saved!!)?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: error("Could not write the video.")
                    if (Build.VERSION.SDK_INT >= 29) context.contentResolver.update(saved!!, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                    Toast.makeText(context, "Saved to Movies/Swarlyx", Toast.LENGTH_LONG).show()
                } catch (failure: Throwable) {
                    saved?.let { context.contentResolver.delete(it, null, null) }
                    Toast.makeText(context, failure.message ?: "Export failed", Toast.LENGTH_LONG).show()
                } finally { exporting = false }
            }
        }) { Text(if (exporting) "Rendering postcard…" else "Export 6-second 60 FPS MP4") }
        }
    }
}

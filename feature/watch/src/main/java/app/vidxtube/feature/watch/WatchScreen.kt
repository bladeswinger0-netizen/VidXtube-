package app.vidxtube.feature.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Reusable creator row for the watch page. Keeps channel identity, navigation
 * and subscription action in one predictable, accessible component.
 */
@Composable
fun WatchChannelHeader(
    channel: String,
    isSubscribed: Boolean?,
    onOpenChannel: () -> Unit,
    onToggleSubscription: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(40.dp).clickable(onClick = onOpenChannel),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    channel.trim().firstOrNull()?.uppercase() ?: "Y",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f).clickable(onClick = onOpenChannel),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                channel.ifBlank { "Unknown channel" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "YouTube channel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isSubscribed != null) {
            if (isSubscribed) {
                OutlinedButton(onClick = onToggleSubscription, contentPadding = PaddingValues(horizontal = 13.dp, vertical = 5.dp), modifier = Modifier.height(36.dp)) { Text("Subscribed", style = MaterialTheme.typography.labelMedium) }
            } else {
                Button(onClick = onToggleSubscription, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp), modifier = Modifier.height(36.dp)) { Text("Subscribe", style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

/** Consistent elevated grouping for secondary watch-page information. */
@Composable
fun WatchSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

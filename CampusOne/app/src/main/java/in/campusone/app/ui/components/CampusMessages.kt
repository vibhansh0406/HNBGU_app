package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Radius

/** Scaffold anchors messages above navigation. Material provides accessible timeout handling. */
@Composable
internal fun CampusMessages(host: SnackbarHostState) {
    val scheme = MaterialTheme.colorScheme
    SnackbarHost(host, modifier = Modifier.widthIn(max = 520.dp)
        .padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm)) { message ->
        Snackbar(shape = C1Radius.md, containerColor = scheme.inverseSurface,
            contentColor = scheme.inverseOnSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            dismissAction = {
                IconButton(onClick = message::dismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, stringResource(R.string.river_dismiss), Modifier.size(20.dp))
                }
            }) {
            Text(message.visuals.message, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 5 else 3,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

package `in`.campusone.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.data.config.ApkUpdatePhase
import `in`.campusone.app.data.config.ApkUpdateState
import `in`.campusone.app.data.config.DismissedUpdate
import `in`.campusone.app.data.config.UpdateKind
import `in`.campusone.app.data.config.UpdatePolicy
import `in`.campusone.app.data.config.UpdateStatus
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.LocalWindowSize
import `in`.campusone.app.ui.theme.c1ScreenBackground

/** English / Hindi without touching the resource files (keeps this patch merge-safe). */
@Composable
private fun tr(en: String, hi: String): String =
    if (LocalConfiguration.current.locales[0].language == "hi") hi else en

/**
 * Wraps the whole app. A REQUIRED update blocks everything (even sign-in); an
 * OPTIONAL one shows a dismissible dialog on top of the normal UI.
 */
@Composable
fun AppGate(
    status: UpdateStatus,
    currentVersionName: String,
    dismissed: DismissedUpdate,
    downloadState: ApkUpdateState,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInBrowser: () -> Unit = {},
    onDismissUpdate: (Int) -> Unit,
    onRetry: () -> Unit,
    content: @Composable () -> Unit
) {
    if (status.kind == UpdateKind.REQUIRED) {
        UpdateRequiredScreen(
            status = status,
            currentVersionName = currentVersionName,
            downloadState = downloadState,
            onUpdate = { updateAction(downloadState, onStartUpdate, onInstallUpdate) },
            onRetry = onRetry,
            onOpenInBrowser = onOpenInBrowser
        )
        return
    }
    content()
    if (UpdatePolicy.shouldPromptOptional(status, dismissed.code, dismissed.at, System.currentTimeMillis())) {
        OptionalUpdateDialog(
            status = status,
            downloadState = downloadState,
            onUpdate = { updateAction(downloadState, onStartUpdate, onInstallUpdate) },
            onLater = {
                if (downloadState.phase == ApkUpdatePhase.DOWNLOADING) onCancelDownload()
                onDismissUpdate(status.versionCode)
            },
            onOpenInBrowser = onOpenInBrowser
        )
    }
}

@Composable
private fun FullScreenMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    secondaryLabel: String?,
    onSecondary: () -> Unit,
    primaryLoading: Boolean = false,
    supportingContent: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .c1ScreenBackground()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .padding(horizontal = C1Spacing.pagePadding(LocalWindowSize.current))
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(C1Spacing.xl))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            if (message.isNotBlank()) {
                Spacer(Modifier.height(C1Spacing.md))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (supportingContent != null) {
                Spacer(Modifier.height(C1Spacing.lg))
                supportingContent()
            }
            if (primaryLabel != null) {
                Spacer(Modifier.height(C1Spacing.xxl))
                C1Button(
                    text = primaryLabel,
                    onClick = onPrimary,
                    loading = primaryLoading,
                    fullWidth = true
                )
            }
            if (secondaryLabel != null) {
                Spacer(Modifier.height(C1Spacing.sm))
                TextButton(onClick = onSecondary) { Text(secondaryLabel) }
            }
        }
    }
}

@Composable
fun UpdateRequiredScreen(
    status: UpdateStatus,
    currentVersionName: String,
    downloadState: ApkUpdateState,
    onUpdate: () -> Unit,
    onRetry: () -> Unit,
    onOpenInBrowser: () -> Unit = {}
) {
    val versionLine = if (status.versionName.isNotBlank()) {
        tr(
            "Version ${status.versionName} is available. You are on $currentVersionName.",
            "वर्शन ${status.versionName} उपलब्ध है। आप $currentVersionName पर हैं।"
        )
    } else ""
    val notes = status.notes.trim()
    FullScreenMessage(
        icon = Icons.Filled.Info,
        title = tr("Update required", "अपडेट ज़रूरी है"),
        message = listOf(
            tr(
                "This version of CampusOne is no longer supported. Please install the latest version to continue.",
                "CampusOne का यह वर्शन अब सपोर्टेड नहीं है। जारी रखने के लिए नया वर्शन इंस्टॉल करें।"
            ),
            versionLine,
            notes
        ).filter { it.isNotBlank() }.joinToString("\n\n"),
        primaryLabel = updateButtonLabel(downloadState),
        onPrimary = onUpdate,
        secondaryLabel = tr("I already updated, retry", "अपडेट कर लिया, फिर कोशिश करें"),
        onSecondary = onRetry,
        primaryLoading = downloadState.phase == ApkUpdatePhase.DOWNLOADING ||
            downloadState.phase == ApkUpdatePhase.INSTALLING,
        supportingContent = { UpdateProgressContent(downloadState, onOpenInBrowser) }
    )
}

@Composable
fun OptionalUpdateDialog(
    status: UpdateStatus,
    downloadState: ApkUpdateState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onOpenInBrowser: () -> Unit = {}
) {
    AlertDialog(
        // Outside taps/back must not cancel a download or suppress the prompt for days.
        onDismissRequest = {},
        title = { Text(tr("Update available", "नया अपडेट उपलब्ध")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (status.versionName.isNotBlank()) {
                    Text(
                        text = tr("Version ${status.versionName}", "वर्शन ${status.versionName}"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(C1Spacing.sm))
                }
                Text(
                    text = status.notes.trim().ifBlank {
                        tr("Bug fixes and improvements.", "बग फिक्स और सुधार।")
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                UpdateProgressContent(downloadState, onOpenInBrowser)
            }
        },
        confirmButton = {
            val busy = downloadState.phase == ApkUpdatePhase.DOWNLOADING ||
                downloadState.phase == ApkUpdatePhase.INSTALLING
            C1Button(
                text = updateButtonLabel(downloadState),
                onClick = onUpdate,
                enabled = !busy,
                loading = busy
            )
        },
        dismissButton = { TextButton(onClick = onLater) { Text(if (downloadState.phase == ApkUpdatePhase.DOWNLOADING) tr("Cancel download", "डाउनलोड रद्द करें") else tr("Later", "बाद में")) } }
    )
}


private fun updateAction(
    state: ApkUpdateState,
    onStart: () -> Unit,
    onInstall: () -> Unit
) {
    when (state.phase) {
        ApkUpdatePhase.READY, ApkUpdatePhase.NEEDS_PERMISSION -> onInstall()
        ApkUpdatePhase.IDLE, ApkUpdatePhase.ERROR -> onStart()
        ApkUpdatePhase.DOWNLOADING, ApkUpdatePhase.INSTALLING -> Unit
    }
}

@Composable
private fun updateButtonLabel(state: ApkUpdateState): String = when (state.phase) {
    ApkUpdatePhase.IDLE -> tr("Download update", "अपडेट डाउनलोड करें")
    ApkUpdatePhase.DOWNLOADING -> tr("Downloading…", "डाउनलोड हो रहा है…")
    ApkUpdatePhase.READY -> tr("Install update", "अपडेट इंस्टॉल करें")
    ApkUpdatePhase.NEEDS_PERMISSION -> tr("Continue installation", "इंस्टॉलेशन जारी रखें")
    ApkUpdatePhase.INSTALLING -> tr("Opening installer…", "इंस्टॉलर खुल रहा है…")
    ApkUpdatePhase.ERROR -> tr("Retry download", "फिर से डाउनलोड करें")
}

@Composable
private fun UpdateProgressContent(state: ApkUpdateState, onOpenInBrowser: () -> Unit = {}) {
    when (state.phase) {
        ApkUpdatePhase.IDLE -> Unit
        ApkUpdatePhase.DOWNLOADING -> {
            Spacer(Modifier.height(C1Spacing.md))
            val progress = state.progress
            if (progress != null) {
                LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                Text(
                    "${(progress * 100).toInt()}%  •  " +
                        "${state.downloadedBytes / (1024 * 1024)} / ${state.totalBytes / (1024 * 1024)} MB",
                    style = MaterialTheme.typography.labelMedium
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(tr("Preparing download…", "डाउनलोड तैयार हो रहा है…"), style = MaterialTheme.typography.labelMedium)
            }
        }
        ApkUpdatePhase.READY, ApkUpdatePhase.NEEDS_PERMISSION, ApkUpdatePhase.INSTALLING, ApkUpdatePhase.ERROR -> {
            Spacer(Modifier.height(C1Spacing.md))
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.phase == ApkUpdatePhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.phase == ApkUpdatePhase.ERROR) {
                TextButton(onClick = onOpenInBrowser) {
                    Text(tr("Open download page instead", "इसके बजाय डाउनलोड पेज खोलें"))
                }
            }
        }
    }
}

@Composable
fun MaintenanceScreen(message: String, onRetry: () -> Unit) {
    FullScreenMessage(
        icon = Icons.Filled.Build,
        title = tr("Under maintenance", "मेंटेनेंस जारी है"),
        message = message.ifBlank {
            tr(
                "CampusOne is being updated. Please try again in a little while.",
                "CampusOne पर काम चल रहा है। थोड़ी देर बाद फिर कोशिश करें।"
            )
        },
        primaryLabel = tr("Try again", "फिर कोशिश करें"),
        onPrimary = onRetry,
        secondaryLabel = null,
        onSecondary = {}
    )
}

@Composable
fun FeatureUnavailableScreen(featureName: String) {
    FullScreenMessage(
        icon = Icons.Filled.Info,
        title = tr("$featureName is paused", "$featureName अभी बंद है"),
        message = tr(
            "This section is temporarily unavailable. It will be back soon.",
            "यह सेक्शन कुछ समय के लिए बंद है। जल्द ही वापस आएगा।"
        ),
        primaryLabel = null,
        onPrimary = {},
        secondaryLabel = null,
        onSecondary = {}
    )
}

@Composable
fun AnnouncementBanner(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(C1Spacing.sm))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

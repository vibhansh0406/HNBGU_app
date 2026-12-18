package `in`.campusone.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Tone

@Composable
internal fun SavedContentBanner(onRetry: () -> Unit) {
    C1Banner(
        text = stringResource(R.string.sync_saved_content),
        tone = C1Tone.WARNING,
        actionLabel = stringResource(R.string.action_retry),
        onAction = onRetry
    )
}

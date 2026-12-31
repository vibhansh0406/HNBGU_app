package `in`.campusone.app.ui.screens.admin

import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.windowSize

// More owns the single title, back target and system bars. Keep the last item clear of the FAB.
@Composable
internal fun StaffList(
    insets: PaddingValues,
    count: Int,
    loading: Boolean,
    content: LazyListScope.() -> Unit
) {
    val margin = C1Spacing.pagePadding(windowSize)
    Box(Modifier.fillMaxSize().c1ScreenBackground().padding(insets), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 784.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = margin, end = margin, top = C1Spacing.sm, bottom = 96.dp)
        ) {
            item {
                when {
                    loading && count == 0 -> C1SkeletonRows(rows = 3)
                    count == 0 -> Text(stringResource(R.string.staff_empty), Modifier.padding(vertical = C1Spacing.xl),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Row(Modifier.fillMaxWidth().padding(vertical = C1Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        Text(stringResource(R.string.staff_loaded, count), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            content()
        }
    }
}

/** Club and event approval has no reverse operation. Moderator permissions do. */
@Composable
internal fun PublicationApproval(approved: Boolean, approve: () -> Unit) {
    if (approved) {
        Text(stringResource(R.string.staff_publication_approved),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    } else {
        TextButton(onClick = approve, modifier = Modifier.heightIn(min = C1Height.touch)) {
            Text(stringResource(R.string.staff_approve))
        }
    }
}

@Composable
internal fun StaffApproval(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val label = stringResource(R.string.staff_approved)
    Checkbox(checked, onCheckedChange, Modifier.toggleSquash(checked).semantics { contentDescription = label })
}

@Composable
internal fun StaffRecord(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val action = if (onClick == null) Modifier else Modifier
        .heightIn(min = C1Height.touch)
        .c1FocusRing(C1Radius.control)
        .clickable(role = Role.Button, onClick = onClick)
    Column(modifier.fillMaxWidth().then(action)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        content()
    }
}

@Composable
internal fun StaffCount(label: String, value: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = C1Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
internal fun StaffPair(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 608.dp && LocalDensity.current.fontScale <= 1.3f) {
            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xl)) {
                Column(Modifier.weight(1f)) { first() }
                Column(Modifier.weight(1f)) { second() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                first()
                second()
            }
        }
    }
}

@Composable
internal fun StaffCreateAction(label: String, onClick: () -> Unit) {
    val compact = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.3f
    ExtendedFloatingActionButton(
        onClick = onClick,
        expanded = !compact,
        shape = C1Radius.lg,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        icon = { Icon(Icons.Default.Add, if (compact) label else null) },
        text = { Text(label) }
    )
}

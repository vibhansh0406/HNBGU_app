package `in`.campusone.app.ui.screens.admin

import androidx.compose.runtime.saveable.rememberSaveable
import `in`.campusone.app.ui.screens.PageSwitch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.C1Radius
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.remote.OwnerOverview
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InsertChart
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubRowItem
import kotlinx.coroutines.flow.StateFlow

/** Sections of the Super Admin panel. */
enum class SuperAdminSection(val route: String) {
    OVERVIEW("OVERVIEW"),
    USERS("USERS"),
    ROLES("ROLES"),
    CONTENT("CONTENT"),
    MODERATION("MODERATION"),
    SETTINGS("SETTINGS"),
    AUDIT("AUDIT"),
    ANALYTICS("ANALYTICS"),
    ACADEMIC("ACADEMIC"),
    MONITOR("MONITOR"),
    SECURITY("SECURITY"),
    PUSH_TEST("PUSH_TEST"),
    NOTICES("NOTICES"),
    MODERATORS("MODERATORS"),
    OPERATIONS("OPERATIONS")
}

internal val AdminUiState.ownerAccess: Boolean
    get() = identityLoaded && identity.isOwner && !identity.isSuspended && !sessionExpired

@Composable
internal fun OwnerAccessState(state: AdminUiState, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(C1Spacing.lg)) {
        if (!state.identityLoaded) C1SkeletonRows(rows = 2)
        else {
            Text(stringResource(R.string.owner_owner_only))
            TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        }
    }
}

@Composable
internal fun OverviewStatus(state: AdminUiState, retry: () -> Unit) {
    val data = state.overview
    if (data == null && state.overviewFailed) {
        C1ErrorState(title = stringResource(R.string.owner_no_totals),
            message = stringResource(R.string.owner_retry),
            retryLabel = stringResource(R.string.home_retry), onRetry = retry)
    } else if (data == null) {
        C1SkeletonRows(rows = 2)
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val timestamp = Instant.ofEpochMilli(data.atMillis).atZone(ZoneId.of("Asia/Kolkata"))
                .format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.owner_updated, timestamp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.overviewFailed) Text(stringResource(R.string.owner_stale),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            IconButton(onClick = retry, enabled = !state.overviewLoading) {
                if (state.overviewLoading) CircularProgressIndicator(Modifier.size(20.dp))
                else Icon(Icons.Default.Refresh, stringResource(R.string.owner_refresh))
            }
        }
    }
}

@Composable
fun SuperAdminPanelScreen(
    uiState: StateFlow<AdminUiState>,
    viewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenSection: (SuperAdminSection) -> Unit
) {
    val state by uiState.collectAsStateWithLifecycle()
    if (!state.ownerAccess) {
        OwnerAccessState(state, onBack)
        return
    }
    LaunchedEffect(Unit) { viewModel.refreshOwnerOverview() }
    val data = state.overview
    val padding = C1Spacing.pagePadding(windowSize)
    var page by rememberSaveable { mutableIntStateOf(0) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        PageSwitch(listOf(stringResource(R.string.river_review), stringResource(R.string.river_people),
            stringResource(R.string.river_system)), page, Modifier.widthIn(max = 1040.dp).padding(horizontal = padding)) {
            list.requestScrollToItem(0)
            page = it
        }
        LazyColumn(state = list, modifier = Modifier.widthIn(max = 1040.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = padding, vertical = C1Spacing.md),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
            item("status") { OverviewStatus(state, viewModel::refreshOwnerOverview) }
            if (page == 0) {
                if (data != null) item("queue-summary") {
                    val pending = data.pendingRoles + data.pendingReports + data.pendingReviews
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                        Text(pending.toString(), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.primary)
                        Text(stringResource(if (pending > 0) R.string.river_in_review else R.string.owner_queue_clear),
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                }
                item("queues") {
                    StaffPair(first = {
                        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            C1SectionHeader(stringResource(R.string.owner_review))
                            Column(Modifier.fillMaxWidth()) {
                                QueueRow(R.string.owner_reviews, Icons.AutoMirrored.Filled.FactCheck, data?.pendingReviews,
                                    data?.let { stringResource(R.string.owner_review_detail, it.unassigned, it.submitted) }) {
                                    onOpenSection(SuperAdminSection.MONITOR)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                QueueRow(R.string.owner_roles, Icons.Default.Shield, data?.pendingRoles) {
                                    onOpenSection(SuperAdminSection.ROLES)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                QueueRow(R.string.owner_reports, Icons.Default.Description, data?.pendingReports) {
                                    onOpenSection(SuperAdminSection.MODERATION)
                                }
                            }
                        }
                    }, second = {
                        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            C1SectionHeader(stringResource(R.string.owner_actions))
                            HubGroupCard(listOf(
                                HubRowItem(stringResource(R.string.owner_notices), icon = Icons.Default.Campaign,
                                    tint = MaterialTheme.colorScheme.primary) { onOpenSection(SuperAdminSection.NOTICES) },
                                HubRowItem(stringResource(R.string.owner_terminus), icon = Icons.Default.History,
                                    subtitle = data?.let { if (it.runs == 0) stringResource(R.string.owner_no_runs)
                                        else stringResource(R.string.owner_monitor_detail, it.runs, it.runIssues) }) {
                                    onOpenSection(SuperAdminSection.MONITOR)
                                },
                                HubRowItem(stringResource(R.string.owner_manage), icon = Icons.Default.School) {
                                    onOpenSection(SuperAdminSection.OPERATIONS)
                                },
                                HubRowItem(stringResource(R.string.owner_content), icon = Icons.Default.Description) {
                                    onOpenSection(SuperAdminSection.CONTENT)
                                }
                            ))
                        }
                    })
                }
            } else if (page == 1) {
                if (data != null) item("overview") {
                    C1SurfaceCard(onClick = { onOpenSection(SuperAdminSection.ANALYTICS) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.owner_analytics), Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        StaffCount(stringResource(R.string.owner_profiles), data.profiles)
                        StaffCount(stringResource(R.string.owner_onboarded), data.onboarded)
                        StaffCount(stringResource(R.string.owner_suspended), data.suspended)
                    }
                }
                item("access") {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1SectionHeader(stringResource(R.string.owner_people))
                        HubGroupCard(listOf(
                            HubRowItem(stringResource(R.string.admin_manage_users), icon = Icons.Default.People) {
                                onOpenSection(SuperAdminSection.USERS)
                            },
                            HubRowItem(stringResource(R.string.admin_manage_moderators), icon = Icons.Default.Group) {
                                onOpenSection(SuperAdminSection.MODERATORS)
                            }
                        ))
                    }
                }
                if (data == null) item("analytics") {
                    HubGroupCard(listOf(HubRowItem(stringResource(R.string.owner_analytics), icon = Icons.Default.InsertChart) {
                        onOpenSection(SuperAdminSection.ANALYTICS)
                    }))
                }
            } else {
                item("platform") {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1SectionHeader(stringResource(R.string.owner_system))
                        HubGroupCard(listOfNotNull(
                            HubRowItem(stringResource(R.string.owner_security_inbox), icon = Icons.Default.Shield) {
                                onOpenSection(SuperAdminSection.SECURITY)
                            },
                            HubRowItem(stringResource(R.string.push_test_menu_title), icon = Icons.Default.Campaign,
                                subtitle = stringResource(R.string.push_test_menu_subtitle)) {
                                onOpenSection(SuperAdminSection.PUSH_TEST)
                            },
                            HubRowItem(stringResource(R.string.owner_logs), icon = Icons.Default.History) {
                                onOpenSection(SuperAdminSection.AUDIT)
                            },
                            HubRowItem(stringResource(R.string.owner_academic), icon = Icons.Default.School) {
                                onOpenSection(SuperAdminSection.ACADEMIC)
                            },
                            HubRowItem(stringResource(R.string.owner_settings), icon = Icons.Default.Tune) {
                                onOpenSection(SuperAdminSection.SETTINGS)
                            }
                        ))
                    }
                }
                item("monitor-controls") { OwnerDeliveryControls(viewModel) }
            }
        }
    }
}

@Composable
private fun QueueRow(label: Int, icon: ImageVector, count: Int?, detail: String? = null, open: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (count != null && count > 0) scheme.primary else scheme.onSurfaceVariant
    val large = LocalDensity.current.fontScale > 1.3f
    val pending = count?.let { stringResource(R.string.owner_queue_count, it) }
    Row(
        Modifier.fillMaxWidth().c1FocusRing(C1Radius.control).clickable(role = Role.Button, onClick = open)
            .heightIn(min = 64.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        if (!large) Icon(icon, null, tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (large && pending != null) Text(pending, style = MaterialTheme.typography.labelLarge, color = tint)
        }
        if (!large && pending != null) {
            Text(count.toString(), modifier = Modifier.clearAndSetSemantics { contentDescription = pending },
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), color = tint)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
    }
}

package `in`.campusone.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.ui.components.C1StatTile
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1ErrorState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MoreSubScreen {
    HUB,
    CAMPUS_COMMUNITY,
    COMMUNITY,
    NOTIFICATIONS,
    PROFILE,
    SETTINGS,
    NOTES_PYQ,
    ASSIGNMENTS,
    EXAMS_SYLLABUS,
    EVENTS_CLUBS,
    LOST_FOUND,
    DIRECTORY,
    PRIVACY_POLICY,
    ADMIN_PANEL,
    ADMIN_MODERATORS,
    ADMIN_SUBJECTS,
    ADMIN_TIMETABLE,
    ADMIN_NOTICES,
    ADMIN_ASSIGNMENTS,
    ADMIN_EXAMS,
    ADMIN_CLUBS,
    ADMIN_EVENTS,
    ADMIN_LOST_FOUND,
    ADMIN_DIRECTORY,
    ADMIN_MODERATION,
    SUPER_ADMIN,
    SUPER_ADMIN_USERS,
    SUPER_ADMIN_ROLES,
    SUPER_ADMIN_CONTENT,
    SUPER_ADMIN_MODERATION,
    SUPER_ADMIN_SETTINGS,
    SUPER_ADMIN_AUDIT,
    SUPER_ADMIN_ANALYTICS,
    SUPER_ADMIN_ACADEMIC
}

internal val requestableRoles = listOf(UserRole.CR)

internal val screenParent: Map<MoreSubScreen, MoreSubScreen> = mapOf(
    MoreSubScreen.ADMIN_MODERATORS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_SUBJECTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_TIMETABLE to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_NOTICES to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_ASSIGNMENTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_EXAMS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_CLUBS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_EVENTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_LOST_FOUND to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_DIRECTORY to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_MODERATION to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.SUPER_ADMIN_USERS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ROLES to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_CONTENT to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_MODERATION to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_SETTINGS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_AUDIT to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ANALYTICS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ACADEMIC to MoreSubScreen.SUPER_ADMIN
)



// =========================================================================
// PHASE 2.2 — ASSIGNMENTS & DEADLINES
// =========================================================================
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AssignmentsScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    focusAssignmentId: String? = null,
    onFocusConsumed: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var groupBySubject by rememberSaveable { mutableStateOf(false) }
    var assignmentQuery by rememberSaveable { mutableStateOf("") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val endOfToday = now + 24 * 3_600_000L
    val isCrOrModerator = uiState.profile.role == UserRole.CR || uiState.profile.role == UserRole.MODERATOR

    LaunchedEffect(focusAssignmentId, uiState.assignments) {
        val target = focusAssignmentId?.let { id -> uiState.assignments.firstOrNull { it.id == id } }
        if (target != null) {
            selectedTab = when {
                target.isCompleted -> 3
                target.dueDateEpochMillis < now -> 2
                target.dueDateEpochMillis <= endOfToday -> 0
                else -> 1
            }
            groupBySubject = false
            onFocusConsumed()
        }
    }

    val sharedNotAdded = uiState.assignments.filter { it.isSharedByCrOrTeacher && !it.isAddedToPersonalList }
    val personalTasks = uiState.assignments.filter { it.isAddedToPersonalList }
    val pendingCount = personalTasks.count { !it.isCompleted }
    val overdueCount = personalTasks.count { !it.isCompleted && it.dueDateEpochMillis < now }
    val completedCount = personalTasks.count { it.isCompleted }

    val filteredTasks = (when (selectedTab) {
        0 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis in now..endOfToday }
        1 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis > endOfToday }
        2 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis < now }
        else -> personalTasks.filter { it.isCompleted }
    }).filter { task ->
        assignmentQuery.isBlank() || task.title.contains(assignmentQuery, ignoreCase = true) || task.subjectTag.contains(assignmentQuery, ignoreCase = true)
    }
    val nextDeadline = personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis >= now }.minByOrNull { it.dueDateEpochMillis }
    val completionRate = if (personalTasks.isEmpty()) "—" else "${(completedCount * 100) / personalTasks.size}%"

    val listState = rememberLazyListState()
    var refreshTrigger by remember { mutableIntStateOf(0) }

    val contentState = when {
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        uiState.assignments.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }

    C1StateHost(
        state = contentState,
        modifier = Modifier.fillMaxSize(),
        loading = {
            Column(
                modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                C1SkeletonRows(rows = 6)
            }
        },
        empty = {
            AssignmentsEmptyState()
        },
        error = {
            Column(
                modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                C1ErrorState(
                    title = stringResource(R.string.assignments_error_title),
                    message = stringResource(R.string.assignments_error_hint),
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = {
                        refreshTrigger = (refreshTrigger + 1) % 1000
                    }
                )
            }
        },
        content = {
            Scaffold(
                floatingActionButton = {
                    C1Fab(
                        onClick = { showAddDialog = true },
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_assignment),
                        visible = listState.rememberIsScrollingUp()
                    )
                }
            ) { pad ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        
                        .padding(pad)
                ) {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.tab_today)) })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.tab_upcoming)) })
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(stringResource(R.string.tab_overdue)) })
                        Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text(stringResource(R.string.tab_completed)) })
                    }

                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            refreshTrigger = (refreshTrigger + 1) % 1000
                        }
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(C1Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                        ) {
                item {
                    C1TextField(
                        value = assignmentQuery,
                        onValueChange = { assignmentQuery = it },
                        label = "Search tasks, subjects or topics...",
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1StatTile(
                            label = stringResource(R.string.assignment_pending),
                            value = pendingCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        C1StatTile(
                            label = stringResource(R.string.tab_overdue),
                            value = overdueCount.toString(),
                            modifier = Modifier.weight(1f),
                            valueColor = MaterialTheme.colorScheme.error
                        )
                        C1StatTile(
                            label = "Completion",
                            value = completionRate,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (selectedTab != 3 && nextDeadline != null) {
                    item {
                        FlagshipCard(containerColor = MaterialTheme.colorScheme.tertiaryContainer) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Next deadline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
                                    Text(nextDeadline.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
                                    Text(nextDeadline.subjectTag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                                FlagshipPill("Upcoming", background = MaterialTheme.colorScheme.surface, foreground = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = groupBySubject,
                            onClick = { groupBySubject = !groupBySubject },
                            label = { Text(stringResource(R.string.group_by_subject)) }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.assignment_reminders_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                }

                if (sharedNotAdded.isNotEmpty()) {
                    item {
                        SharedAssignmentsCard(
                            shared = sharedNotAdded,
                            onAdd = { id -> viewModel.addSharedAssignmentToMyList(id) }
                        )
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item { AssignmentsEmptyState() }
                } else if (groupBySubject) {
                    filteredTasks.groupBy { it.subjectTag }.forEach { (subjectHeader, tasksInSubject) ->
                        item {
                            C1SectionHeader(title = subjectHeader)
                        }
                        items(tasksInSubject, key = { it.id }) { task ->
                            AssignmentItemCard(
                                task = task,
                                now = now,
                                onToggleComplete = { viewModel.toggleAssignment(task.id, it) },
                                onDelete = { viewModel.deleteAssignment(task.id) }
                            )
                        }
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        AssignmentItemCard(
                            task = task,
                            now = now,
                            onToggleComplete = { viewModel.toggleAssignment(task.id, it) },
                            onDelete = { viewModel.deleteAssignment(task.id) }
                        )
                    }
                }
            }
        }

        }
    }
    }
    )

    if (showAddDialog) {
        AddAssignmentDialog(
            isCrOrModerator = isCrOrModerator,
            onDismiss = { showAddDialog = false },
            onSave = { subjectId, subjectTag, title, description, priority, dueOffsetDays, dueDateFormatted, remind1Day, remind2Hours, postToSection ->
                viewModel.saveAssignment(
                    subjectId = subjectId,
                    subjectTag = subjectTag,
                    title = title,
                    description = description,
                    priority = priority,
                    dueOffsetDays = dueOffsetDays,
                    dueDateFormatted = dueDateFormatted,
                    remind1Day = remind1Day,
                    remind2Hours = remind2Hours,
                    postToSection = postToSection
                )
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AssignmentsEmptyState() {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        C1EmptyState(
            icon = Icons.Default.Assignment,
            title = stringResource(R.string.assignments_empty_title),
            message = stringResource(R.string.assignments_empty_hint)
        )
    }
}

@Composable
private fun SharedAssignmentsCard(
    shared: List<AssignmentEntity>,
    onAdd: (String) -> Unit
) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(modifier = Modifier.padding(C1Spacing.lg)) {
            Text(
                text = stringResource(R.string.shared_by_section),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            shared.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = C1Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${task.subjectTag} • ${task.dueDateFormatted} • ${task.authorName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    C1Button(
                        text = stringResource(R.string.add_to_my_list),
                        onClick = { onAdd(task.id) },
                        intent = C1ButtonIntent.PRIMARY
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentItemCard(
    task: AssignmentEntity,
    now: Long,
    onToggleComplete: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val overdue = !task.isCompleted && task.dueDateEpochMillis < now
    val dueSoon = !task.isCompleted && !overdue && task.dueDateEpochMillis - now <= 86_400_000L

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.isCompleted,
                onCheckedChange = onToggleComplete
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.subjectTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    color = if (task.isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    if (task.isCompleted) {
                        C1StatusChip(
                            text = stringResource(R.string.tab_completed),
                            tone = C1Tone.SUCCESS
                        )
                    } else {
                        if (overdue) {
                            C1StatusChip(
                                text = stringResource(R.string.tab_overdue),
                                tone = C1Tone.DANGER
                            )
                        } else if (task.priority == "HIGH") {
                            C1StatusChip(
                                text = stringResource(R.string.assignment_urgent),
                                tone = C1Tone.DANGER
                            )
                        } else {
                            C1StatusChip(
                                text = stringResource(priorityLabelRes(task.priority)),
                                tone = priorityTone(task.priority)
                            )
                        }
                        if (dueSoon) {
                            C1StatusChip(
                                text = stringResource(R.string.assignment_due),
                                tone = C1Tone.WARNING
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                Text(
                    text = stringResource(R.string.assignment_due_date) + ": " + task.dueDateFormatted,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            C1IconButton(onClick = onDelete, contentDescription = stringResource(R.string.delete_assignment)) {
                Icon(Icons.Default.Delete, contentDescription = null)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAssignmentDialog(
    isCrOrModerator: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        subjectId: String,
        subjectTag: String,
        title: String,
        description: String,
        priority: String,
        dueOffsetDays: Int,
        dueDateFormatted: String,
        remind1Day: Boolean,
        remind2Hours: Boolean,
        postToSection: Boolean
    ) -> Unit
) {
    var subjectTag by rememberSaveable { mutableStateOf("OS • CS302") }
    var title by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableStateOf("HIGH") }
    var dueOffsetDays by rememberSaveable { mutableIntStateOf(2) }
    var remind1Day by rememberSaveable { mutableStateOf(true) }
    var remind2Hours by rememberSaveable { mutableStateOf(true) }
    var postToWholeSection by rememberSaveable { mutableStateOf(false) }

    val dueMillis = remember(dueOffsetDays) { System.currentTimeMillis() + dueOffsetDays * 86_400_000L }
    val dueFormatted = remember(dueMillis) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(dueMillis))
    }

    C1Dialog(
        title = stringResource(R.string.add_assignment),
        onDismiss = onDismiss,
        confirmLabel = if (postToWholeSection) "Publish to section" else "Save assignment",
        onConfirm = {
            onSave(
                subjectTag.substringAfterLast("•").trim(),
                subjectTag,
                title,
                desc,
                priority,
                dueOffsetDays,
                dueFormatted,
                remind1Day,
                remind2Hours,
                postToWholeSection
            )
        },
        confirmEnabled = title.isNotBlank() && subjectTag.isNotBlank(),
        dismissLabel = stringResource(R.string.action_cancel),
        dismissOnClickOutside = false,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                C1TextField(
                    value = subjectTag,
                    onValueChange = { subjectTag = it },
                    label = stringResource(R.string.assignment_subject_tag)
                )
                C1TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.assignment_title)
                )
                C1TextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = stringResource(R.string.assignment_notes),
                    singleLine = false
                )
                Text(
                    text = stringResource(R.string.assignment_due_date),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf(0, 1, 2, 7).forEach { offset ->
                        FilterChip(
                            selected = dueOffsetDays == offset,
                            onClick = { dueOffsetDays = offset },
                            label = {
                                Text(
                                    when (offset) {
                                        0 -> stringResource(R.string.tab_today)
                                        1 -> stringResource(R.string.assignment_tomorrow)
                                        7 -> stringResource(R.string.assignment_next_week)
                                        else -> stringResource(R.string.assignment_due_in_days, offset)
                                    }
                                )
                            }
                        )
                    }
                }
                Text(
                    text = dueFormatted,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf("HIGH", "MEDIUM", "LOW").forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(stringResource(priorityLabelRes(p))) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remind1Day, onCheckedChange = { remind1Day = it })
                    Spacer(modifier = Modifier.width(C1Spacing.xs))
                    Text(stringResource(R.string.assignment_remind_1d))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remind2Hours, onCheckedChange = { remind2Hours = it })
                    Spacer(modifier = Modifier.width(C1Spacing.xs))
                    Text(stringResource(R.string.assignment_remind_2h))
                }
                if (isCrOrModerator) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = postToWholeSection, onCheckedChange = { postToWholeSection = it })
                        Spacer(modifier = Modifier.width(C1Spacing.xs))
                        Text(stringResource(R.string.assignment_share))
                    }
                }
            }
        }
    )
}

private fun priorityLabelRes(priority: String): Int = when (priority) {
    "HIGH" -> R.string.priority_high
    "LOW" -> R.string.priority_low
    else -> R.string.priority_medium
}

private fun priorityTone(priority: String): C1Tone = when (priority) {
    "HIGH" -> C1Tone.DANGER
    "LOW" -> C1Tone.NEUTRAL
    else -> C1Tone.WARNING
}

// =========================================================================
// PHASE 2.3 — EXAM CALENDAR & SYLLABUS TRACKER
// =========================================================================
@Composable
fun ExamsAndSyllabusScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    var showAddExamDialog by rememberSaveable { mutableStateOf(false) }
    var showAddTopicDialog by rememberSaveable { mutableStateOf(false) }
    var selectedExamTab by rememberSaveable { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()
    val totalTopics = uiState.syllabusTopics.size
    val completedTopics = uiState.syllabusTopics.count { it.isCompleted }
    val overallProgress = if (totalTopics > 0) completedTopics.toFloat() / totalTopics.toFloat() else 0f

    val listState = rememberLazyListState()

    Scaffold(
        floatingActionButton = {
            C1Fab(
                onClick = {
                    if (selectedExamTab == 0) showAddExamDialog = true else showAddTopicDialog = true
                },
                icon = Icons.Default.Add,
                contentDescription = if (selectedExamTab == 0) stringResource(R.string.publish_exam) else stringResource(R.string.publish_syllabus_topic),
                visible = listState.rememberIsScrollingUp()
            )
        }
    ) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = selectedExamTab) {
                Tab(selected = selectedExamTab == 0, onClick = { selectedExamTab = 0 }, text = { Text("Exams & Notices") })
                Tab(selected = selectedExamTab == 1, onClick = { selectedExamTab = 1 }, text = { Text("Syllabus & BOS") })
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                if (selectedExamTab == 0) {
                    item {
                        FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                                Icon(Icons.Default.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Official examination schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("${uiState.exams.size} published exam records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }
                    item { FlagshipSectionTitle("Exam schedule & notices", "Dates and venues published for your programme") }
                    if (uiState.exams.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.EventNote,
                                title = "No exam schedule published",
                                message = "Official examination dates will appear here when your department publishes them.",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        items(uiState.exams, key = { it.id }) { exam ->
                            val daysLeft = (exam.examDateEpochMillis - now) / 86_400_000L
                            FlagshipCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                        Text(exam.subjectCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                                        Text(exam.examTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(exam.subjectName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${exam.examDateFormatted} · ${exam.roomOrCenter}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FlagshipPill(
                                        text = if (daysLeft < 0) "Past" else if (daysLeft == 0L) "Today" else if (daysLeft == 1L) "1 day left" else "$daysLeft days left",
                                        background = if (daysLeft in 0L..3L) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        foreground = if (daysLeft in 0L..3L) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Syllabus completion", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                    Text("${(overallProgress * 100).toInt()}% covered", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("$completedTopics of $totalTopics topics completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                                }
                                CircularProgressIndicator(progress = { overallProgress }, modifier = Modifier.size(48.dp), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                    item {
                        FlagshipSectionTitle(
                            title = "Subject-wise syllabus",
                            subtitle = "Track units and topics from your current course",
                            action = "Add topic",
                            onAction = { showAddTopicDialog = true }
                        )
                    }
                    val bySubject = uiState.syllabusTopics.groupBy { it.subjectName }
                    if (bySubject.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.MenuBook,
                                title = "No syllabus topics yet",
                                message = "Topics added by your department will appear here. You can also maintain your own checklist.",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        bySubject.forEach { (subjectName, topics) ->
                            val doneSubj = topics.count { it.isCompleted }
                            val subjPct = if (topics.isNotEmpty()) (doneSubj * 100) / topics.size else 0
                            item {
                                FlagshipCard {
                                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(subjectName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                            FlagshipPill("$doneSubj/${topics.size} · $subjPct%")
                                        }
                                        LinearProgressIndicator(progress = { subjPct / 100f }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }
                            items(topics, key = { it.id }) { topic ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(C1Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = topic.isCompleted, onCheckedChange = { viewModel.toggleSyllabusTopic(topic.id, it) })
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(topic.unitTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                                            Text(topic.topicTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(C1Spacing.xl)) }
            }
        }
    }

    if (showAddExamDialog) {
        var code by rememberSaveable { mutableStateOf("") }
        var name by rememberSaveable { mutableStateOf("") }
        var dateIso by rememberSaveable { mutableStateOf("") }
        var time by rememberSaveable { mutableStateOf("") }
        var venue by rememberSaveable { mutableStateOf("") }

        C1Dialog(
            title = stringResource(R.string.publish_exam),
            onDismiss = { showAddExamDialog = false },
            confirmLabel = "Save Exam",
            onConfirm = {
                viewModel.addExam(code, name, "End-Semester Exam", dateIso, time, venue, 27)
                showAddExamDialog = false
            },
            dismissLabel = "Cancel",
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    C1TextField(value = code, onValueChange = { code = it }, label = "Subject Code")
                    C1TextField(value = name, onValueChange = { name = it }, label = "Subject Name")
                    C1TextField(value = dateIso, onValueChange = { dateIso = it }, label = "Exam Date")
                    C1TextField(value = time, onValueChange = { time = it }, label = "Time Slot")
                    C1TextField(value = venue, onValueChange = { venue = it }, label = "Exam Hall / Venue")
                }
            }
        )
    }

    if (showAddTopicDialog) {
        var subjId by rememberSaveable { mutableStateOf(uiState.profile.courseId) }
        var subjName by rememberSaveable { mutableStateOf(uiState.profile.courseName) }
        var unitTitle by rememberSaveable { mutableStateOf("") }
        var topicTitle by rememberSaveable { mutableStateOf("") }

        C1Dialog(
            title = stringResource(R.string.publish_syllabus_topic),
            onDismiss = { showAddTopicDialog = false },
            confirmLabel = "Add Topic",
            onConfirm = {
                viewModel.addSyllabusTopic(subjId, subjName, uiState.profile.semester, unitTitle, topicTitle)
                showAddTopicDialog = false
            },
            dismissLabel = "Cancel",
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    C1TextField(value = subjName, onValueChange = { subjName = it }, label = "Subject Name")
                    C1TextField(value = unitTitle, onValueChange = { unitTitle = it }, label = "Unit Header")
                    C1TextField(value = topicTitle, onValueChange = { topicTitle = it }, label = "Syllabus Topics")
                }
            }
        )
    }
}

@Composable
fun PrivacyPolicyScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Privacy Policy & Open Source",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "CampusOne is built with privacy first. No ads, no trackers, no data sold. All data stays on your device unless you explicitly choose to sync. Licensed under MIT — free to use, modify, and distribute.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Source code: github.com/campusone/app",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

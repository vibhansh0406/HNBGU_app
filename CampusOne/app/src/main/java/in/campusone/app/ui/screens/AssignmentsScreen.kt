package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1StatTile
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SuccessCheck
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1SearchField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =========================================================================
// ASSIGNMENTS & DEADLINES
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

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val endOfToday = remember(now) {
        val zone = java.time.ZoneId.systemDefault()
        java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
            .atStartOfDay(zone).toInstant().toEpochMilli() - 1L
    }
    val isCrOrModerator = uiState.profile.canPublishAcademicContent

    LaunchedEffect(focusAssignmentId, uiState.assignments) {
        val target = focusAssignmentId?.let { id -> uiState.assignments.firstOrNull { it.id == id } }
        if (target != null) {
            assignmentQuery = ""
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

    val sharedNotAdded = remember(uiState.assignments) {
        uiState.assignments.filter { it.isSharedByCrOrTeacher && !it.isAddedToPersonalList }
    }
    val personalTasks = remember(uiState.assignments) {
        uiState.assignments.filter { it.isAddedToPersonalList }
    }
    val pendingCount = remember(personalTasks) { personalTasks.count { !it.isCompleted } }
    val overdueCount = remember(personalTasks, now) {
        personalTasks.count { !it.isCompleted && it.dueDateEpochMillis < now }
    }
    val completedCount = remember(personalTasks) { personalTasks.count { it.isCompleted } }

    val filteredTasks = remember(personalTasks, selectedTab, assignmentQuery, now) {
        (when (selectedTab) {
            0 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis in now..endOfToday }
            1 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis > endOfToday }
            2 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis < now }
            else -> personalTasks.filter { it.isCompleted }
        }).filter { task ->
            assignmentQuery.isBlank() || task.title.contains(assignmentQuery, ignoreCase = true) || task.subjectTag.contains(assignmentQuery, ignoreCase = true)
        }
    }
    val nextDeadline = remember(personalTasks, now) {
        personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis >= now }.minByOrNull { it.dueDateEpochMillis }
    }
    val completionRate = if (personalTasks.isEmpty()) "—" else "${(completedCount * 100) / personalTasks.size}%"

    val listState = rememberLazyListState()

    val contentState = when {
        uiState.assignments.isNotEmpty() -> C1ContentState.Content
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        uiState.assignments.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }

    var showAssignmentSaved by remember { mutableStateOf(false) }
    val haptics = rememberC1Haptics()
    LaunchedEffect(Unit) {
        viewModel.successMessages.collect {
            haptics.confirm()
            showAssignmentSaved = true
            delay(2400)
            showAssignmentSaved = false
        }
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
            AssignmentsEmptyState { showAddDialog = true }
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
                    onRetry = viewModel::refreshStudyAndCampus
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
                    androidx.compose.material3.ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = C1Spacing.sm) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.tab_today)) })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.tab_upcoming)) })
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(stringResource(R.string.tab_overdue)) })
                        Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text(stringResource(R.string.tab_completed)) })
                    }

                    AnimatedVisibility(visible = showAssignmentSaved) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                        ) {
                            C1SuccessCheck(
                                diameter = 28.dp,
                                contentDescription = stringResource(R.string.success_done)
                            )
                            Text(
                                text = stringResource(R.string.assignment_saved),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    PullToRefreshBox(
                        isRefreshing = uiState.isLoading,
                        onRefresh = viewModel::refreshStudyAndCampus
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = C1Spacing.lg, end = C1Spacing.lg, top = C1Spacing.lg, bottom = C1Spacing.xxxxxx + C1Spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                        ) {
                if (uiState.dataRefreshError) item(key = "sync") { SavedContentBanner(viewModel::refreshStudyAndCampus) }
                item(key = "search") {
                    C1SearchField(assignmentQuery, { assignmentQuery = it }, stringResource(R.string.task_search))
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
                            label = stringResource(R.string.task_completion),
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
                                    Text(stringResource(R.string.task_next), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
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
                    item { AssignmentsEmptyState { showAddDialog = true } }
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
private fun AssignmentsEmptyState(onAdd: () -> Unit) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        C1EmptyState(
            icon = Icons.Default.Assignment,
            title = stringResource(R.string.assignments_empty_title),
            message = stringResource(R.string.assignments_empty_hint),
            actionLabel = stringResource(R.string.add_assignment),
            onAction = onAdd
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
    var confirmDelete by rememberSaveable(task.id) { mutableStateOf(false) }
    if (confirmDelete) C1Dialog(
        title = stringResource(R.string.task_remove_confirm),
        onDismiss = { confirmDelete = false },
        confirmLabel = stringResource(R.string.delete_assignment),
        confirmIntent = C1ButtonIntent.DANGER,
        dismissLabel = stringResource(R.string.action_cancel),
        onConfirm = { confirmDelete = false; onDelete() },
        content = { Text(task.title) }
    )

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
            C1IconButton(onClick = { confirmDelete = true }, contentDescription = stringResource(R.string.delete_assignment)) {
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
    var subjectTag by rememberSaveable { mutableStateOf("") }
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


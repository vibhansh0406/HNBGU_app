package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.usecase.calendarDaysUntil
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Column
import `in`.campusone.app.ui.components.C1ColumnAlign
import `in`.campusone.app.ui.components.C1DataTable
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1SuccessCheck
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.domain.usecase.examStartMillis
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.theme.C1WindowSize
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.components.C1SurfaceCard
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import kotlinx.coroutines.delay

// =========================================================================
// EXAM CALENDAR & SYLLABUS TRACKER
// =========================================================================
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExamsAndSyllabusScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    val canPublish = uiState.profile.canPublishAcademicContent
    val compact = windowSize == C1WindowSize.COMPACT
    var showAddExamDialog by rememberSaveable { mutableStateOf(false) }
    var showAddTopicDialog by rememberSaveable { mutableStateOf(false) }
    var selectedExamTab by rememberSaveable { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val totalTopics = remember(uiState.syllabusTopics) { uiState.syllabusTopics.size }
    val completedTopics = remember(uiState.syllabusTopics) { uiState.syllabusTopics.count { it.isCompleted } }
    val bySubject = remember(uiState.syllabusTopics) { uiState.syllabusTopics.groupBy { it.subjectName } }
    val overallProgress = if (totalTopics > 0) completedTopics.toFloat() / totalTopics.toFloat() else 0f

    val examList = rememberLazyListState()
    val syllabusList = rememberLazyListState()
    val listState = if (selectedExamTab == 0) examList else syllabusList
    var showExamSaved by remember { mutableStateOf(false) }
    val haptics = rememberC1Haptics()
    LaunchedEffect(Unit) {
        viewModel.successMessages.collect {
            haptics.confirm()
            showExamSaved = true
            delay(2400)
            showExamSaved = false
        }
    }

    Scaffold(
        floatingActionButton = {
            if (canPublish) C1Fab(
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
                Tab(selected = selectedExamTab == 0, onClick = { selectedExamTab = 0 }, text = { Text(stringResource(R.string.exams_tab_schedule)) })
                Tab(selected = selectedExamTab == 1, onClick = { selectedExamTab = 1 }, text = { Text(stringResource(R.string.exams_tab_syllabus)) })
            }
            AnimatedVisibility(visible = showExamSaved) {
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
                        text = stringResource(R.string.exam_saved),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            PullToRefreshBox(
                isRefreshing = uiState.isLoading,
                onRefresh = viewModel::refreshStudyAndCampus,
                modifier = Modifier.weight(1f)
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                if (uiState.dataRefreshError) {
                    item("sync") { SavedContentBanner(viewModel::refreshStudyAndCampus) }
                }
                if (selectedExamTab == 0) {
                    item {
                        FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                                Icon(Icons.Default.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(R.string.exams_schedule_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(stringResource(R.string.exams_published_count, uiState.exams.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }
                    item { FlagshipSectionTitle(stringResource(R.string.exams_schedule_section_title), stringResource(R.string.exams_schedule_section_subtitle)) }
                    if (uiState.exams.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.EventNote,
                                title = stringResource(R.string.exams_empty_title),
                                message = stringResource(R.string.exams_empty_message),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else if (compact) {
                        items(uiState.exams, key = { it.id }, contentType = { "exam" }) { exam ->
                            val days = calendarDaysUntil(exam.examDateEpochMillis, now)
                            val status = when {
                                days < 0L -> stringResource(R.string.exams_past)
                                days == 0L -> stringResource(R.string.due_today)
                                days == 1L -> stringResource(R.string.due_tomorrow)
                                else -> stringResource(R.string.exams_days_left, days)
                            }
                            C1SurfaceCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                                ) {
                                    Text(
                                        text = exam.subjectName.ifBlank { exam.subjectCode },
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlagshipPill(
                                        text = status,
                                        background = if (days in 0L..3L) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        foreground = if (days in 0L..3L) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(C1Spacing.sm))
                                Text(exam.examDateFormatted, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    listOf(exam.subjectCode, exam.examTitle, exam.roomOrCenter)
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        item {
                            val pastLabel = stringResource(R.string.exams_past)
                            val todayLabelText = stringResource(R.string.due_today)
                            val oneDayLabel = stringResource(R.string.exams_one_day_left)
                            val daysLeftFormat = stringResource(R.string.exams_days_left)
                            val examRows = remember(uiState.exams, now, pastLabel, todayLabelText, oneDayLabel, daysLeftFormat) {
                                uiState.exams.map { exam ->
                                    val daysLeft = calendarDaysUntil(exam.examDateEpochMillis, now)
                                    listOf(
                                        exam.subjectCode,
                                        exam.examTitle,
                                        "${exam.examDateFormatted}\n${exam.roomOrCenter}",
                                        when {
                                            daysLeft < 0 -> pastLabel
                                            daysLeft == 0L -> todayLabelText
                                            daysLeft == 1L -> oneDayLabel
                                            else -> String.format(daysLeftFormat, daysLeft)
                                        }
                                    )
                                }
                            }
                            C1DataTable(
                                columns = listOf(
                                    C1Column(stringResource(R.string.exams_col_subject), weight = 1.1f, minWidth = 104.dp),
                                    C1Column(stringResource(R.string.exams_col_exam), weight = 1.3f, minWidth = 120.dp),
                                    C1Column(stringResource(R.string.exams_col_date), weight = 1.3f, minWidth = 120.dp),
                                    C1Column(stringResource(R.string.exams_col_days_left), weight = 0.9f, minWidth = 88.dp, align = C1ColumnAlign.End)
                                ),
                                rows = examRows,
                                cell = { rowIndex, columnIndex, text ->
                                    val exam = uiState.exams.getOrNull(rowIndex)
                                    when (columnIndex) {
                                        0 -> Column {
                                            Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (!exam?.subjectName.isNullOrBlank()) {
                                                Text(exam?.subjectName.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        1 -> Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        2 -> Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        else -> {
                                            val daysLeft = exam?.let { calendarDaysUntil(it.examDateEpochMillis, now) } ?: -1L
                                            val soon = daysLeft in 0L..3L
                                            FlagshipPill(
                                                text = text,
                                                background = if (soon) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                                foreground = if (soon) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    item {
                        FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(stringResource(R.string.exams_syllabus_completion), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                    Text("${(overallProgress * 100).toInt()}% covered", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("$completedTopics of $totalTopics topics completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                                }
                                CircularProgressIndicator(progress = { overallProgress }, modifier = Modifier.size(48.dp), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                    item {
                        FlagshipSectionTitle(
                            title = stringResource(R.string.exams_syllabus_section_title),
                            subtitle = stringResource(R.string.exams_syllabus_section_subtitle),
                            action = stringResource(R.string.exams_add_topic),
                            onAction = { showAddTopicDialog = true }
                        )
                    }
                    if (bySubject.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.MenuBook,
                                title = stringResource(R.string.exams_topics_empty_title),
                                message = stringResource(R.string.exams_topics_empty_message),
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
                                            FlagshipPill(stringResource(R.string.exams_subject_progress, doneSubj, topics.size, subjPct))
                                        }
                                        LinearProgressIndicator(progress = { subjPct / 100f }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }
                            items(topics, key = { it.id }) { topic ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = C1Radius.md,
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
                item { Spacer(Modifier.height(C1Spacing.xxxxxx + C1Spacing.md)) }
            }
            }
        }
    }

    if (canPublish && showAddExamDialog) {
        var code by rememberSaveable { mutableStateOf("") }
        var name by rememberSaveable { mutableStateOf("") }
        var dateIso by rememberSaveable { mutableStateOf("") }
        var time by rememberSaveable { mutableStateOf("") }
        var venue by rememberSaveable { mutableStateOf("") }
        val validStart = remember(dateIso, time) { examStartMillis(dateIso, time) != null }
        val examTitle = stringResource(R.string.exam_default_title)
        C1Dialog(
            title = stringResource(R.string.publish_exam),
            onDismiss = { showAddExamDialog = false },
            confirmLabel = stringResource(R.string.assignment_save),
            confirmEnabled = name.isNotBlank() && code.isNotBlank() && validStart,
            onConfirm = {
                viewModel.addExam(code, name, examTitle, dateIso.trim(), time.trim(), venue)
                showAddExamDialog = false
            },
            dismissLabel = stringResource(R.string.action_cancel),
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    C1TextField(value = code, onValueChange = { code = it }, label = stringResource(R.string.exams_field_subject_code))
                    C1TextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.exams_field_subject_name))
                    C1TextField(value = dateIso, onValueChange = { dateIso = it }, label = stringResource(R.string.exam_date_input))
                    C1TextField(value = time, onValueChange = { time = it }, label = stringResource(R.string.exam_time_input))
                    if (dateIso.isNotBlank() && time.isNotBlank() && !validStart) {
                        Text(stringResource(R.string.exam_invalid_time), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    C1TextField(value = venue, onValueChange = { venue = it }, label = stringResource(R.string.exams_field_venue))
                }
            }
        )
    }

    if (canPublish && showAddTopicDialog) {
        var subjId by rememberSaveable { mutableStateOf(uiState.profile.courseId) }
        var subjName by rememberSaveable { mutableStateOf(uiState.profile.courseName) }
        var unitTitle by rememberSaveable { mutableStateOf("") }
        var topicTitle by rememberSaveable { mutableStateOf("") }

        C1Dialog(
            title = stringResource(R.string.publish_syllabus_topic),
            onDismiss = { showAddTopicDialog = false },
            confirmLabel = stringResource(R.string.assignment_save),
            confirmEnabled = subjName.isNotBlank() && unitTitle.isNotBlank() && topicTitle.isNotBlank(),
            onConfirm = {
                viewModel.addSyllabusTopic(subjId, subjName, uiState.profile.semester, unitTitle, topicTitle)
                showAddTopicDialog = false
            },
            dismissLabel = stringResource(R.string.action_cancel),
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    C1TextField(value = subjName, onValueChange = { subjName = it }, label = stringResource(R.string.exams_field_subject_name))
                    C1TextField(value = unitTitle, onValueChange = { unitTitle = it }, label = stringResource(R.string.exams_field_unit))
                    C1TextField(value = topicTitle, onValueChange = { topicTitle = it }, label = stringResource(R.string.exams_field_topics))
                }
            }
        )
    }
}


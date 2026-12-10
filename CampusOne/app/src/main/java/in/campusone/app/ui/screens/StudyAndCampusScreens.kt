package `in`.campusone.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import java.util.Date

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

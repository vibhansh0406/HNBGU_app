package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.AudienceTargetingSelector
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import `in`.campusone.app.util.TimetableCsvParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTimetableScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val vm = viewModel

    var showUploadDialog by rememberSaveable { mutableStateOf(false) }
    var csvText by rememberSaveable { mutableStateOf("") }
    var showHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var historyImports by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }

    val profile = uiState.profile
    val courseCode = profile.courseId
    val courseName = profile.courseName
    val semester = profile.semester
    val section = profile.section
    val moderatorCourseId = if (profile.role == UserRole.MODERATOR) AudienceTarget.moderatorCourseId(profile) else null
    val canChooseAudience = profile.role == UserRole.ADMIN ||
        (profile.role == UserRole.MODERATOR && profile.isModeratorApproved)
    val initialAudienceTarget = if (profile.role == UserRole.MODERATOR) AudienceTarget.forModerator(profile)
        else AudienceTarget.initialFor(profile)
    val lockedModeratorCampus: String? = null
    var audienceTarget by remember(
        profile.uid, profile.role, profile.moderatorScope, profile.courseId, profile.collegeName
    ) { mutableStateOf(initialAudienceTarget) }
    val year = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).let { if (it.monthValue < 7) it.year - 1 else it.year }
    val academicYear = "$year-${(year + 1).toString().takeLast(2)}"
    var publishing by remember { mutableStateOf(false) }

    fun publishCsv() {
        if (csvText.isBlank() || publishing) return
        if (!audienceTarget.canBePublishedBy(profile)) {
            vm.emitMessage("Choose an audience within your assigned academic scope")
            return
        }
        val result = TimetableCsvParser.parse(csvText)
        if (result.errors.isNotEmpty()) {
            vm.emitMessage("Validation errors: ${result.errors.joinToString(", ")}")
            return
        }
        val rows = result.rows.mapIndexed { index, row -> row.toRemoteMap() + ("row_no" to index + 2) }
        publishing = true
        vm.publishTimetable(courseCode, courseName, semester, section, academicYear, "manual_entry.csv", rows, audienceTarget) { success ->
            publishing = false
            if (success) {
                showUploadDialog = false
                csvText = ""
            }
        }
    }

    var deleting by remember { mutableStateOf<String?>(null) }
    fun deleteImport(importId: String) {
        if (deleting != null) return
        deleting = importId
        vm.deleteTimetableImport(importId) { saved ->
            deleting = null
            if (saved) historyImports = historyImports.filterNot { it["id"] == importId }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
    ) {
        item {
            Text(stringResource(R.string.staff_scope, courseName, semester.toString(), section.toString()),
                style = MaterialTheme.typography.titleMedium)
        }
        item {
            StaffPair(first = {
                C1Button(
                    text = stringResource(R.string.adm_open_csv_editor),
                    onClick = { showUploadDialog = true },
                    intent = C1ButtonIntent.PRIMARY, fullWidth = true,
                    icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) }
                )
                Text(stringResource(R.string.staff_csv), Modifier.padding(top = C1Spacing.xs),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }, second = {
                C1Button(
                    text = stringResource(R.string.adm_view_history),
                    onClick = { showHistoryDialog = true },
                    intent = C1ButtonIntent.TONAL, fullWidth = true,
                    icon = { Icon(Icons.Default.History, contentDescription = null) }
                )
                Text(stringResource(R.string.staff_history_hint), Modifier.padding(top = C1Spacing.xs),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            })
        }
        if (uiState.timetableSlots.isNotEmpty()) {
            item {
                Text(stringResource(R.string.staff_slots, uiState.timetableSlots.size),
                    Modifier.padding(top = C1Spacing.md), style = MaterialTheme.typography.titleMedium)
            }
            items(uiState.timetableSlots, key = { it.id }) { slot ->
                StaffRecord {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = C1Spacing.sm)) {
                            Text(stringResource(R.string.staff_slot, slot.dayOfWeek.toString(),
                                slot.startTime.toString(), slot.endTime.toString(), slot.roomNumber),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text("${slot.subjectName} (${slot.subjectCode})", style = MaterialTheme.typography.bodyLarge)
                        }
                        IconButton(onClick = { vm.deleteTimetableSlot(slot.id, uiState.sectionKey) }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        } else if (uiState.remoteLoading) {
            item { C1SkeletonRows(rows = 3) }
        } else {
            item {
                C1EmptyState(
                    icon = Icons.Default.Schedule,
                    title = stringResource(R.string.adm_timetable_empty),
                    message = stringResource(R.string.adm_csv_hint)
                )
            }
        }
    }

    if (showUploadDialog) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!publishing) showUploadDialog = false }) {
            androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(C1Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    Text(stringResource(R.string.adm_open_csv_editor), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    C1TextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        label = stringResource(R.string.adm_csv_content),
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                    )
                    if (canChooseAudience) {
                        AudienceTargetingSelector(
                            value = audienceTarget,
                            onValueChange = { audienceTarget = it },
                            modifier = Modifier.fillMaxWidth(),
                            lockedCampus = null,
                            lockedCourseId = null
                        )
                    } else {
                        Text("Audience: Your assigned academic section", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(stringResource(R.string.staff_csv), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        C1Button(fullWidth = true, text = stringResource(R.string.action_cancel), onClick = { showUploadDialog = false }, enabled = !publishing, intent = C1ButtonIntent.GHOST)
                        C1Button(fullWidth = true, text = stringResource(R.string.action_publish), onClick = { publishCsv() }, enabled = csvText.isNotBlank() && !publishing, intent = C1ButtonIntent.PRIMARY)
                    }
                }
            }
        }
    }

    if (showHistoryDialog) {
        var historyRequest by remember { mutableIntStateOf(0) }
        var historyLoading by remember { mutableStateOf(true) }
        var historyFailed by remember { mutableStateOf(false) }
        LaunchedEffect(historyRequest) {
            historyLoading = true
            val result = try {
                vm.repository.listTimetableImports()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            historyFailed = result.isFailure
            historyImports = result.getOrNull().orEmpty()
            historyLoading = false
        }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showHistoryDialog = false }) {
            androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(C1Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    Text(stringResource(R.string.adm_view_history), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                    ) {
                        if (historyLoading) {
                            item { C1SkeletonRows(rows = 2) }
                        } else if (historyFailed) {
                            item {
                                C1ErrorState(
                                    title = stringResource(R.string.delivery_error),
                                    message = stringResource(R.string.inbox_load_error_hint),
                                    compact = true,
                                    onRetry = { historyRequest++ }
                                )
                            }
                        } else if (historyImports.isEmpty()) {
                            item {
                                C1EmptyState(
                                    icon = Icons.Default.History,
                                    title = stringResource(R.string.adm_imports_empty),
                                    message = stringResource(R.string.adm_imports_empty_hint),
                                    compact = true
                                )
                            }
                        } else {
                            items(historyImports, key = { it["id"] as String }) { imp ->
                                StaffRecord {
                                    Column(modifier = Modifier.padding(C1Spacing.md)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f)) {
                                                Text(imp["file_name"] as? String ?: "Unknown", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                Text(
                                                    "Course: ${imp["course_code"]} · Sem ${imp["semester"]} · Sec ${imp["section"]} · ${imp["row_count"]} rows",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    "Published: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date((imp["created_at"] as? Number)?.toLong() ?: 0L))}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(enabled = deleting == null, onClick = { deleteImport(imp["id"] as String) }) {
                                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    C1Button(text = stringResource(R.string.cal_close), onClick = { showHistoryDialog = false }, intent = C1ButtonIntent.GHOST)
                }
            }
        }
    }
}

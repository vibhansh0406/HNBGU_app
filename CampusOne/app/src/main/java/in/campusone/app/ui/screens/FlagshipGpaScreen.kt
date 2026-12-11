package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1SuccessCheck
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.domain.usecase.CourseGradeInput
import `in`.campusone.app.domain.usecase.GradingScaleType
import `in`.campusone.app.domain.usecase.GpaCalculator
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import java.util.Locale
import kotlinx.coroutines.delay

private val GpaGreen: Color
    @Composable get() = extendedColors.brandForeground
private val GpaMint: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer
private val GpaCanvas: Color
    @Composable get() = MaterialTheme.colorScheme.background
private val GpaInk: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
private val GpaMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val GpaLine: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant
private val GpaOchre: Color
    @Composable get() = extendedColors.warningContainer

@Composable
fun FlagshipGpaCalculatorScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val past = uiState.gpaResult.semesterTrend.filter { it.semesterNumber != uiState.profile.semester }
    val pastCredits = past.sumOf { it.totalCredits }
    val pastPoints = past.sumOf { it.totalCredits * it.sgpa }
    val baselineCgpa = if (pastCredits > 0) pastPoints / pastCredits.toDouble() else null
    val current = uiState.gpaResult
    val maximum = uiState.gpaScaleType.maxScalePoint.toFloat()
    var showSemesterSaved by remember { mutableStateOf(false) }
    val haptics = rememberC1Haptics()
    LaunchedEffect(Unit) {
        viewModel.successMessages.collect {
            haptics.confirm()
            showSemesterSaved = true
            delay(2400)
            showSemesterSaved = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(GpaCanvas)) {
        FlagshipSubHeader(
            title = "GPA & CGPA Simulator",
            onBack = onBack,
            subtitle = "Project your semester grade point average and cumulative standing",
            actions = { FlagshipPill("Sem " + uiState.profile.semester) }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().c1ScreenBackground(),
            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AnimatedVisibility(visible = showSemesterSaved) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = C1Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        C1SuccessCheck(
                            diameter = 28.dp,
                            contentDescription = stringResource(R.string.success_done)
                        )
                        Text(
                            text = stringResource(R.string.gpa_saved),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            item {
                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Baseline standing", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = GpaInk)
                        FlagshipPill(if (past.isNotEmpty()) past.size.toString() + " saved semesters" else "Awaiting history")
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GpaStatCard("Prior CGPA", baselineCgpa?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: "—", pastCredits.toString() + " credits", Modifier.weight(1f))
                        GpaStatCard("Earned credits", pastCredits.toString(), if (past.isEmpty()) "No saved semesters" else past.size.toString() + " records", Modifier.weight(1f))
                        GpaStatCard("Current load", uiState.gpaCourses.sumOf { it.credits }.toString(), "Credits entered", Modifier.weight(1f))
                    }
                }
            }
            item {
                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Live forecast", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        FlagshipPill("Calculated from inputs", extendedColors.successContainer, extendedColors.onSuccessContainer)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Projected SGPA", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(current.formattedSgpa, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Scale " + uiState.gpaScaleType.maxScalePoint.toInt(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cumulative CGPA", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(current.formattedCgpa, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(current.totalCredits.toString() + " credits included", fontSize = 10.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Equivalent percentage", modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(current.formattedPercentage, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            item {
                FlagshipCard {
                    FlagshipSectionTitle("Grading scale", "Choose the scale your institution uses")
                    Spacer(Modifier.height(7.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GradingScaleType.entries.forEach { scale ->
                            FilterChip(
                                selected = uiState.gpaScaleType == scale,
                                onClick = { viewModel.setGradingScale(scale) },
                                label = { Text(scale.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
            item {
                val requirement = uiState.targetCgpaRequirement
                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    FlagshipSectionTitle("Target CGPA planner", "What grade point do you need in upcoming credits?")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Target " + String.format(Locale.getDefault(), "%.2f", uiState.targetCgpaInput), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GpaGreen, modifier = Modifier.weight(1f))
                        Text(uiState.upcomingCreditsInput.toString() + " upcoming credits", fontSize = 10.sp, color = GpaMuted)
                    }
                    Slider(
                        value = uiState.targetCgpaInput.toFloat().coerceIn(0f, maximum),
                        onValueChange = { viewModel.updateTargetCgpa(it.toDouble(), uiState.upcomingCreditsInput) },
                        valueRange = 0f..maximum
                    )
                    val message = when {
                        requirement.alreadyAchieved -> "Your current standing already meets this target."
                        requirement.isAchievable -> "Required upcoming SGPA: " + String.format(Locale.getDefault(), "%.2f", requirement.requiredSgpa)
                        else -> "This target is outside the maximum possible grade point for the selected scale."
                    }
                    Text(message, fontSize = 12.sp, color = GpaGreen, fontWeight = FontWeight.SemiBold)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Semester " + uiState.profile.semester + " course matrix", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = GpaInk)
                        Text(uiState.gpaCourses.size.toString() + " subjects · " + uiState.gpaCourses.sumOf { it.credits } + " credits entered", fontSize = 11.sp, color = GpaMuted)
                    }
                    C1Button(
                        onClick = { showAdd = true },
                        text = "Add subject",
                        intent = C1ButtonIntent.PRIMARY,
                        icon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
            if (uiState.gpaCourses.isEmpty()) {
                item {
                    FlagshipCard {
                        Text("No semester subjects entered", fontWeight = FontWeight.Bold, color = GpaInk)
                        Text("Add your current subjects and credit values. The projection updates as you change grades.", fontSize = 12.sp, color = GpaMuted)
                        Spacer(Modifier.height(8.dp))
                        FlagshipPrimaryButton("Add first subject", onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                items(uiState.gpaCourses.size, key = { uiState.gpaCourses[it].id.ifBlank { uiState.gpaCourses[it].subjectCode + "_" + it } }) { index ->
                    val course = uiState.gpaCourses[index]
                    FlagshipCourseGradeCard(
                        course = course,
                        scale = uiState.gpaScaleType,
                        onGrade = { viewModel.updateCourseGradePoint(index, it) },
                        onCredits = { viewModel.updateCourseCredits(index, it) },
                        onRemove = { viewModel.removeGpaCourse(index) }
                    )
                }
            }
            item {
                FlagshipCard {
                    FlagshipSectionTitle("Grade point reference", "Standard grade values available in this calculator")
                    Spacer(Modifier.height(9.dp))
                    val grades = GpaCalculator.standardGradeScale.toList()
                    grades.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { pair ->
                                Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(8.dp)) {
                                    Column(modifier = Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(pair.second.toString(), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GpaGreen)
                                        Text(pair.first.substringBefore(" "), fontSize = 9.sp, color = GpaMuted)
                                    }
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(5.dp))
                    }
                }
            }
            item {
                FlagshipCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = GpaMuted, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Calculation note", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = GpaInk)
                            Text("This is a student-maintained projection based on the selected grade-point scale and entered credit values. It is not an official transcript or university result; verify final calculations against the applicable ordinance and examination records.", fontSize = 11.sp, lineHeight = 16.sp, color = GpaMuted)
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlagshipPrimaryButton("Save projection", onClick = viewModel::saveSemesterToHistory, modifier = Modifier.weight(1f))
                    C1Button(
                        onClick = {
                            for (index in uiState.gpaCourses.indices.reversed()) viewModel.removeGpaCourse(index)
                        },
                        text = "Reset",
                        intent = C1ButtonIntent.OUTLINED,
                        modifier = Modifier.height(46.dp),
                        icon = { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                C1Button(
                    onClick = { viewModel.exportGpaPdf(context) },
                    text = "Export academic projection PDF",
                    intent = C1ButtonIntent.OUTLINED,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp)) }
                )
            }
        }
    }

    if (showAdd) {
        var code by rememberSaveable { mutableStateOf("") }
        var name by rememberSaveable { mutableStateOf("") }
        var credits by rememberSaveable { mutableStateOf("4") }
        var grade by rememberSaveable { mutableStateOf("8") }
        C1Dialog(
            title = "Add semester subject",
            onDismiss = { showAdd = false },
            confirmLabel = "Add subject",
            onConfirm = {
                viewModel.addGpaCourse(code.trim(), name.trim(), credits.toInt(), grade.toDouble())
                showAdd = false
            },
            dismissLabel = "Cancel",
            confirmEnabled = code.isNotBlank() && name.isNotBlank() &&
                (credits.toIntOrNull() ?: 0) in 1..10 &&
                (grade.toDoubleOrNull() ?: -1.0) in 0.0..uiState.gpaScaleType.maxScalePoint,
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(code, { code = it }, label = { Text("Subject code") }, singleLine = true)
                    OutlinedTextField(name, { name = it }, label = { Text("Subject name") }, singleLine = true)
                    OutlinedTextField(credits, { credits = it.filter(Char::isDigit) }, label = { Text("Credits") }, singleLine = true)
                    OutlinedTextField(grade, { grade = it }, label = { Text("Grade point") }, singleLine = true)
                }
            }
        )
    }
}

@Composable
private fun GpaStatCard(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.onPrimaryContainer, shape = RoundedCornerShape(11.dp)) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, fontSize = 9.sp, color = GpaMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = GpaGreen)
            Text(detail, fontSize = 9.sp, color = GpaMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FlagshipCourseGradeCard(
    course: CourseGradeInput,
    scale: GradingScaleType,
    onGrade: (Double) -> Unit,
    onCredits: (Int) -> Unit,
    onRemove: () -> Unit
) {
    var expanded by rememberSaveable(course.id) { mutableStateOf(false) }
    var creditsText by rememberSaveable(course.id) { mutableStateOf(course.credits.toString()) }
    val options: List<Pair<String, Double>> = when (scale) {
        GradingScaleType.TEN_POINT_INDIAN -> GpaCalculator.standardGradeScale.map { it.key to it.value.toDouble() }
        GradingScaleType.FOUR_POINT_WES -> listOf("A (4)" to 4.0, "A- (3.7)" to 3.7, "B+ (3.3)" to 3.3, "B (3)" to 3.0, "C (2)" to 2.0, "D (1)" to 1.0, "F (0)" to 0.0)
        GradingScaleType.DIRECT_PERCENTAGE -> listOf("90–100" to 95.0, "80–89" to 85.0, "70–79" to 75.0, "60–69" to 65.0, "50–59" to 55.0, "40–49" to 45.0, "Below 40" to 0.0)
    }
    val gradeLabel = options.minByOrNull { kotlin.math.abs(it.second - course.gradePoint) }?.first ?: course.gradePoint.toString()
    FlagshipCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(course.subjectCode, fontSize = 10.sp, color = extendedColors.info, fontWeight = FontWeight.Bold)
                Text(course.subjectName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GpaInk)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(String.format(Locale.getDefault(), "%.1f", course.gradePoint), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = GpaGreen)
                Text("Grade point", fontSize = 9.sp, color = GpaMuted)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Anticipated grade", fontSize = 10.sp, color = GpaMuted)
                Box {
                    C1Button(
                        onClick = { expanded = true },
                        text = gradeLabel,
                        intent = C1ButtonIntent.OUTLINED,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        options.forEach { option ->
                            DropdownMenuItem(text = { Text(option.first) }, onClick = { onGrade(option.second); expanded = false })
                        }
                    }
                }
            }
            Column(modifier = Modifier.width(88.dp)) {
                Text("Credits", fontSize = 10.sp, color = GpaMuted)
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = {
                        creditsText = it.filter(Char::isDigit).take(2)
                        creditsText.toIntOrNull()?.takeIf { number -> number in 1..10 }?.let(onCredits)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
            }
            C1IconButton(
                onClick = onRemove,
                contentDescription = "Remove subject",
                content = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = extendedColors.warning) }
            )
        }
        LinearProgressIndicator(
            progress = { (course.gradePoint / scale.maxScalePoint).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp),
            color = GpaGreen,
            trackColor = GpaLine
        )
    }
}

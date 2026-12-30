package `in`.campusone.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.RegistrationDraft
import `in`.campusone.app.domain.academic.AcademicRegistrationData
import `in`.campusone.app.domain.model.RegistrationStep
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.LocalWindowSize
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.c1ScreenBackground

/**
 * A single question per page; all answers are supplied by the account-bound
 * ViewModel draft. This composable never creates or saves a user account.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun OnboardingScreen(
    draft: RegistrationDraft,
    questions: List<RegistrationStep>,
    onDraftChange: (RegistrationDraft) -> Unit,
    onFinish: () -> Unit,
    onExit: () -> Unit,
    signedInEmail: String? = null,
    existingCourseName: String = "",
    busy: Boolean = false,
    failed: Boolean = false,
    signInError: Int? = null,
    academicData: AcademicRegistrationData? = null
) {
    val authenticated = signedInEmail != null
    val steps = remember(questions) { questions + RegistrationStep.REVIEW }
    // Resume at the first unanswered question after process death. Rotation
    // preserves the actual page, including going back to edit an answer.
    var index by rememberSaveable(draft.ownerUid, questions.joinToString()) {
        mutableIntStateOf(steps.indexOfFirst { !draft.valid(it, academicData) }.takeIf { it >= 0 } ?: steps.lastIndex)
    }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    val focus = LocalFocusManager.current
    val reduced = LocalReducedMotion.current
    val colors = MaterialTheme.colorScheme
    val pad = C1Spacing.pagePadding(LocalWindowSize.current)
    fun back() {
        focus.clearFocus()
        if (index > 0) index-- else onExit()
    }
    BackHandler(enabled = !busy && (!authenticated || index > 0)) { back() }
    // Prevent leaving the authenticated setup via system back while saving.
    BackHandler(enabled = busy || (authenticated && index == 0)) { }

    val progress by animateFloatAsState(
        targetValue = (index + 1f) / steps.size,
        animationSpec = tween(if (reduced) 0 else C1Motion.normalMillis),
        label = "registrationProgress"
    )
    BoxWithConstraints(Modifier.fillMaxSize().c1ScreenBackground().imePadding()
        .semantics { testTagsAsResourceId = true }, contentAlignment = Alignment.TopCenter) {
        val short = maxHeight < 400.dp || (maxHeight < 540.dp && LocalDensity.current.fontScale > 1.3f)
        val showScene = !short && maxHeight >= 600.dp
        val frame = Modifier.widthIn(max = 584.dp).fillMaxWidth()
        Column((if (short) frame.verticalScroll(rememberScrollState()) else frame.fillMaxSize()).padding(horizontal = pad)) {
            Row(Modifier.fillMaxWidth().padding(vertical = C1Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                if (index > 0 || !authenticated) {
                    IconButton(onClick = ::back, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                } else CampusMark(36.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.campus_brand_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.onboarding_step_of, index + 1, steps.size),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
                if (authenticated) {
                    TextButton(onClick = onExit, enabled = !busy) {
                        Text(stringResource(R.string.registration_change_account))
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(C1Radius.pill),
                color = colors.primary, trackColor = colors.surfaceVariant
            )
            if (showScene) RegistrationScene(draft, step, reduced)
            AnimatedContent(
                targetState = step,
                modifier = if (short) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = sharedAxisX<RegistrationStep>(reduced) { from, to -> to.ordinal > from.ordinal },
                label = "registrationQuestion"
            ) { page ->
                Column((if (short) Modifier.fillMaxWidth() else Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                    .padding(vertical = if (short) C1Spacing.lg else C1Spacing.xxxl),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                    val title = when (page) {
                        RegistrationStep.NAME -> R.string.registration_name_title
                        RegistrationStep.CAMPUS -> R.string.registration_campus_title
                        RegistrationStep.COURSE -> R.string.registration_course_title
                        RegistrationStep.YEAR -> R.string.registration_year_title
                        RegistrationStep.SEMESTER -> R.string.registration_semester_title
                        RegistrationStep.SECTION -> R.string.registration_section_title
                        RegistrationStep.ACADEMICS -> R.string.academic_setup_title
                        RegistrationStep.REVIEW -> R.string.registration_review_title
                    }
                    val description = when (page) {
                        RegistrationStep.NAME -> R.string.registration_name_subtitle
                        RegistrationStep.CAMPUS -> R.string.registration_campus_subtitle
                        RegistrationStep.COURSE -> R.string.registration_course_subtitle
                        RegistrationStep.YEAR -> R.string.registration_year_subtitle
                        RegistrationStep.SEMESTER -> R.string.registration_semester_subtitle
                        RegistrationStep.SECTION -> R.string.registration_section_subtitle
                        RegistrationStep.ACADEMICS -> R.string.academic_setup_summary
                        RegistrationStep.REVIEW -> if (authenticated) R.string.registration_review_account else R.string.registration_review_subtitle
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        Text(stringResource(title), Modifier.testTag("registration_question").semantics { heading() },
                            style = MaterialTheme.typography.displayMedium, color = colors.onBackground)
                        Text(
                            if (page == RegistrationStep.REVIEW && authenticated)
                                stringResource(description, signedInEmail.orEmpty())
                            else stringResource(description),
                            style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant
                        )
                    }
                    when (page) {
                        RegistrationStep.NAME -> {
                            // Keep the editing buffer synchronous in Compose so rapid typing and
                            // IME updates cannot lose characters during async StateFlow persistence.
                            var nameField by rememberSaveable(draft.ownerUid, stateSaver = TextFieldValue.Saver) {
                                mutableStateOf(TextFieldValue(draft.name, TextRange(draft.name.length)))
                            }
                            // A single expressive line rather than a conventional form card.
                            TextField(
                                value = nameField,
                                onValueChange = { incoming ->
                                    val clampedText = incoming.text.take(100)
                                    val clamped = if (clampedText.length == incoming.text.length) {
                                        incoming
                                    } else {
                                        incoming.copy(
                                            text = clampedText,
                                            selection = TextRange(
                                                incoming.selection.start.coerceAtMost(clampedText.length),
                                                incoming.selection.end.coerceAtMost(clampedText.length)
                                            ),
                                            composition = incoming.composition?.let {
                                                TextRange(
                                                    it.start.coerceAtMost(clampedText.length),
                                                    it.end.coerceAtMost(clampedText.length)
                                                )
                                            }
                                        )
                                    }
                                    nameField = clamped
                                    if (clamped.text != draft.name) {
                                        onDraftChange(draft.copy(name = clamped.text))
                                    }
                                },
                                enabled = !busy, singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("registration_name"),
                                textStyle = MaterialTheme.typography.headlineSmall,
                                label = { Text(stringResource(R.string.onboarding_student_name)) },
                                placeholder = { Text(stringResource(R.string.registration_name_hint)) },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = colors.background,
                                    unfocusedContainerColor = colors.background
                                )
                            )
                        }
                        RegistrationStep.CAMPUS -> Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            HnbguAcademicCatalog.campuses.forEachIndexed { campusIndex, campus ->
                                RegistrationChoice(
                                    title = campus.substringBefore(","),
                                    tag = "registration_campus_$campusIndex",
                                    subtitle = campus.substringAfter(", ", ""),
                                    selected = draft.campus == campus,
                                    enabled = !busy,
                                    onClick = { onDraftChange(if (academicData != null && draft.campus != campus) draft.copy(campus = campus, courseId = "", year = 0, semester = 0) else draft.copy(campus = campus)) }
                                )
                            }
                        }
                        RegistrationStep.COURSE -> {
                            var query by rememberSaveable { mutableStateOf("") }
                            val campusCourses = academicData?.catalogue?.physicalCampuses
                                ?.firstOrNull { it.id == draft.catalogueCampusId }
                                ?.let { academicData.catalogue.campusProgrammes(it.id) }
                            val courseRows = campusCourses?.map { it.id to it.name } ?: HnbguAcademicCatalog.courses
                            val courses = remember(query, courseRows) {
                                val text = query.trim()
                                courseRows.filter { (id, name) ->
                                    name.contains(text, ignoreCase = true) ||
                                        id.replace('_', ' ').contains(text, ignoreCase = true) ||
                                        name.replace(".", "").contains(text.replace(".", ""), ignoreCase = true)
                                }
                            }
                            C1SearchBar(query, { query = it }, hint = stringResource(R.string.registration_search_course),
                                enabled = !busy, modifier = Modifier.testTag("registration_course_search"))
                            if (courses.isEmpty()) {
                                C1EmptyState(
                                    icon = Icons.Default.Search,
                                    title = stringResource(R.string.registration_no_courses),
                                    message = stringResource(R.string.registration_no_courses_body),
                                    actionLabel = stringResource(R.string.action_clear), onAction = { query = "" },
                                    compact = true
                                )
                            } else Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                courses.forEach { (id, name) ->
                                    val location = when (campusCourses?.firstOrNull { it.id == id }?.campusId) {
                                        "CAMPUS_SRINAGAR_UNSPECIFIED" -> stringResource(R.string.academic_campus_unverified)
                                        "CAMPUS_SHARED_BIRLA_CHAURAS" -> stringResource(R.string.academic_campus_shared)
                                        else -> ""
                                    }
                                    RegistrationChoice(name, subtitle = location, selected = draft.courseId == id, enabled = !busy,
                                        tag = "registration_course_$id",
                                        onClick = { onDraftChange(if (draft.courseId == id) draft else draft.copy(courseId = id, year = 0, semester = 0)); focus.clearFocus() })
                                }
                            }
                        }
                        RegistrationStep.YEAR -> Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            val maximum = draft.maximumSemester(academicData)
                            (1..((maximum + 1) / 2)).forEach { year ->
                                RegistrationChoice(
                                    title = stringResource(R.string.registration_year_value, year),
                                    tag = "registration_year_$year",
                                    subtitle = stringResource(R.string.registration_year_semesters, year * 2 - 1, minOf(year * 2, maximum)),
                                    selected = draft.academicYear == year, enabled = !busy,
                                    onClick = { onDraftChange(draft.selectYear(year, maximum)) }
                                )
                            }
                        }
                        RegistrationStep.SEMESTER -> Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            draft.semesterOptions(draft.maximumSemester(academicData)).forEach { semester ->
                                RegistrationChoice(
                                    title = stringResource(R.string.registration_semester_value, semester),
                                    tag = "registration_semester_$semester",
                                    selected = draft.semester == semester, enabled = !busy,
                                    onClick = { onDraftChange(draft.selectSemester(semester, draft.maximumSemester(academicData))) }
                                )
                            }
                        }
                        RegistrationStep.SECTION -> Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            listOf("A", "B", "C").forEach { section ->
                                RegistrationChoice(stringResource(R.string.registration_section_value, section),
                                    selected = draft.section == section, enabled = !busy,
                                    tag = "registration_section_$section",
                                    onClick = { onDraftChange(draft.copy(section = section)) })
                            }
                        }
                        RegistrationStep.ACADEMICS -> if (academicData != null) {
                            val scoped = remember(draft) { draft.academicForScope() }
                            AcademicEnrolmentFields(academicData, scoped.answers, !busy, includeScope = false) {
                                onDraftChange(draft.copy(academic = scoped.edit(it)))
                            }
                        }
                        RegistrationStep.REVIEW -> {
                            val course = if (RegistrationStep.COURSE !in questions && existingCourseName.isNotBlank()) existingCourseName
                                else academicData?.catalogue?.programme(draft.courseId)?.name
                                    ?: HnbguAcademicCatalog.courses.firstOrNull { it.first == draft.courseId }?.second.orEmpty()
                            Column(Modifier.fillMaxWidth().clip(C1Radius.lg).background(colors.surface)
                                .padding(C1Spacing.lg), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                                ReviewLine(stringResource(R.string.onboarding_student_name), draft.name, RegistrationStep.NAME in questions && !busy) { index = steps.indexOf(RegistrationStep.NAME) }
                                HorizontalDivider()
                                ReviewLine(stringResource(R.string.onboarding_select_campus), draft.campus, RegistrationStep.CAMPUS in questions && !busy) { index = steps.indexOf(RegistrationStep.CAMPUS) }
                                HorizontalDivider()
                                ReviewLine(stringResource(R.string.onboarding_programme), course, RegistrationStep.COURSE in questions && !busy) { index = steps.indexOf(RegistrationStep.COURSE) }
                                HorizontalDivider()
                                ReviewLine(stringResource(R.string.registration_year_label), stringResource(R.string.registration_year_value, draft.academicYear), RegistrationStep.YEAR in questions && !busy) { index = steps.indexOf(RegistrationStep.YEAR) }
                                HorizontalDivider()
                                ReviewLine(stringResource(R.string.onboarding_semester), draft.semester.toString(), RegistrationStep.SEMESTER in questions && !busy) { index = steps.indexOf(RegistrationStep.SEMESTER) }
                                HorizontalDivider()
                                ReviewLine(stringResource(R.string.onboarding_section), draft.section, RegistrationStep.SECTION in questions && !busy) { index = steps.indexOf(RegistrationStep.SECTION) }
                                if (academicData != null && RegistrationStep.ACADEMICS in questions) {
                                    val chosen = draft.academicForScope().answers
                                    val labels = academicData.catalogue.disciplines.associate { it.id to it.name }
                                    val cohort = academicData.catalogue.cohorts.firstOrNull { it.id == chosen.cohortId }?.label
                                    val paperNames = academicData.catalogue.termOfferings(
                                        chosen.programmeId, chosen.cohortId, chosen.semester
                                    ).filter { it.id in chosen.offeringIds }.map { it.title }
                                    val details = listOfNotNull(cohort, labels[chosen.majorId], labels[chosen.minorId], labels[chosen.mdId]) +
                                        paperNames + chosen.confirmedSubjects
                                    HorizontalDivider()
                                    ReviewLine(stringResource(R.string.academic_setup_title), details.joinToString(" · "), !busy) {
                                        index = steps.indexOf(RegistrationStep.ACADEMICS)
                                    }
                                }
                            }
                            Text(stringResource(if (authenticated) R.string.registration_confirm_explanation else R.string.registration_google_explanation),
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = C1Spacing.md),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                val error = if (failed) R.string.registration_save_failed else signInError
                if (error != null) Text(stringResource(error),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium, color = colors.error)
                C1Button(
                    text = stringResource(when {
                        busy && authenticated -> R.string.river_saving_profile
                        busy -> R.string.registration_signing_in
                        step != RegistrationStep.REVIEW -> R.string.action_next
                        authenticated -> R.string.registration_finish
                        else -> R.string.sign_in_google
                    }),
                    enabled = !busy && (if (step == RegistrationStep.REVIEW) questions.all { draft.valid(it, academicData) } else draft.valid(step, academicData)),
                    loading = busy,
                    onClick = {
                        focus.clearFocus()
                        if (step == RegistrationStep.REVIEW) onFinish() else index++
                    },
                    fullWidth = true, modifier = Modifier.heightIn(min = 56.dp).testTag("registration_continue")
                )
            }
        }
    }
}

@Composable
private fun RegistrationChoice(title: String, subtitle: String = "", selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(C1Radius.md)
            .background(if (selected) colors.primaryContainer else colors.surface)
            .c1FocusRing(C1Radius.md)
            .testTag(tag)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimaryContainer)
        else RadioButton(selected = false, onClick = null, enabled = enabled)
    }
}

@Composable
private fun ReviewLine(label: String, value: String, editable: Boolean, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        if (editable) {
            val editLabel = stringResource(R.string.registration_edit_field, label)
            TextButton(onClick = onEdit, modifier = Modifier.semantics { contentDescription = editLabel }) {
                Text(stringResource(R.string.registration_edit))
            }
        }
    }
}

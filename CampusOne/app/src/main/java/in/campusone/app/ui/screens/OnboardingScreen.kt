package `in`.campusone.app.ui.screens

import androidx.compose.ui.draw.clipToBounds
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.components.C1EmptyState
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import `in`.campusone.app.ui.motion.sessionEntrance
import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.imePadding
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.components.C1SegmentedButton
import `in`.campusone.app.ui.components.C1SegmentedButtonColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors

/**
 * Identity, course, class, then an editable confirmation.
 * This screen only collects profile fields; persistence and role authority remain
 * in CoreViewModel/AuthManager and the existing Supabase policies.
 */
@Composable
fun OnboardingScreen(
    initialEmail: String = "",
    googleEmailKnown: Boolean = false,
    isOwner: Boolean = false,
    saving: Boolean = false,
    saveFailed: Boolean = false,
    initialName: String = "",
    onCompleteSetup: (
        name: String,
        email: String,
        collegeName: String,
        courseId: String,
        courseName: String,
        semester: Int,
        section: String,
        role: UserRole
    ) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var contact by rememberSaveable(initialEmail) { mutableStateOf(initialEmail) }
    val email = if (googleEmailKnown) initialEmail else contact
    val campuses = HnbguAcademicCatalog.campuses
    var selectedCampus by rememberSaveable { mutableStateOf("") }
    val courses = HnbguAcademicCatalog.courses
    var selectedCourseIndex by rememberSaveable { mutableIntStateOf(-1) }
    var selectedSemester by rememberSaveable { mutableIntStateOf(0) }
    var selectedSection by rememberSaveable { mutableStateOf("") }
    var selectedRole by rememberSaveable { mutableStateOf(UserRole.STUDENT) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    fun edit(target: Int) {
        if (saving || step != 3) return
        editing = true
        step = target
    }

    val reduced = LocalReducedMotion.current
    val focus = LocalFocusManager.current
    val emailValid = (googleEmailKnown && email.isNotBlank()) || email.trim().matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"))
    fun goBack() {
        focus.clearFocus()
        step = if (editing && selectedCourseIndex >= 0 && name.isNotBlank() && emailValid) 3 else (step - 1).coerceAtLeast(0)
        editing = false
    }
    BackHandler(enabled = saving || editing || step > 0) { if (!saving) goBack() }
    val progress = animateFloatAsState(
        targetValue = (step + 1) / 4f,
        animationSpec = tween(if (reduced) 0 else C1Motion.normalMillis, easing = C1Motion.emphasizedEasing),
        label = "onboardingProgress"
    )
    val canContinue = canAdvanceSetup(step, name.isNotBlank() && emailValid,
        selectedCampus, selectedCourseIndex, selectedSemester, selectedSection)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().c1ScreenBackground().imePadding()) {
        // Let the header and actions scroll away too when the keyboard leaves little room.
        val short = maxHeight < 380.dp || maxHeight / androidx.compose.ui.platform.LocalDensity.current.fontScale < 350.dp
        val showLandscape = !short && maxHeight >= 585.dp &&
            androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f
        val bodyScroll = rememberScrollState()
        LaunchedEffect(step) { bodyScroll.scrollTo(0) }
        Column(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 584.dp)
                .then(if (short) Modifier.fillMaxWidth().verticalScroll(bodyScroll) else Modifier.fillMaxSize())
                .sessionEntrance("setup", offset = C1Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = C1Spacing.lg)
                    .padding(top = C1Spacing.md)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    CampusMark(36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.onboarding_step_of, step + 1, 4),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(when (step) {
                            0 -> R.string.setup_identity
                            1 -> R.string.setup_course
                            2 -> R.string.setup_class
                            else -> R.string.setup_review
                        }),
                            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(C1Spacing.md))
            }
            if (showLandscape) {
                // The picture stays mounted while the form changes. Follow the bridge to the campus.
                Box(Modifier.fillMaxWidth().height(88.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                    Valley(Modifier.wrapContentHeight(unbounded = true).graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                        translationX = size.width * .10f * (1.66f - progress.value * 2.66f)
                        translationY = -size.height * .15f
                    })
                }
            }
            LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.fillMaxWidth().height(3.dp))

            AnimatedContent(
                targetState = step,
                label = "onboardingStep",
                transitionSpec = sharedAxisX<Int>(reduced) { from, to -> to > from },
                modifier = if (short) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth()
            ) { currentStep ->
                Column(
                    modifier = (if (short) Modifier.fillMaxWidth() else Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                        .padding(horizontal = C1Spacing.lg)
                        .padding(top = C1Spacing.lg, bottom = C1Spacing.xl),
                    horizontalAlignment = Alignment.Start
                ) {
                    when (currentStep) {
                        0 -> {
                            ProfileField(
                                value = name,
                                onValueChange = { name = it },
                                label = stringResource(R.string.onboarding_student_name),
                                placeholder = stringResource(R.string.onboarding_full_name_placeholder),
                                icon = { Icon(Icons.Default.Person, contentDescription = null) },
                                keyboardType = KeyboardType.Text
                            )
                            Spacer(Modifier.height(C1Spacing.md))
                            ProfileField(
                                value = email,
                                onValueChange = { contact = it },
                                readOnly = googleEmailKnown,
                                label = stringResource(R.string.onboarding_google_email),
                                placeholder = stringResource(R.string.onboarding_email_placeholder),
                                icon = { Icon(if (googleEmailKnown) Icons.Default.Lock else Icons.Default.Email, null) },
                                keyboardType = KeyboardType.Email,
                                supportingText = if (email.isNotBlank() && !emailValid) stringResource(R.string.onboarding_email_invalid) else null
                            )
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_select_campus))
                            Spacer(Modifier.height(C1Spacing.sm))
                            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                                val choice: @Composable (String) -> Unit = { campus ->
                                    CampusOption(title = campus.substringBefore(",").removeSuffix(" Campus"),
                                        subtitle = campus.substringAfter(", ", ""),
                                        selected = selectedCampus == campus,
                                        onClick = { focus.clearFocus(); selectedCampus = campus })
                                }
                                if (maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale >= 320.dp &&
                                    campuses.size == 2) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        campuses.forEach { campus -> Box(Modifier.weight(1f)) { choice(campus) } }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        campuses.forEach { choice(it) }
                                    }
                                }
                            }
                        }
                        1 -> {
                            C1SearchBar(query, { query = it; selectedCourseIndex = -1 },
                                hint = stringResource(R.string.setup_find))
                            Spacer(Modifier.height(C1Spacing.sm))
                            val found = remember(query) { matchingCourses(query) }
                            if (found.isEmpty()) {
                                C1EmptyState(Icons.Default.Search, stringResource(R.string.setup_empty),
                                    stringResource(R.string.setup_try), actionLabel = stringResource(R.string.action_clear),
                                    onAction = { query = "" })
                            }
                            Column(Modifier.fillMaxWidth().selectableGroup()) {
                                val visible = if (selectedCourseIndex >= 0) listOf(selectedCourseIndex) else found
                                visible.forEach { index ->
                                    val selected = selectedCourseIndex == index
                                    val scheme = MaterialTheme.colorScheme
                                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                        .clip(C1Radius.md)
                                        .background(if (selected) scheme.primaryContainer else scheme.background)
                                        .selectable(selected, role = Role.RadioButton) {
                                            focus.clearFocus()
                                            selectedCourseIndex = if (selected) -1 else index
                                        }.padding(C1Spacing.md),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                                        RadioButton(selected, onClick = null)
                                        Text(courses[index].second, Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) scheme.onPrimaryContainer else scheme.onBackground)
                                    }
                                    if (!selected) HorizontalDivider(color = scheme.outlineVariant)
                                }
                            }
                            if (selectedCourseIndex >= 0) {
                                TextButton(onClick = { selectedCourseIndex = -1; query = "" }) {
                                    Text(stringResource(R.string.setup_edit, stringResource(R.string.profile_course)))
                                }
                            }
                        }
                        2 -> {
                            FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                Text(stringResource(R.string.selected_programme), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(C1Spacing.xs))
                                Text(courses.getOrNull(selectedCourseIndex)?.second ?: stringResource(R.string.onboarding_programme_not_selected), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(selectedCampus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                            }
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_semester))
                            Spacer(Modifier.height(C1Spacing.sm))
                            val scheme = MaterialTheme.colorScheme
                            Column(Modifier.fillMaxWidth().selectableGroup(),
                                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                repeat(2) { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        repeat(4) { column ->
                                            val semester = row * 4 + column + 1
                                            val selected = selectedSemester == semester
                                            Box(Modifier.weight(1f).heightIn(min = 48.dp)
                                                .toggleSquash(selected)
                                                .clip(C1Radius.md)
                                                .background(if (selected) scheme.primary else scheme.surfaceVariant)
                                                .c1FocusRing(C1Radius.md)
                                                .selectable(selected, enabled = !saving, role = Role.RadioButton) {
                                                    selectedSemester = semester
                                                }, contentAlignment = Alignment.Center) {
                                                Text(semester.toString(), style = MaterialTheme.typography.titleMedium,
                                                    color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_section))
                            Spacer(Modifier.height(C1Spacing.sm))
                            val sections = listOf("A", "B", "C")
                            Row(Modifier.fillMaxWidth().selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                sections.forEach { section ->
                                    val selected = selectedSection == section
                                    Box(Modifier.weight(1f).heightIn(min = 48.dp).toggleSquash(selected)
                                        .clip(C1Radius.md).background(if (selected) scheme.primary else scheme.surfaceVariant)
                                        .c1FocusRing(C1Radius.md)
                                        .selectable(selected, role = Role.RadioButton) { selectedSection = section },
                                        contentAlignment = Alignment.Center) {
                                        Text(section, style = MaterialTheme.typography.titleMedium,
                                            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(C1Spacing.xl))
                            if (isOwner) {
                                InfoStrip(
                                    icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                                    text = stringResource(R.string.onboarding_owner_detected)
                                )
                            } else {
                                FieldLabel(stringResource(R.string.onboarding_role))
                                Spacer(Modifier.height(C1Spacing.sm))
                                C1SegmentedButton(
                                    selected = if (selectedRole == UserRole.CR) 1 else 0,
                                    onSelectionChange = {
                                        if (!saving) selectedRole = if (it == 1) UserRole.CR else UserRole.STUDENT
                                    },
                                    labels = listOf(stringResource(R.string.role_student), stringResource(R.string.river_role_rep)),
                                    colors = C1SegmentedButtonColors(
                                        scheme.surface, extendedColors.brandForeground, scheme.onSurfaceVariant
                                    )
                                )
                                Text(
                                    stringResource(R.string.river_setup_cr),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = C1Spacing.sm)
                                )
                            }
                        }
                        else -> {
                            SummaryLine(stringResource(R.string.onboarding_student_name), name.trim(), !saving) { edit(0) }
                            SummaryLine(stringResource(R.string.cal_campus), selectedCampus, !saving) { edit(0) }
                            SummaryLine(stringResource(R.string.profile_course),
                                courses.getOrNull(selectedCourseIndex)?.second.orEmpty(), !saving) { edit(1) }
                            SummaryLine(stringResource(R.string.onboarding_your_class),
                                stringResource(R.string.setup_class_value, selectedSemester, selectedSection), !saving) { edit(2) }
                            if (selectedRole == UserRole.CR && !isOwner) {
                                Text(stringResource(R.string.onboarding_cr_review_note),
                                    Modifier.padding(vertical = C1Spacing.md), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (step > 0 || editing) {
                            OutlinedButton(
                                onClick = ::goBack,
                                enabled = !saving,
                                modifier = Modifier.size(54.dp),
                                shape = C1Radius.md,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                            }
                        }
                        Button(
                            onClick = {
                                focus.clearFocus()
                                if (step < 3) {
                                    step = if (editing) 3 else step + 1
                                    editing = false
                                } else {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val (courseId, courseName) = courses[selectedCourseIndex]
                                    onCompleteSetup(
                                        name.trim(),
                                        email.trim(),
                                        selectedCampus,
                                        courseId,
                                        courseName,
                                        selectedSemester,
                                        selectedSection,
                                        selectedRole
                                    )
                                }
                            },
                            enabled = canContinue && !saving,
                            modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                            shape = C1Radius.md,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = if (saving) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = if (saving) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            if (saving) {
                                if (!reduced) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(C1Spacing.sm))
                                }
                                Text(stringResource(R.string.river_saving_profile),
                                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.titleMedium)
                            } else {
                                Text(stringResource(when {
                                    step == 3 && saveFailed -> R.string.action_retry
                                    step == 3 -> R.string.setup_save
                                    editing -> R.string.setup_apply
                                    step == 2 -> R.string.setup_check
                                    else -> R.string.action_next
                                }),
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(C1Spacing.sm))
                                Icon(if (step == 3 || editing) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val failed = step == 3 && saveFailed && !saving
                    Text(
                        text = stringResource(when {
                            failed -> R.string.river_setup_retry
                            step == 0 -> R.string.setup_intro
                            step == 1 -> R.string.river_setup_course
                            step == 2 -> R.string.setup_choose
                            else -> R.string.setup_hint
                        }),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = C1Spacing.sm)
                            .semantics { if (failed) liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, enabled: Boolean, edit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = stringResource(R.string.setup_edit, label), onClick = edit)
        .padding(vertical = C1Spacing.md), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        Column(Modifier.weight(1f)) {
            FieldLabel(label)
            Text(value, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        }
        Icon(Icons.Default.Edit, null, Modifier.size(18.dp), tint = colors.primary)
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun ProfileField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    icon: @Composable () -> Unit,
    keyboardType: KeyboardType,
    supportingText: String? = null,
    readOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            label = { Text(label) },
            value = value,
            onValueChange = onValueChange,
            readOnly = readOnly,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            leadingIcon = icon,
            singleLine = true,
            shape = C1Radius.md,
            isError = supportingText != null,
            supportingText = supportingText?.let { message -> { Text(message) } },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
        )
    }
}

@Composable
private fun CampusOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    Column(Modifier.fillMaxWidth().clip(C1Radius.md)
        .toggleSquash(selected)
        .background(if (selected) scheme.primaryContainer else scheme.surfaceVariant)
        .c1FocusRing(C1Radius.md)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = ink, modifier = Modifier.weight(1f))
            RadioButton(selected = selected, onClick = null)
        }
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ink)
    }
}

@Composable
private fun InfoStrip(
    icon: @Composable () -> Unit,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(C1Radius.md)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(C1Spacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                icon()
            }
        }
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

package `in`.campusone.app.ui.screens

import androidx.compose.ui.draw.clipToBounds
import androidx.activity.compose.BackHandler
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
import `in`.campusone.app.ui.motion.c1PopupOrigin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors

/**
 * Two steps collect campus details, then class and role.
 * This screen only collects profile fields; persistence and role authority remain
 * in CoreViewModel/AuthManager and the existing Supabase policies.
 */
@Composable
fun OnboardingScreen(
    initialEmail: String = "",
    isOwner: Boolean = false,
    saving: Boolean = false,
    saveFailed: Boolean = false,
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
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    val campuses = HnbguAcademicCatalog.campuses
    var selectedCampus by rememberSaveable { mutableStateOf(campuses.first()) }
    val courses = HnbguAcademicCatalog.courses
    var selectedCourseIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedSemester by rememberSaveable { mutableIntStateOf(3) }
    var selectedSection by rememberSaveable { mutableStateOf("A") }
    var selectedRole by rememberSaveable { mutableStateOf(UserRole.STUDENT) }
    var showCourseMenu by remember { mutableStateOf(false) }

    val reduced = LocalReducedMotion.current
    val focus = LocalFocusManager.current
    fun goBack() {
        focus.clearFocus()
        step = 0
    }
    BackHandler(enabled = step == 1 && !saving) { goBack() }
    val progress = animateFloatAsState(
        targetValue = (step + 1) / 2f,
        animationSpec = tween(if (reduced) 0 else C1Motion.normalMillis, easing = C1Motion.emphasizedEasing),
        label = "onboardingProgress"
    )
    val emailValid = email.trim().matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"))
    val canContinue = step != 0 || (name.isNotBlank() && emailValid)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().c1ScreenBackground().imePadding()) {
        // Let the header and actions scroll away too when the keyboard leaves little room.
        val short = maxHeight < 380.dp || (maxHeight < 520.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f)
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
                        Text(stringResource(R.string.onboarding_step_of, step + 1, 2),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(if (step == 0) R.string.onboarding_your_campus else R.string.onboarding_your_class),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(C1Spacing.md))
            }
            if (!short && maxHeight >= 585.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f) {
                // The picture stays mounted while the form changes. Follow the bridge to the campus.
                Box(Modifier.fillMaxWidth().height(88.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                    Valley(Modifier.wrapContentHeight(unbounded = true).graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                        translationX = size.width * .10f * (3f - progress.value * 4f)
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
                            StepHeading(
                                title = stringResource(R.string.onboarding_verify_title),
                                subtitle = stringResource(R.string.onboarding_verify_subtitle)
                            )
                            Spacer(Modifier.height(C1Spacing.lg))
                            InfoStrip(
                                icon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                text = stringResource(R.string.onboarding_google_signin_note)
                            )
                            Spacer(Modifier.height(C1Spacing.lg))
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
                                onValueChange = { email = it },
                                label = stringResource(R.string.onboarding_google_email),
                                placeholder = stringResource(R.string.onboarding_email_placeholder),
                                icon = { Icon(Icons.Default.Email, contentDescription = null) },
                                keyboardType = KeyboardType.Email,
                                supportingText = if (email.isNotBlank() && !emailValid) stringResource(R.string.onboarding_email_invalid) else null
                            )
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_select_campus))
                            Spacer(Modifier.height(C1Spacing.sm))
                            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                                val choice: @Composable (String) -> Unit = { campus ->
                                    CampusOption(title = campus,
                                        subtitle = stringResource(if (campus.contains("Birla")) R.string.onboarding_campus_main
                                            else R.string.onboarding_campus_chauras),
                                        selected = selectedCampus == campus,
                                        onClick = { selectedCampus = campus })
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
                            Spacer(Modifier.height(C1Spacing.lg))
                            FieldLabel(stringResource(R.string.onboarding_programme))
                            Spacer(Modifier.height(C1Spacing.sm))
                            Box {
                                OutlinedButton(
                                    onClick = { showCourseMenu = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                                    shape = C1Radius.md,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(C1Spacing.sm))
                                    Text(
                                        text = courses.getOrNull(selectedCourseIndex)?.second ?: stringResource(R.string.onboarding_choose_programme),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(
                                    expanded = showCourseMenu,
                                    onDismissRequest = { showCourseMenu = false },
                                    modifier = Modifier
                                        .heightIn(max = 420.dp)
                                        .c1PopupOrigin()
                                ) {
                                    courses.forEachIndexed { index, course ->
                                        DropdownMenuItem(
                                            text = { Text(course.second, maxLines = 2) },
                                            onClick = {
                                                selectedCourseIndex = index
                                                showCourseMenu = false
                                            },
                                            leadingIcon = if (selectedCourseIndex == index) {
                                                { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.onboarding_selected), tint = MaterialTheme.colorScheme.secondary) }
                                            } else null
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(C1Spacing.md))
                            Text(
                                stringResource(R.string.onboarding_programme_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            StepHeading(
                                title = stringResource(R.string.onboarding_academic_title),
                                subtitle = stringResource(R.string.onboarding_academic_subtitle)
                            )
                            Spacer(Modifier.height(C1Spacing.lg))
                            FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                Text(stringResource(R.string.selected_programme), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(C1Spacing.xs))
                                Text(courses.getOrNull(selectedCourseIndex)?.second ?: stringResource(R.string.onboarding_programme_not_selected), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(selectedCampus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
                            }
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_semester))
                            Spacer(Modifier.height(C1Spacing.sm))
                            (1..2).forEach { rowIndex ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ((rowIndex - 1) * 4 + 1..rowIndex * 4).forEach { semester ->
                                        FilterChip(
                                            enabled = !saving,
                                            selected = selectedSemester == semester,
                                            onClick = { selectedSemester = semester },
                                            label = { Text(semester.toString(), fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (rowIndex == 1) Spacer(Modifier.height(4.dp))
                            }
                            Spacer(Modifier.height(C1Spacing.xl))
                            FieldLabel(stringResource(R.string.onboarding_section))
                            Spacer(Modifier.height(C1Spacing.sm))
                            val sections = listOf("A", "B", "C")
                            C1SegmentedButton(
                                selected = sections.indexOf(selectedSection),
                                onSelectionChange = { if (!saving) selectedSection = sections[it] },
                                labels = sections.map { stringResource(R.string.onboarding_section_option, it) },
                                colors = C1SegmentedButtonColors(
                                    MaterialTheme.colorScheme.surface, extendedColors.brandForeground,
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            Spacer(Modifier.height(C1Spacing.xl))
                            if (isOwner) {
                                InfoStrip(
                                    icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                                    text = stringResource(R.string.onboarding_owner_detected)
                                )
                            } else {
                                FieldLabel(stringResource(R.string.onboarding_role))
                                Spacer(Modifier.height(C1Spacing.sm))
                                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    FilterChip(
                                        enabled = !saving,
                                        selected = selectedRole == UserRole.STUDENT,
                                        onClick = { selectedRole = UserRole.STUDENT },
                                        label = { Text(stringResource(R.string.role_student)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        enabled = !saving,
                                        selected = selectedRole == UserRole.CR,
                                        onClick = { selectedRole = UserRole.CR },
                                        label = { Text(stringResource(R.string.role_cr)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    stringResource(R.string.onboarding_cr_review_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = C1Spacing.sm)
                                )
                            }
                            Spacer(Modifier.height(C1Spacing.md))
                            InfoStrip(
                                icon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                text = stringResource(R.string.onboarding_academic_saved_note)
                            )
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
                        if (step > 0) {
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
                                if (step < 1) {
                                    step += 1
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
                                Text(stringResource(if (step == 1) R.string.onboarding_finish else R.string.action_next),
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(C1Spacing.sm))
                                Icon(if (step == 1) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val failed = step == 1 && saveFailed
                    Text(
                        text = stringResource(when {
                            failed -> R.string.river_setup_retry
                            step == 1 -> R.string.onboarding_saved_hint
                            else -> R.string.onboarding_review_hint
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
private fun StepHeading(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            label = { Text(label) },
            value = value,
            onValueChange = onValueChange,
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
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ink)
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

package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.BuildConfig
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1ListRow
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.LocalDarkTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import `in`.campusone.app.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    profile: UserProfile,
    onSignOut: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onSaveProfile: (UserProfile) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val language by viewModel.languageTag.collectAsStateWithLifecycle()
    val darkTheme = LocalDarkTheme.current
    val notifications by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val announcements by viewModel.announcementsEnabled.collectAsStateWithLifecycle()
    val notices by viewModel.noticesEnabled.collectAsStateWithLifecycle()
    val examUpdates by viewModel.examUpdatesEnabled.collectAsStateWithLifecycle()
    val assignmentUpdates by viewModel.assignmentUpdatesEnabled.collectAsStateWithLifecycle()
    val studyUpdates by viewModel.studyMaterialUpdatesEnabled.collectAsStateWithLifecycle()
    val classReminders by viewModel.classRemindersEnabled.collectAsStateWithLifecycle()
    val assignmentReminders by viewModel.assignmentRemindersEnabled.collectAsStateWithLifecycle()
    val examReminders by viewModel.examRemindersEnabled.collectAsStateWithLifecycle()
    val eventReminders by viewModel.eventRemindersEnabled.collectAsStateWithLifecycle()
    var showSignOut by rememberSaveable { mutableStateOf(false) }
    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    var editedName by rememberSaveable { mutableStateOf(profile.name) }
    var editedCampus by rememberSaveable { mutableStateOf(profile.collegeName) }
    var editedCourseId by rememberSaveable { mutableStateOf(profile.courseId) }
    var editedCourseName by rememberSaveable { mutableStateOf(profile.courseName) }
    var editedSemester by rememberSaveable { mutableStateOf(profile.semester.toString()) }
    var editedSection by rememberSaveable { mutableStateOf(profile.section) }
    val context = LocalContext.current
    var systemNotificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .c1ScreenBackground()
                .padding(horizontal = C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(
                            stringResource(R.string.hub_settings_title),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            stringResource(R.string.settings_header_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    C1SurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.lg),
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                        ) {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    profile.name.ifBlank { stringResource(R.string.settings_student_fallback) },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    profile.email.ifBlank { stringResource(R.string.settings_account_unavailable) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                                )
                                Text(
                                    profile.role.name.replace("_", " "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        C1Button(
                            text = stringResource(R.string.settings_edit_profile),
                            onClick = {
                                editedName = profile.name
                                editedCampus = profile.collegeName
                                editedCourseId = profile.courseId
                                editedCourseName = profile.courseName
                                editedSemester = profile.semester.toString()
                                editedSection = profile.section
                                showEditProfile = true
                            },
                            intent = C1ButtonIntent.GHOST
                        )
                    }
                }
            }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.lg)) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_dark_theme),
                        subtitle = stringResource(R.string.settings_dark_theme_hint),
                        icon = if (darkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                        checked = darkTheme,
                        onCheckedChange = { viewModel.setDarkThemeEnabled(it) }
                    )
                    Spacer(Modifier.height(C1Spacing.md))
                    SettingsChoiceRow(
                        title = stringResource(R.string.settings_language_title),
                        subtitle = stringResource(R.string.settings_language_subtitle),
                        options = listOf("en" to stringResource(R.string.settings_language_english), "hi" to stringResource(R.string.settings_language_hindi)),
                        selected = language,
                        onSelect = { viewModel.setLanguage(it) }
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    C1SectionHeader(title = stringResource(R.string.settings_notifications_title), subtitle = stringResource(R.string.settings_notifications_subtitle))
                    Text(stringResource(R.string.settings_notifications_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                    SettingsSwitchRow(stringResource(R.string.settings_all_notifications), stringResource(R.string.settings_all_notifications_hint), Icons.Default.Notifications, notifications) {
                        viewModel.setNotificationsEnabled(it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_announcements), stringResource(R.string.settings_announcements_hint), Icons.Default.Campaign, announcements, notifications) {
                        viewModel.setNotificationCategory("announcement", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_notices), stringResource(R.string.settings_notices_hint), Icons.Default.School, notices, notifications) {
                        viewModel.setNotificationCategory("notice", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_exam_updates), stringResource(R.string.settings_exam_updates_hint), Icons.Default.Shield, examUpdates, notifications) {
                        viewModel.setNotificationCategory("exam", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_assignment_updates), stringResource(R.string.settings_assignment_updates_hint), Icons.Default.Assignment, assignmentUpdates, notifications) {
                        viewModel.setNotificationCategory("assignment", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_study_material), stringResource(R.string.settings_study_material_hint), Icons.Default.Info, studyUpdates, notifications) {
                        viewModel.setNotificationCategory("study_material", it)
                    }
                    SettingsActionRow(
                        title = if (systemNotificationsEnabled) stringResource(R.string.settings_popups_enabled) else stringResource(R.string.settings_popups_disabled),
                        subtitle = if (systemNotificationsEnabled) {
                            stringResource(R.string.settings_popups_enabled_hint)
                        } else {
                            stringResource(R.string.settings_popups_disabled_hint)
                        },
                        icon = Icons.Default.Notifications,
                        onClick = {
                            val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        },
                        danger = !systemNotificationsEnabled
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    C1SectionHeader(title = stringResource(R.string.settings_reminders_title), subtitle = stringResource(R.string.settings_reminders_subtitle))
                    Text(stringResource(R.string.settings_reminders_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                    SettingsSwitchRow(stringResource(R.string.settings_classes_title), stringResource(R.string.settings_classes_hint), Icons.Default.Schedule, classReminders, notifications) {
                        viewModel.setLocalReminder("class", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_deadlines_title), stringResource(R.string.settings_deadlines_hint), Icons.Default.Assignment, assignmentReminders, notifications) {
                        viewModel.setLocalReminder("assignment", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_exams_title), stringResource(R.string.settings_exams_hint), Icons.Default.School, examReminders, notifications) {
                        viewModel.setLocalReminder("exam", it)
                    }
                    SettingsSwitchRow(stringResource(R.string.settings_events_title), stringResource(R.string.settings_events_hint), Icons.Default.Event, eventReminders, notifications) {
                        viewModel.setLocalReminder("event", it)
                    }
                }
            }
            item { C1SectionHeader(title = stringResource(R.string.settings_updates_title), subtitle = stringResource(R.string.settings_updates_subtitle)) }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_download_title),
                        subtitle = stringResource(R.string.settings_download_hint),
                        icon = Icons.Default.Info,
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/vibhansh0406/HNBGU_app/releases/latest")
                            )
                            context.startActivity(Intent.createChooser(intent, context.getString(R.string.settings_open_releases)))
                        }
                    )
                }
            }
            item { C1SectionHeader(title = stringResource(R.string.settings_privacy_title), subtitle = stringResource(R.string.settings_privacy_subtitle)) }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_feedback_title),
                        subtitle = stringResource(R.string.settings_feedback_hint),
                        icon = Icons.Default.Info,
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "CampusOne feedback")
                                putExtra(Intent.EXTRA_TEXT, "CampusOne " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\\n\\nFeedback:\\n")
                            }
                            context.startActivity(Intent.createChooser(intent, context.getString(R.string.settings_feedback_title)))
                        }
                    )
                    SettingsActionRow(stringResource(R.string.settings_privacy_policy), stringResource(R.string.settings_privacy_policy_hint), Icons.Default.PrivacyTip, onOpenPrivacy)
                }
            }
            item { C1SectionHeader(title = stringResource(R.string.settings_account_title), subtitle = stringResource(R.string.settings_account_subtitle)) }
            item {
                C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                    SettingsActionRow(stringResource(R.string.settings_sign_out_title), stringResource(R.string.settings_sign_out_hint), Icons.Default.Logout, { showSignOut = true }, danger = true)
                }
            }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(C1Spacing.xs))
                    Text("CampusOne", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.settings_made_for_campus), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Spacer(Modifier.height(C1Spacing.xl)) }
        }

    if (showEditProfile) {
        val courseOptions = (HnbguAcademicCatalog.courses + (profile.courseId to profile.courseName))
            .distinctBy { it.first }
        C1Dialog(
            title = stringResource(R.string.settings_edit_profile),
            onDismiss = { showEditProfile = false },
            confirmLabel = stringResource(R.string.settings_save_changes),
            onConfirm = {
                onSaveProfile(
                    profile.copy(
                        name = editedName.trim(),
                        collegeName = editedCampus,
                        courseId = editedCourseId,
                        courseName = editedCourseName,
                        semester = editedSemester.toIntOrNull() ?: profile.semester,
                        section = editedSection
                    )
                )
                showEditProfile = false
            },
            confirmEnabled = editedName.isNotBlank() && editedCourseId.isNotBlank(),
            dismissLabel = stringResource(R.string.action_cancel),
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Text(
                        stringResource(R.string.settings_edit_profile_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    C1TextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = stringResource(R.string.settings_full_name),
                        modifier = Modifier.fillMaxWidth()
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.settings_campus),
                        selectedValue = editedCampus,
                        options = HnbguAcademicCatalog.campuses.map { it to it },
                        onSelected = { editedCampus = it }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.settings_course),
                        selectedValue = editedCourseId,
                        options = courseOptions,
                        onSelected = { id ->
                            editedCourseId = id
                            editedCourseName = courseOptions.firstOrNull { it.first == id }?.second.orEmpty()
                        }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.settings_semester),
                        selectedValue = editedSemester,
                        options = (1..8).map { it.toString() to context.getString(R.string.settings_semester_value, it) },
                        onSelected = { editedSemester = it }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.settings_section),
                        selectedValue = editedSection,
                        options = listOf("A", "B", "C").map { it to context.getString(R.string.settings_section_value, it) },
                        onSelected = { editedSection = it }
                    )
                }
            }
        )
    }

    if (showSignOut) {
        C1Dialog(
            title = stringResource(R.string.settings_sign_out_confirm_title),
            onDismiss = { showSignOut = false },
            confirmLabel = stringResource(R.string.settings_sign_out_title),
            onConfirm = {
                showSignOut = false
                onSignOut()
            },
            dismissLabel = stringResource(R.string.action_cancel),
            dismissOnClickOutside = false,
            content = {
                Text(stringResource(R.string.settings_sign_out_body))
            }
        )
    }
}

@Composable
private fun ProfileDropdownField(
    label: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedValue }?.second ?: selectedValue
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(modifier = Modifier.fillMaxWidth()) {
            C1Button(
                text = selectedLabel,
                onClick = { expanded = true },
                intent = C1ButtonIntent.OUTLINED,
                modifier = Modifier.fillMaxWidth()
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (value, optionLabel) ->
                    DropdownMenuItem(
                        text = { Text(optionLabel) },
                        onClick = {
                            onSelected(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsChoiceRow(
    title: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            options.forEach { (value, label) ->
                FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    danger: Boolean = false
) {
    C1ListRow(
        title = title,
        subtitle = subtitle,
        leading = {
            Icon(icon, contentDescription = null, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
        },
        onClick = onClick
    )
}

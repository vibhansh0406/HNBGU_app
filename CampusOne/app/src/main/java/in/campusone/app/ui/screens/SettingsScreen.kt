package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.motion.toggleSquash
import `in`.campusone.app.ui.motion.sectionChange
import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.c1ScreenBackground
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.BuildConfig
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1SegmentedButton
import `in`.campusone.app.ui.components.C1SegmentedButtonColors
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.LocalWindowSize
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.motion.c1PopupOrigin
import `in`.campusone.app.ui.theme.C1Spacing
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
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        systemNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    var requestedNotificationPermission by rememberSaveable { mutableStateOf(false) }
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
    val roleLabel = stringResource(
        when (profile.role) {
            UserRole.STUDENT -> R.string.role_student
            UserRole.CR -> R.string.role_cr
            UserRole.MODERATOR -> R.string.role_moderator
            UserRole.ADMIN -> R.string.role_admin
        }
    )

    val pageInset = C1Spacing.pagePadding(LocalWindowSize.current)
    var page by rememberSaveable { mutableStateOf(0) }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        PageSwitch(listOf(stringResource(R.string.river_account), stringResource(R.string.river_alerts),
            stringResource(R.string.river_about)), page, Modifier.widthIn(max = 720.dp).padding(horizontal = pageInset)) {
            scroll.requestScrollToItem(0)
            page = it
        }
        LazyColumn(state = scroll, modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().sectionChange(page).padding(horizontal = pageInset),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
            if (page == 0) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        Text(
                            stringResource(R.string.settings_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        C1SurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.lg),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                            ) {
                                Icon(
                                    Icons.Default.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(32.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        profile.name.ifBlank { stringResource(R.string.settings_default_student_name) },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        profile.email.ifBlank { stringResource(R.string.settings_account_unavailable) },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        roleLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    editedName = profile.name
                                    editedCampus = profile.collegeName
                                    editedCourseId = profile.courseId
                                    editedCourseName = profile.courseName
                                    editedSemester = profile.semester.toString()
                                    editedSection = profile.section
                                    showEditProfile = true
                                }
                            ) {
                                Text(stringResource(R.string.settings_edit_profile), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                item {
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.lg)) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_dark_theme),
                            subtitle = stringResource(R.string.settings_dark_theme_summary),
                            icon = if (`in`.campusone.app.ui.theme.LocalNightMode.current)
                                Icons.Default.LightMode else Icons.Default.DarkMode,
                            checked = `in`.campusone.app.ui.theme.LocalNightMode.current,
                            onCheckedChange = viewModel::setDarkMode
                        )
                        SettingsChoiceRow(
                            title = stringResource(R.string.settings_language),
                            subtitle = stringResource(R.string.settings_language_summary),
                            options = listOf("en" to "English", "hi" to "हिन्दी"),
                            selected = language,
                            onSelect = { viewModel.setLanguage(it) }
                        )
                    }
                }
                item { C1SectionHeader(title = stringResource(R.string.settings_account_title), subtitle = stringResource(R.string.settings_account_subtitle)) }
                item {
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsActionRow(stringResource(R.string.settings_sign_out), stringResource(R.string.settings_sign_out_summary), Icons.Default.Logout, { showSignOut = true }, danger = true)
                    }
                }
            } else if (page == 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        C1SectionHeader(title = stringResource(R.string.settings_notifications_title), subtitle = stringResource(R.string.settings_notifications_subtitle))
                    }
                }
                item {
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsSwitchRow(stringResource(R.string.settings_all_notifications), stringResource(R.string.settings_all_notifications_summary), Icons.Default.Notifications, notifications) {
                            viewModel.setNotificationsEnabled(it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_college_announcements), stringResource(R.string.settings_college_announcements_summary), Icons.Default.Campaign, announcements, notifications) {
                            viewModel.setNotificationCategory("announcement", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_section_notices), stringResource(R.string.settings_section_notices_summary), Icons.Default.School, notices, notifications) {
                            viewModel.setNotificationCategory("notice", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_exam_updates), stringResource(R.string.settings_exam_updates_summary), Icons.Default.Shield, examUpdates, notifications) {
                            viewModel.setNotificationCategory("exam", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_assignment_updates), stringResource(R.string.settings_assignment_updates_summary), Icons.Default.Assignment, assignmentUpdates, notifications) {
                            viewModel.setNotificationCategory("assignment", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_study_material), stringResource(R.string.settings_study_material_summary), Icons.Default.Info, studyUpdates, notifications) {
                            viewModel.setNotificationCategory("study_material", it)
                        }
                        SettingsActionRow(
                            title = stringResource(if (systemNotificationsEnabled) R.string.settings_popup_enabled else R.string.settings_popup_enable),
                            subtitle = stringResource(
                                if (systemNotificationsEnabled) {
                                    R.string.settings_popup_enabled_summary
                                } else {
                                    R.string.settings_popup_disabled_summary
                                }
                            ),
                            icon = Icons.Default.Notifications,
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 && !requestedNotificationPermission &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    requestedNotificationPermission = true
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            danger = !systemNotificationsEnabled
                        )
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        C1SectionHeader(title = stringResource(R.string.settings_reminders_title), subtitle = stringResource(R.string.settings_reminders_subtitle))
                    }
                }
                item {
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsSwitchRow(stringResource(R.string.settings_upcoming_classes), stringResource(R.string.settings_upcoming_classes_summary), Icons.Default.Schedule, classReminders, notifications) {
                            viewModel.setLocalReminder("class", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_assignment_deadlines), stringResource(R.string.settings_assignment_deadlines_summary), Icons.Default.Assignment, assignmentReminders, notifications) {
                            viewModel.setLocalReminder("assignment", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_exams), stringResource(R.string.settings_exams_summary), Icons.Default.School, examReminders, notifications) {
                            viewModel.setLocalReminder("exam", it)
                        }
                        SettingsSwitchRow(stringResource(R.string.settings_campus_events), stringResource(R.string.settings_campus_events_summary), Icons.Default.Event, eventReminders, notifications) {
                            viewModel.setLocalReminder("event", it)
                        }
                    }
                }
            } else {
                item { C1SectionHeader(title = stringResource(R.string.settings_app_updates_title), subtitle = stringResource(R.string.settings_app_updates_subtitle)) }
                item {
                    val openReleasesTitle = stringResource(R.string.settings_open_releases)
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_download_latest),
                            subtitle = stringResource(R.string.settings_download_latest_summary),
                            icon = Icons.Default.Info,
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/vibhansh0406/HNBGU_app/releases/latest")
                                )
                                context.startActivity(Intent.createChooser(intent, openReleasesTitle))
                            }
                        )
                    }
                }
                item { C1SectionHeader(title = stringResource(R.string.settings_web_title)) }
                item {
                    val websiteUrl = stringResource(R.string.url_official_website)
                    val joinUrl = stringResource(R.string.url_early_access_form)
                    val reviewUrl = stringResource(R.string.url_app_review_form)
                    val statusUrl = stringResource(R.string.url_system_status)
                    val instagramUrl = stringResource(R.string.url_instagram)
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_web_main),
                            subtitle = stringResource(R.string.settings_web_main_hint),
                            icon = Icons.Default.Language,
                            onClick = { openWebLink(context, websiteUrl) }
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.settings_web_join),
                            subtitle = stringResource(R.string.settings_web_join_hint),
                            icon = Icons.Default.PersonAdd,
                            onClick = { openWebLink(context, joinUrl) }
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.settings_web_review),
                            subtitle = stringResource(R.string.settings_web_review_hint),
                            icon = Icons.Default.Star,
                            onClick = { openWebLink(context, reviewUrl) }
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.settings_web_status),
                            subtitle = stringResource(R.string.settings_web_status_hint),
                            icon = Icons.Default.MonitorHeart,
                            onClick = { openWebLink(context, statusUrl) }
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.settings_web_instagram),
                            subtitle = stringResource(R.string.settings_web_instagram_hint),
                            icon = Icons.Default.CameraAlt,
                            onClick = { openWebLink(context, instagramUrl) }
                        )
                    }
                }
                item { C1SectionHeader(title = stringResource(R.string.settings_privacy_support_title), subtitle = stringResource(R.string.settings_privacy_support_subtitle)) }
                item {
                    val supportEmail = stringResource(R.string.support_email)
                    val feedbackTitle = stringResource(R.string.settings_feedback_title)
                    val feedbackSubject = stringResource(R.string.settings_feedback_subject)
                    val feedbackBody = stringResource(R.string.settings_feedback_body, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(C1Spacing.md)) {
                        SettingsActionRow(
                            title = feedbackTitle,
                            subtitle = stringResource(R.string.settings_feedback_summary, supportEmail),
                            icon = Icons.Default.Email,
                            onClick = { openSupportEmail(context, supportEmail, feedbackSubject, feedbackBody) }
                        )
                        SettingsActionRow(stringResource(R.string.settings_privacy_policy), stringResource(R.string.settings_privacy_policy_summary), Icons.Default.PrivacyTip, onOpenPrivacy)
                    }
                }
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(C1Spacing.xl)) }
        }
    }

    if (showEditProfile) {
        val courseOptions = (HnbguAcademicCatalog.courses + (profile.courseId to profile.courseName))
            .distinctBy { it.first }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text(stringResource(R.string.settings_edit_profile)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Text(
                        stringResource(R.string.settings_edit_profile_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    C1TextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = stringResource(R.string.profile_name),
                        modifier = Modifier.fillMaxWidth()
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.profile_college),
                        selectedValue = editedCampus,
                        options = HnbguAcademicCatalog.campuses.map { it to it },
                        onSelected = { editedCampus = it }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.profile_course),
                        selectedValue = editedCourseId,
                        options = courseOptions,
                        onSelected = { id ->
                            editedCourseId = id
                            editedCourseName = courseOptions.firstOrNull { it.first == id }?.second.orEmpty()
                        }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.profile_semester),
                        selectedValue = editedSemester,
                        options = (1..8).map { it.toString() to stringResource(R.string.settings_semester_option, it) },
                        onSelected = { editedSemester = it }
                    )
                    ProfileDropdownField(
                        label = stringResource(R.string.profile_section),
                        selectedValue = editedSection,
                        options = listOf("A", "B", "C").map { it to stringResource(R.string.settings_section_option, it) },
                        onSelected = { editedSection = it }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editedName.isNotBlank() && editedCourseId.isNotBlank(),
                    onClick = {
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
                    }
                ) { Text(stringResource(R.string.profile_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showSignOut) {
        val signOutTitle = stringResource(R.string.settings_sign_out_title)
        val signOutLabel = stringResource(R.string.settings_sign_out)
        val cancelLabel = stringResource(R.string.action_cancel)
        val signOutMessage = stringResource(R.string.settings_sign_out_message)
        C1Dialog(
            title = signOutTitle,
            onDismiss = { showSignOut = false },
            confirmLabel = signOutLabel,
            onConfirm = {
                showSignOut = false
                onSignOut()
            },
            confirmIntent = C1ButtonIntent.DANGER,
            dismissLabel = cancelLabel,
            confirmHoldMillis = 700,
            content = {
                Text(signOutMessage)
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
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = C1Height.touch).c1FocusRing(C1Radius.pill)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selectedLabel, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.settings_change))
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.c1PopupOrigin()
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
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        C1SegmentedButton(
            selected = options.indexOfFirst { it.first == selected },
            onSelectionChange = { onSelect(options[it].first) },
            labels = options.map { it.second },
            colors = C1SegmentedButtonColors(
                MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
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
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) {}
            .c1FocusRing(C1Radius.md)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        val scheme = MaterialTheme.colorScheme
        androidx.compose.animation.Crossfade(icon,
            animationSpec = androidx.compose.animation.core.tween(
                if (`in`.campusone.app.ui.motion.LocalReducedMotion.current) 0 else 160
            ), label = "settingIcon") { glyph ->
            Icon(glyph, null, tint = if (enabled) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp).toggleSquash(checked))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.toggleSquash(checked))
    }
}

/** Opens an external web link in the browser; failures are silent (no crash path). */
private fun openWebLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        )
    }
}

/** Opens the user's email app addressed to the public support inbox; failures are silent (no crash path). */
private fun openSupportEmail(
    context: android.content.Context,
    email: String,
    subject: String,
    body: String
) {
    runCatching {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(intent)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) {}
            .c1FocusRing(C1Radius.md)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = C1Spacing.xs, vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

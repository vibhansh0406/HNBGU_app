package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AppNotification
import `in`.campusone.app.domain.model.CommunityCategory
import `in`.campusone.app.domain.model.CommunityComment
import `in`.campusone.app.domain.model.CommunityPost
import `in`.campusone.app.domain.model.CommunitySort
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1LoadingState
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import androidx.compose.foundation.layout.PaddingValues
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CommunityMode
import `in`.campusone.app.ui.viewmodel.CommunityUiState
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudentProfileScreen(
    uiState: CoreUiState,
    avatarUrl: String? = null,
    onBack: () -> Unit,
    onSaveProfile: (UserProfile) -> Unit
) {
    val profile = uiState.profile
    var name by remember(profile.uid) { mutableStateOf(profile.name) }
    var campus by remember(profile.uid) { mutableStateOf(profile.collegeName) }
    var courseId by remember(profile.uid) { mutableStateOf(profile.courseId) }
    var courseName by remember(profile.uid) { mutableStateOf(profile.courseName) }
    var semester by remember(profile.uid) { mutableStateOf(profile.semester.toString()) }
    var section by remember(profile.uid) { mutableStateOf(profile.section) }

    val courseOptions = (HnbguAcademicCatalog.courses + (profile.courseId to profile.courseName))
        .distinctBy { it.first }
    val hasChanges = name.trim() != profile.name ||
        campus != profile.collegeName ||
        courseId != profile.courseId ||
        semester.toIntOrNull() != profile.semester ||
        section != profile.section

    Column(
        modifier = Modifier
            .fillMaxSize()
            
            .verticalScroll(rememberScrollState())
            .widthIn(max = 720.dp)
            .padding(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        FlagshipSubHeader(
            title = stringResource(R.string.profile_title),
            onBack = onBack,
            subtitle = stringResource(R.string.profile_academic_subtitle)
        )
        C1SurfaceCard(containerColor = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(C1Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                C1Avatar(
                    name = profile.name,
                    size = 56.dp,
                    imageUrl = avatarUrl,
                    fontSize = 24
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    Text(profile.name.ifBlank { stringResource(R.string.profile_default_name) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    C1StatusChip(
                        text = profile.role.name.lowercase().replaceFirstChar { it.uppercase() },
                        tone = if (profile.role == UserRole.STUDENT) C1Tone.NEUTRAL else C1Tone.SUCCESS
                    )
                }
            }
        }

        C1SectionHeader(
            title = stringResource(R.string.profile_academic_title),
            subtitle = stringResource(R.string.profile_academic_note)
        )
        C1TextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.profile_name),
            modifier = Modifier.fillMaxWidth()
        )
        StudentProfileDropdownField(
            label = stringResource(R.string.profile_campus),
            selectedValue = campus,
            options = HnbguAcademicCatalog.campuses.map { it to it },
            onSelected = { campus = it }
        )
        StudentProfileDropdownField(
            label = stringResource(R.string.profile_course),
            selectedValue = courseId,
            options = courseOptions,
            onSelected = { id ->
                courseId = id
                courseName = courseOptions.firstOrNull { it.first == id }?.second.orEmpty()
            }
        )
        Text(
            stringResource(R.string.profile_semester),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            items((1..8).toList(), key = { it }) { value ->
                FilterChip(
                    selected = semester == value.toString(),
                    onClick = { semester = value.toString() },
                    label = { Text(stringResource(R.string.profile_sem_short, value)) }
                )
            }
        }
        StudentProfileDropdownField(
            label = stringResource(R.string.profile_section),
            selectedValue = section,
            options = listOf("A", "B", "C").map { letter -> letter to stringResource(R.string.profile_section) + " " + letter },
            onSelected = { section = it }
        )
        C1Button(
            text = stringResource(R.string.profile_save),
            onClick = {
                onSaveProfile(
                    profile.copy(
                        name = name.trim(),
                        collegeName = campus,
                        courseId = courseId,
                        courseName = courseName,
                        semester = semester.toIntOrNull() ?: profile.semester,
                        section = section
                    )
                )
            },
            enabled = hasChanges && name.isNotBlank() && courseId.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        C1SurfaceCard(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = "Your email and access role are managed by your signed-in account. This form only updates your name and academic details.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(C1Spacing.md)
            )
        }
    }
}

@Composable
private fun StudentProfileDropdownField(
    label: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
private fun ProfileDetailRow(label: String, value: String) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

internal fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(millis))
}
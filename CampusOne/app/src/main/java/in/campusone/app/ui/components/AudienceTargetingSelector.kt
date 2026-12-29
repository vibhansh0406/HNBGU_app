package `in`.campusone.app.ui.components

import `in`.campusone.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.HnbguAcademicCatalog

/**
 * Reusable cascading audience selector. The same component is intended for
 * every staff publishing flow; callers own and persist the returned target.
 */
@Composable
fun AudienceTargetingSelector(
    value: AudienceTarget,
    onValueChange: (AudienceTarget) -> Unit,
    modifier: Modifier = Modifier,
    lockedCampus: String? = null,
    lockedCourseId: String? = null
) {
    val moderatorLocked = lockedCampus != null && !lockedCourseId.isNullOrBlank()
    val lockedCourseLabel = HnbguAcademicCatalog.courses.firstOrNull { it.first == lockedCourseId }?.second ?: lockedCourseId.orEmpty()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.audience_title), style = MaterialTheme.typography.titleSmall)
        if (moderatorLocked) {
            Text(stringResource(R.string.audience_moderator_scope), style = MaterialTheme.typography.labelLarge)
            Text(
                stringResource(R.string.audience_moderator_scope_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AudienceCheckRow(
                label = stringResource(R.string.audience_locked_campus, lockedCampus.orEmpty()),
                checked = true,
                onCheckedChange = {},
                enabled = false
            )
            AudienceCheckRow(
                label = stringResource(R.string.audience_locked_course, lockedCourseLabel),
                checked = true,
                onCheckedChange = {},
                enabled = false
            )
            Text(stringResource(R.string.audience_semester), style = MaterialTheme.typography.labelLarge)
            MultiAudienceOptions(
                allLabel = stringResource(R.string.audience_all_semesters),
                options = (1..8).map { it.toString() to stringResource(R.string.audience_semester_option, it) },
                allSelected = value.allSemesters,
                selected = value.semesters.map(Int::toString),
                onAllChange = { all ->
                    onValueChange(value.copy(
                        isEntireUniversity = false,
                        allCampuses = false,
                        campuses = listOf(lockedCampus.orEmpty()),
                        allCourses = false,
                        courseIds = listOf(lockedCourseId.orEmpty()),
                        allSemesters = all,
                        semesters = if (all) emptyList() else value.semesters
                    ))
                },
                onSelectionChange = { selected ->
                    onValueChange(value.copy(
                        isEntireUniversity = false,
                        allCampuses = false,
                        campuses = listOf(lockedCampus.orEmpty()),
                        allCourses = false,
                        courseIds = listOf(lockedCourseId.orEmpty()),
                        allSemesters = false,
                        semesters = selected.mapNotNull(String::toIntOrNull),
                        allSections = false,
                        sections = emptyList()
                    ))
                }
            )
            if (value.allSemesters || value.semesters.isNotEmpty()) {
                Text(stringResource(R.string.audience_section), style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = stringResource(R.string.audience_all_sections),
                    options = listOf("A" to stringResource(R.string.audience_section_option, "A"), "B" to stringResource(R.string.audience_section_option, "B"), "C" to stringResource(R.string.audience_section_option, "C")),
                    allSelected = value.allSections,
                    selected = value.sections,
                    onAllChange = { all ->
                        onValueChange(value.copy(
                            isEntireUniversity = false,
                            allCampuses = false,
                            campuses = listOf(lockedCampus.orEmpty()),
                            allCourses = false,
                            courseIds = listOf(lockedCourseId.orEmpty()),
                            allSections = all,
                            sections = if (all) emptyList() else value.sections
                        ))
                    },
                    onSelectionChange = { selected ->
                        onValueChange(value.copy(
                            isEntireUniversity = false,
                            allCampuses = false,
                            campuses = listOf(lockedCampus.orEmpty()),
                            allCourses = false,
                            courseIds = listOf(lockedCourseId.orEmpty()),
                            allSections = false,
                            sections = selected
                        ))
                    }
                )
            }
        } else {
            AudienceCheckRow(
                label = stringResource(R.string.audience_entire_university),
                checked = value.isEntireUniversity,
                onCheckedChange = { checked ->
                    onValueChange(if (checked) AudienceTarget(isEntireUniversity = true) else AudienceTarget())
                }
            )
        }
        if (!value.isEntireUniversity && !moderatorLocked) {
            Text(stringResource(R.string.audience_campus), style = MaterialTheme.typography.labelLarge)
            MultiAudienceOptions(
                allLabel = stringResource(R.string.audience_all_campuses),
                options = HnbguAcademicCatalog.campuses.map { it to it },
                allSelected = value.allCampuses,
                selected = value.campuses,
                onAllChange = { all ->
                    onValueChange(value.copy(allCampuses = all, campuses = if (all) emptyList() else value.campuses))
                },
                onSelectionChange = { selected ->
                    onValueChange(value.copy(allCampuses = false, campuses = selected, allCourses = false, courseIds = emptyList(), allSemesters = false, semesters = emptyList(), allSections = false, sections = emptyList()))
                }
            )

            if (value.allCampuses || value.campuses.isNotEmpty()) {
                Text(stringResource(R.string.audience_course), style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = stringResource(R.string.audience_all_courses),
                    options = HnbguAcademicCatalog.courses.map { it.first to it.second },
                    allSelected = value.allCourses,
                    selected = value.courseIds,
                    onAllChange = { all ->
                        onValueChange(value.copy(allCourses = all, courseIds = if (all) emptyList() else value.courseIds))
                    },
                    onSelectionChange = { selected ->
                        onValueChange(value.copy(allCourses = false, courseIds = selected, allSemesters = false, semesters = emptyList(), allSections = false, sections = emptyList()))
                    }
                )
            }

            if (value.allCourses || value.courseIds.isNotEmpty()) {
                Text(stringResource(R.string.audience_semester), style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = stringResource(R.string.audience_all_semesters),
                    options = (1..8).map { it.toString() to stringResource(R.string.audience_semester_option, it) },
                    allSelected = value.allSemesters,
                    selected = value.semesters.map(Int::toString),
                    onAllChange = { all ->
                        onValueChange(value.copy(allSemesters = all, semesters = if (all) emptyList() else value.semesters))
                    },
                    onSelectionChange = { selected ->
                        onValueChange(value.copy(allSemesters = false, semesters = selected.mapNotNull(String::toIntOrNull), allSections = false, sections = emptyList()))
                    }
                )
            }

            if (value.allSemesters || value.semesters.isNotEmpty()) {
                Text(stringResource(R.string.audience_section), style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = stringResource(R.string.audience_all_sections),
                    options = listOf("A" to stringResource(R.string.audience_section_option, "A"), "B" to stringResource(R.string.audience_section_option, "B"), "C" to stringResource(R.string.audience_section_option, "C")),
                    allSelected = value.allSections,
                    selected = value.sections,
                    onAllChange = { all ->
                        onValueChange(value.copy(allSections = all, sections = if (all) emptyList() else value.sections))
                    },
                    onSelectionChange = { selected ->
                        onValueChange(value.copy(allSections = false, sections = selected))
                    }
                )
            }
        }
    }
}

@Composable
private fun <T> MultiAudienceOptions(
    allLabel: String,
    options: List<Pair<T, String>>,
    allSelected: Boolean,
    selected: List<T>,
    onAllChange: (Boolean) -> Unit,
    onSelectionChange: (List<T>) -> Unit
) {
    AudienceCheckRow(allLabel, allSelected, onAllChange)
    val search = rememberSaveable(allLabel) { mutableStateOf("") }
    val expanded = rememberSaveable(allLabel) { mutableStateOf(false) }
    val longList = options.size > 8
    if (longList) {
        androidx.compose.material3.OutlinedTextField(
            value = search.value, onValueChange = { search.value = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.river_find_course)) })
    }
    val results = if (!longList || search.value.isBlank()) options else options.filter {
        it.second.contains(search.value.trim(), true) || it.first.toString().contains(search.value.trim(), true)
    }
    val visible = if (longList && !expanded.value) results.take(4) else results
    visible.forEach { (key, label) ->
        AudienceCheckRow(
            label = label,
            checked = allSelected || key in selected,
            onCheckedChange = { checked ->
                val next = when {
                    allSelected && !checked -> options.map { it.first }.filterNot { it == key }
                    checked -> selected + key
                    else -> selected.filterNot { it == key }
                }
                onSelectionChange(next.distinct())
            },
            indent = true
        )
    }
    if (longList && results.size > 4) {
        androidx.compose.material3.TextButton(onClick = { expanded.value = !expanded.value }) {
            Text(if (expanded.value) stringResource(R.string.river_collapse)
                else stringResource(R.string.river_show_courses, results.size))
        }
    }
    if (longList && results.isEmpty()) {
        Text(stringResource(R.string.river_no_course), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AudienceCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    indent: Boolean = false,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(start = if (indent) 16.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

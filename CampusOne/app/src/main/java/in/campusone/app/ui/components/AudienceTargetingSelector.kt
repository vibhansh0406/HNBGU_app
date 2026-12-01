package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        Text("Who should receive this?", style = MaterialTheme.typography.titleSmall)
        if (moderatorLocked) {
            Text("Moderator access scope", style = MaterialTheme.typography.labelLarge)
            Text(
                "Campus and Course are assigned by Admin. You can select multiple semesters and sections within this scope.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AudienceCheckRow(
                label = "Campus • ${lockedCampus.orEmpty()}",
                checked = true,
                onCheckedChange = {},
                enabled = false
            )
            AudienceCheckRow(
                label = "Course • $lockedCourseLabel",
                checked = true,
                onCheckedChange = {},
                enabled = false
            )
            Text("Semester", style = MaterialTheme.typography.labelLarge)
            MultiAudienceOptions(
                allLabel = "All semesters",
                options = (1..8).map { it.toString() to "Semester $it" },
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
                Text("Section", style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = "All sections",
                    options = listOf("A" to "Section A", "B" to "Section B", "C" to "Section C"),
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
                label = "Entire HNBGU",
                checked = value.isEntireUniversity,
                onCheckedChange = { checked ->
                    onValueChange(if (checked) AudienceTarget(isEntireUniversity = true) else AudienceTarget())
                }
            )
        }
        if (!value.isEntireUniversity && !moderatorLocked) {
            Text("Campus", style = MaterialTheme.typography.labelLarge)
            MultiAudienceOptions(
                allLabel = "All campuses",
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
                Text("Course", style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = "All courses",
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
                Text("Semester", style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = "All semesters",
                    options = (1..8).map { it.toString() to "Semester $it" },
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
                Text("Section", style = MaterialTheme.typography.labelLarge)
                MultiAudienceOptions(
                    allLabel = "All sections",
                    options = listOf("A" to "Section A", "B" to "Section B", "C" to "Section C"),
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
    options.forEach { (key, label) ->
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
        modifier = Modifier.fillMaxWidth().padding(start = if (indent) 18.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

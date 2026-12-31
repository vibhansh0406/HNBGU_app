package `in`.campusone.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import `in`.campusone.app.R
import `in`.campusone.app.domain.academic.AcademicEnrolmentAnswers
import `in`.campusone.app.domain.academic.AcademicRegistrationData
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing

private data class AcademicOption(val id: String, val label: String, val note: String = "")

@Composable
internal fun AcademicEnrolmentFields(
    data: AcademicRegistrationData,
    answers: AcademicEnrolmentAnswers,
    enabled: Boolean,
    includeScope: Boolean = true,
    onChange: (AcademicEnrolmentAnswers) -> Unit
) {
    val catalogue = data.catalogue
    val programme = catalogue.programme(answers.programmeId)
    val flexible = programme?.model == "MODEL_A_FYUP_FLEXIBLE"
    val campusUnknown = stringResource(R.string.academic_campus_unverified)
    val campusShared = stringResource(R.string.academic_campus_shared)
    val campusOptions = catalogue.physicalCampuses.map { AcademicOption(it.id, it.name) }
    val offerings = catalogue.termOfferings(answers.programmeId, answers.cohortId, answers.semester)
    val compulsory = offerings.filter { it.category in setOf("Core-Compulsory", "Lab-Compulsory") }
        .map { it.id }.toSet()

    fun changeScope(next: AcademicEnrolmentAnswers) {
        val required = catalogue.termOfferings(next.programmeId, next.cohortId, next.semester)
            .filter { it.category in setOf("Core-Compulsory", "Lab-Compulsory") }
            .map { it.id }
        onChange(next.copy(offeringIds = required, confirmedSubjects = emptyList()))
    }

    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        if (includeScope) {
        AcademicPicker(R.string.onboarding_select_campus, answers.campusId, campusOptions, enabled) {
            onChange(AcademicEnrolmentAnswers(campusId = it))
        }
        if (campusOptions.none { it.id == answers.campusId }) return@Column

        AcademicPicker(
            R.string.onboarding_programme, answers.programmeId,
            catalogue.campusProgrammes(answers.campusId).map {
                AcademicOption(it.id, it.name, when (it.campusId) {
                    "CAMPUS_SRINAGAR_UNSPECIFIED" -> campusUnknown
                    "CAMPUS_SHARED_BIRLA_CHAURAS" -> campusShared
                    else -> campusOptions.firstOrNull { campus -> campus.id == it.campusId }?.label.orEmpty()
                })
            }, enabled
        ) { onChange(AcademicEnrolmentAnswers(campusId = answers.campusId, programmeId = it)) }
        }
        if (programme == null) return@Column

        AcademicPicker(
            R.string.academic_cohort, answers.cohortId,
            catalogue.cohorts.filter { it.id in programme.cohortIds }.map { AcademicOption(it.id, it.label) }, enabled
        ) { changeScope(answers.copy(cohortId = it)) }
        AcademicPicker(
            R.string.academic_term, answers.termId,
            data.terms.map { AcademicOption(it.id, "${it.start} – ${it.end}") }, enabled
        ) { changeScope(answers.copy(termId = it)) }
        if (includeScope) {
        val year = if (answers.semester > 0) (answers.semester + 1) / 2 else 0
        var displayedYear by rememberSaveable(programme.id, answers.campusId) { mutableStateOf(year) }
        AcademicPicker(R.string.registration_year_label, displayedYear.toString(), (1..((programme.totalSemesters + 1) / 2)).map {
            AcademicOption(it.toString(), stringResource(R.string.registration_year_value, it))
        }, enabled) {
            val nextYear = it.toInt()
            if (nextYear != displayedYear) {
                changeScope(answers.copy(semester = 0))
                displayedYear = nextYear
            }
        }
        // Keep both semester options reachable when switching academic years.
        AcademicPicker(
            R.string.onboarding_semester, answers.semester.toString(),
            (1..programme.totalSemesters).filter { displayedYear == 0 || (it + 1) / 2 == displayedYear }
                .map { AcademicOption(it.toString(), it.toString()) }, enabled
        ) { changeScope(answers.copy(semester = it.toInt())) }
        AcademicPicker(R.string.onboarding_section, answers.section, listOf("A", "B", "C").map { AcademicOption(it, it) }, enabled) {
            onChange(answers.copy(section = it))
        }
        }

        if (flexible) {
            AcademicPicker(R.string.academic_admission_group, answers.admissionGroupId,
                catalogue.admissionGroupsFor(programme.id).map { AcademicOption(it.id, it.name) }, enabled
            ) { onChange(answers.copy(admissionGroupId = it, majorId = "", minorId = "", mdId = "")) }
            AcademicPicker(R.string.academic_major, answers.majorId,
                catalogue.majors(answers.admissionGroupId).map { AcademicOption(it.id, it.name) }, enabled
            ) { onChange(answers.copy(majorId = it, minorId = "", mdId = "")) }
            AcademicPicker(R.string.academic_minor, answers.minorId,
                catalogue.minors(answers.admissionGroupId, answers.majorId).map { AcademicOption(it.id, it.name) }, enabled
            ) { onChange(answers.copy(minorId = it, mdId = "")) }

            val class12 = catalogue.disciplines.flatMap { it.class12Conflicts }.distinct().sorted()
            AcademicPicker(R.string.academic_school_subjects, "", class12.filterNot(answers.class12Subjects::contains)
                .map { AcademicOption(it, it) }, enabled
            ) { onChange(answers.copy(class12Subjects = answers.class12Subjects + it, mdId = "", class12Reviewed = false)) }
            answers.class12Subjects.forEach { subject ->
                AcademicCheckRow(subject, true, enabled) {
                    onChange(answers.copy(class12Subjects = answers.class12Subjects - subject, mdId = "", class12Reviewed = false))
                }
            }
            AcademicCheckRow(stringResource(R.string.academic_school_subjects_confirm), answers.class12Reviewed, enabled) {
                onChange(answers.copy(class12Reviewed = it, mdId = if (it) answers.mdId else ""))
            }
            val studied = answers.class12Subjects.map { it.trim().lowercase() }.toSet()
            AcademicPicker(
                R.string.academic_md_id, answers.mdId,
                catalogue.disciplines.filter {
                    it.id !in setOf(answers.majorId, answers.minorId) &&
                        it.class12Conflicts.none { name -> name.trim().lowercase() in studied }
                }.map { AcademicOption(it.id, it.name) }, enabled && answers.minorId.isNotEmpty() && answers.class12Reviewed
            ) { onChange(answers.copy(mdId = it)) }
        }
        if (programme.id == "PROG_UG_BCOM_FYUP" && answers.semester >= 3) {
            AcademicPicker(R.string.academic_minor, answers.bcomMinorTrack, listOf(
                AcademicOption("ECONOMICS", stringResource(R.string.academic_economics)),
                AcademicOption("ACCOUNTING_AND_FINANCE", stringResource(R.string.academic_accounting_finance))
            ), enabled) { onChange(answers.copy(bcomMinorTrack = it)) }
        }

        if (answers.semester <= 0 || answers.cohortId.isBlank()) return@Column
        Text(stringResource(R.string.academic_papers), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.academic_papers_summary), style = MaterialTheme.typography.bodyMedium)
        offerings.forEach { offering ->
            val required = offering.id in compulsory
            AcademicCheckRow(offering.title, required || offering.id in answers.offeringIds, enabled && !required) { selected ->
                val papers = if (selected) answers.offeringIds + offering.id else answers.offeringIds - offering.id
                onChange(answers.copy(offeringIds = papers.distinct()))
            }
        }
        var subject by rememberSaveable(answers.programmeId, answers.termId, answers.semester) { mutableStateOf("") }
        C1TextField(value = subject, onValueChange = { subject = it.take(100) }, label = stringResource(R.string.academic_manual_subject),
            singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth())
        val cleaned = subject.trim()
        TextButton(
            onClick = { onChange(answers.copy(confirmedSubjects = answers.confirmedSubjects + cleaned)); subject = "" },
            enabled = enabled && cleaned.isNotBlank() && answers.confirmedSubjects.none { it.equals(cleaned, ignoreCase = true) } &&
                answers.offeringIds.size + answers.confirmedSubjects.size < 40
        ) { Text(stringResource(R.string.academic_add_subject)) }
        answers.confirmedSubjects.forEach { saved ->
            AcademicCheckRow(saved, true, enabled) { onChange(answers.copy(confirmedSubjects = answers.confirmedSubjects - saved)) }
        }
    }
}

@Composable
private fun AcademicCheckRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun AcademicPicker(
    label: Int,
    selectedId: String,
    options: List<AcademicOption>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val title = stringResource(label)
    val pickerTag = when (label) {
        R.string.academic_cohort -> "academic_cohort"
        R.string.academic_term -> "academic_term"
        else -> "academic_choice"
    }
    val selection = options.firstOrNull { it.id == selectedId }
    Surface(
        shape = C1Radius.md, color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(pickerTag)
            .clickable(enabled = enabled && options.isNotEmpty(), role = Role.Button) { query = ""; open = true }
    ) {
        Column(Modifier.padding(C1Spacing.md)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(selection?.label ?: stringResource(R.string.academic_choose), style = MaterialTheme.typography.bodyLarge)
            selection?.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (open && enabled && options.isNotEmpty()) {
        val filtered = options.filter { it.label.contains(query.trim(), ignoreCase = true) }
        Dialog(onDismissRequest = { open = false }) {
            Surface(shape = C1Radius.lg, modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                Column(Modifier.padding(C1Spacing.lg), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    if (options.size > 5) C1SearchBar(query, { query = it }, hint = stringResource(R.string.registration_search_course))
                    if (filtered.isEmpty()) Text(stringResource(R.string.registration_no_courses))
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.id }) { option ->
                            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("academic_option_${option.id}").clickable(role = Role.Button) {
                                open = false
                                onSelect(option.id)
                            }.padding(C1Spacing.sm)) {
                                Text(option.label)
                                if (option.note.isNotBlank()) Text(option.note, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        }
    }
}

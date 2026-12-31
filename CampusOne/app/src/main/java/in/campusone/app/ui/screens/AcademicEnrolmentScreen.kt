package `in`.campusone.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.viewmodel.AcademicEnrolmentViewModel

@Composable
internal fun AcademicEnrolmentScreen(
    owner: String,
    sectionKey: String,
    onBack: () -> Unit,
    viewModel: AcademicEnrolmentViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(owner) { viewModel.load(owner) }
    var review by rememberSaveable(owner) { mutableStateOf(false) }
    var correctionPosition by rememberSaveable(owner) { mutableStateOf<Int?>(null) }
    var evidence by rememberSaveable(owner) { mutableStateOf("") }
    BackHandler(state.saving) {}
    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlagshipSubHeader(title = stringResource(R.string.academic_setup_title), onBack = { if (!state.saving) onBack() })
        val data = state.data
        if (state.owner != owner || state.loading) {
            BrandSplash()
        } else if (data == null) {
            C1ErrorState(
                title = stringResource(R.string.academic_setup_title),
                message = stringResource(R.string.academic_save_failed),
                retryLabel = stringResource(R.string.action_retry),
                onRetry = { viewModel.load(owner, force = true) }
            )
        } else {
            Column(
                Modifier.widthIn(max = 584.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                Text(stringResource(R.string.academic_progression_summary))
                state.progression?.let { prompt ->
                    TextButton(enabled = !state.saving, onClick = {
                        val answers = state.draft.answers
                        val fixedPapers = data.catalogue.termOfferings(answers.programmeId, answers.cohortId, prompt.semester)
                            .filter { it.category in setOf("Core-Compulsory", "Lab-Compulsory") }
                            .map { it.id }
                        viewModel.edit(owner, answers.copy(
                            termId = prompt.termId, semester = prompt.semester,
                            offeringIds = fixedPapers, confirmedSubjects = emptyList()
                        ))
                    }) { Text(stringResource(R.string.academic_review_next_term)) }
                }
                AcademicEnrolmentFields(data, state.draft.answers, !state.saving) { viewModel.edit(owner, it) }
                val confirmed = state.confirmedAnswers
                if (confirmed != null && confirmed == state.draft.answers) {
                    confirmed.confirmedSubjects.forEachIndexed { index, subject ->
                        val position = confirmed.offeringIds.size + index + 1
                        val status = state.corrections[position]
                        if (status == null) {
                            TextButton(onClick = { evidence = ""; correctionPosition = position }, enabled = !state.saving) {
                                Text(stringResource(R.string.academic_request_correction, subject))
                            }
                        } else {
                            val statusLabel = when (status) {
                                "APPROVED" -> R.string.academic_correction_approved
                                "DECLINED" -> R.string.academic_correction_declined
                                else -> R.string.academic_correction_pending
                            }
                            Text("$subject · ${stringResource(statusLabel)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (state.failed || state.saved) {
                    Text(
                        stringResource(if (state.failed) R.string.academic_save_failed else R.string.academic_saved),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    if (state.failed) TextButton(onClick = { viewModel.load(owner, force = true) }) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
                C1Button(
                    text = stringResource(R.string.registration_review_title),
                    onClick = { review = true },
                    enabled = !state.saving && !state.saved && data.errors(state.draft.answers).isEmpty(),
                    loading = state.saving, fullWidth = true
                )
            }
            correctionPosition?.let { position ->
                AlertDialog(
                    onDismissRequest = { correctionPosition = null },
                    title = { Text(stringResource(R.string.academic_correction_title)) },
                    text = { C1TextField(evidence, { evidence = it.take(500) }, stringResource(R.string.academic_correction_evidence), singleLine = false) },
                    confirmButton = {
                        TextButton(onClick = {
                            correctionPosition = null
                            viewModel.requestCorrection(owner, position, evidence)
                        }, enabled = evidence.isNotBlank() && !state.saving) {
                            Text(stringResource(R.string.academic_submit_correction))
                        }
                    },
                    dismissButton = { TextButton(onClick = { correctionPosition = null }) {
                        Text(stringResource(R.string.action_cancel))
                    } }
                )
            }
            if (review) {
                val answers = state.draft.answers
                val programme = data.catalogue.programme(answers.programmeId)?.name.orEmpty()
                AlertDialog(
                    onDismissRequest = { review = false },
                    title = { Text(stringResource(R.string.registration_review_title)) },
                    text = {
                        Text(listOf(programme, answers.termId.replace('_', ' '),
                            stringResource(R.string.registration_semester_value, answers.semester),
                            stringResource(R.string.academic_progression_summary)).joinToString("\n"))
                    },
                    confirmButton = { TextButton(onClick = { review = false; viewModel.confirm(owner, sectionKey) }) {
                        Text(stringResource(R.string.academic_save))
                    } },
                    dismissButton = { TextButton(onClick = { review = false }) {
                        Text(stringResource(R.string.action_back))
                    } }
                )
            }
        }
    }
}

package `in`.campusone.app.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import `in`.campusone.app.data.repository.AcademicEnrolmentRepository
import `in`.campusone.app.data.repository.AcademicProgressionPrompt
import `in`.campusone.app.domain.academic.AcademicEnrolmentAnswers
import `in`.campusone.app.domain.academic.AcademicEnrolmentDraft
import `in`.campusone.app.domain.academic.AcademicRegistrationData

data class AcademicEnrolmentUiState(
    val owner: String = "",
    val data: AcademicRegistrationData? = null,
    val previousId: String? = null,
    val draft: AcademicEnrolmentDraft = AcademicEnrolmentDraft(),
    val progression: AcademicProgressionPrompt? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val failed: Boolean = false,
    val saved: Boolean = false
)

@Serializable
private data class PendingAcademicEdit(val owner: String, val previousId: String?, val draft: AcademicEnrolmentDraft)

@HiltViewModel
class AcademicEnrolmentViewModel @Inject constructor(
    private val repository: AcademicEnrolmentRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private val _state = MutableStateFlow(AcademicEnrolmentUiState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    fun load(owner: String, force: Boolean = false) {
        if (!force && _state.value.owner == owner) return
        loadJob?.cancel()
        _state.value = AcademicEnrolmentUiState(owner = owner)
        loadJob = viewModelScope.launch {
            try {
                val data = repository.data()
                val current = repository.current(owner)
                val pending = savedState.get<String>("academic_edit")?.let {
                    runCatching { Json.decodeFromString<PendingAcademicEdit>(it) }.getOrNull()
                }?.takeIf { it.owner == owner && it.previousId == current?.id }
                _state.value = AcademicEnrolmentUiState(
                    owner = owner, data = data, previousId = current?.id,
                    draft = pending?.draft ?: AcademicEnrolmentDraft(answers = current?.answers ?: AcademicEnrolmentAnswers()),
                    loading = false
                )
                if (current != null) {
                    val prompt = try {
                        repository.progressionPrompt(owner, current.id)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (_state.value.owner == owner && _state.value.previousId == current.id) {
                        _state.value = _state.value.copy(progression = prompt)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = AcademicEnrolmentUiState(owner = owner, loading = false, failed = true)
            }
        }
    }

    fun edit(owner: String, answers: AcademicEnrolmentAnswers) {
        val before = _state.value
        if (owner != before.owner || before.saving || before.loading) return
        val draft = before.draft.edit(answers)
        savedState["academic_edit"] = Json.encodeToString(PendingAcademicEdit(owner, before.previousId, draft))
        _state.value = before.copy(draft = draft, failed = false, saved = false)
    }

    fun confirm(owner: String, sectionKey: String) {
        val before = _state.value
        if (owner != before.owner || before.loading || before.saving ||
            before.data?.errors(before.draft.answers)?.isEmpty() != true) return
        val pending = before.copy(draft = before.draft.edit(before.draft.answers), saving = true, failed = false)
        savedState["academic_edit"] = Json.encodeToString(PendingAcademicEdit(owner, pending.previousId, pending.draft))
        _state.value = pending
        viewModelScope.launch {
            try {
                val confirmed = repository.confirm(owner, pending.previousId, pending.draft)
                repository.refreshAttendanceRoster(owner, sectionKey)
                if (_state.value.owner == owner) {
                    savedState.remove<String>("academic_edit")
                    _state.value = pending.copy(previousId = confirmed.id, saving = false, saved = true, progression = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (_state.value.owner == owner) _state.value = pending.copy(saving = false, failed = true)
            }
        }
    }
}

package `in`.campusone.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.campusone.app.data.repository.PushTestNotificationRepository
import `in`.campusone.app.data.repository.PushTestRunResult
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PushTestUiState(
    val isSending: Boolean = false,
    val result: PushTestRunResult? = null,
    val error: String? = null
)

@HiltViewModel
class SuperAdminPushTestViewModel @Inject constructor(
    private val repository: PushTestNotificationRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(PushTestUiState())
    val uiState: StateFlow<PushTestUiState> = _uiState.asStateFlow()

    fun sendTestNotifications() {
        if (_uiState.value.isSending) return

        _uiState.value = PushTestUiState(isSending = true)
        viewModelScope.launch {
            runCatching { repository.sendFourTestNotifications() }
                .onSuccess { result ->
                    _uiState.value = PushTestUiState(result = result)
                }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    _uiState.value = PushTestUiState(
                        error = error.message ?: "Could not send the test notifications."
                    )
                }
        }
    }
}

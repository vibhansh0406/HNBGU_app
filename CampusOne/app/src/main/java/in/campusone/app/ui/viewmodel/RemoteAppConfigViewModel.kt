package `in`.campusone.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.campusone.app.data.remote.RemoteAppConfig
import `in`.campusone.app.data.remote.RemoteAppConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RemoteAppConfigUiState(
    val config: RemoteAppConfig = RemoteAppConfig.DEFAULT,
    val isRefreshing: Boolean = false,
    val isPublishing: Boolean = false,
    val error: String? = null,
    val published: Boolean = false
)

@HiltViewModel
class RemoteAppConfigViewModel @Inject constructor(
    private val repository: RemoteAppConfigRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(RemoteAppConfigUiState(config = repository.config.value))
    val uiState: StateFlow<RemoteAppConfigUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.config.collect { config ->
                _uiState.value = _uiState.value.copy(config = config)
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, error = null, published = false)
            repository.refresh()
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(error = error.message ?: "Could not load remote configuration")
                }
            _uiState.value = _uiState.value.copy(isRefreshing = false)
        }
    }

    fun publish(config: RemoteAppConfig) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPublishing = true, error = null, published = false)
            repository.publish(config)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(config = it, published = true)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(error = error.message ?: "Could not publish configuration")
                }
            _uiState.value = _uiState.value.copy(isPublishing = false)
        }
    }
}

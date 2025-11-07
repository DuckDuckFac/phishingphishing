package com.sajaguys.phishing.feature.callrecording.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.feature.callrecording.domain.CallRecordingManager
import com.sajaguys.phishing.feature.callrecording.state.CallRecordingSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class CallRecordingSettingsViewModel @Inject constructor(
    private val callRecordingManager: CallRecordingManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(CallRecordingSettingsUiState())
    val uiState: StateFlow<CallRecordingSettingsUiState> = _uiState

    init {
        observeFolderChanges()
    }

    private fun observeFolderChanges() {
        viewModelScope.launch {
            callRecordingManager.folderFlow.collect { folder ->
                val directory: File? = folder?.toDirectory()
                _uiState.value = _uiState.value.copy(
                    selectedFolderDisplay = directory?.absolutePath,
                    hasFolderPermission = directory?.exists() == true,
                    errorMessage = null
                )
            }
        }
    }

    fun onFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                callRecordingManager.setRecordingFolder(treeUri)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    errorMessage = error.message
                )
            }
        }
    }

    fun onClearFolder() {
        viewModelScope.launch {
            callRecordingManager.clearRecordingFolder()
        }
    }
}

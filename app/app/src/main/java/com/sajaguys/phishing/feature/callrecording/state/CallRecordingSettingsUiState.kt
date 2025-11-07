package com.sajaguys.phishing.feature.callrecording.state

data class CallRecordingSettingsUiState(
    val selectedFolderDisplay: String? = null,
    val hasFolderPermission: Boolean = false,
    val errorMessage: String? = null
)

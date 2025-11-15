package com.sajaguys.phishing.feature.settings.ui.screen

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.settings.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsRoute(
    onBackClick: () -> Unit,
    onAutoRecordingClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    SettingsScreen(
        onBackClick = onBackClick,
        onAutoRecordingClick = onAutoRecordingClick,
        viewModel = viewModel
    )
}


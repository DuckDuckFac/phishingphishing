package com.sajaguys.phishing.feature.detectionhistory.ui.screen

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionHistoryViewModel

@Composable
fun DetectionHistoryRoute(
    onBackClick: () -> Unit,
    onItemClick: (String) -> Unit,
    viewModel: DetectionHistoryViewModel = hiltViewModel()
) {
    DetectionHistoryScreen(
        onBackClick = onBackClick,
        onItemClick = onItemClick,
        viewModel = viewModel
    )
}


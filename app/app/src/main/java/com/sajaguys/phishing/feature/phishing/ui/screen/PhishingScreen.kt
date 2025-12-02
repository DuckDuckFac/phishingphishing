package com.sajaguys.phishing.feature.phishing.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.core.domain.phishing.PhishingResult

@Composable
fun PhishingRoute(
    viewModel: PhishingViewModel
) {
    val state by viewModel.state.collectAsState()
    PhishingScreen(
        state = state,
        onTranscriptChange = viewModel::onTranscriptChange,
        onEvaluateClick = viewModel::onEvaluateClicked
    )
}

@Composable
fun PhishingScreen(
    state: PhishingUiState,
    onTranscriptChange: (String) -> Unit,
    onEvaluateClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PaddingValues(16.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "보이스 피싱 판정",
            style = MaterialTheme.typography.headlineSmall
        )
        OutlinedTextField(
            value = state.transcript,
            onValueChange = onTranscriptChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("통화 전사 텍스트") },
            minLines = 4
        )
        Button(
            onClick = onEvaluateClick,
            enabled = state.isLoading.not()
        ) {
            Text("분석하기")
        }
        if (state.isLoading) {
            CircularProgressIndicator()
        }
        state.errorMessage?.let { msg ->
            Text(text = msg, color = MaterialTheme.colorScheme.error)
        }
        state.result?.let { result ->
            ResultSection(result)
        }
        LaunchedEffect(Unit) { /* 초기 로드가 필요하면 사용 */ }
    }
}

@Composable
private fun ResultSection(result: PhishingResult) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "판정: ${when (result.label) {
                PhishingResult.Label.NORMAL -> "정상"
                PhishingResult.Label.PHISHING -> "피싱"
            }}",
            style = MaterialTheme.typography.titleMedium
        )
        result.confidence?.let { conf ->
            Text(text = "신뢰도: ${(conf * 100f).toInt()}%")
        }
        Text(
            text = "이유: ${result.reason}",
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}





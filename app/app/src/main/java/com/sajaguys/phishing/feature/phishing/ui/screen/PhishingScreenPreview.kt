package com.sajaguys.phishing.feature.phishing.ui.screen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.sajaguys.phishing.core.domain.phishing.PhishingResult

@Preview(name = "Phishing Light", showBackground = true)
@Composable
private fun PreviewPhishingLight() {
    MaterialTheme {
        PhishingScreen(
            state = PhishingUiState(
                transcript = "안녕하세요 금융감독원입니다...",
                isLoading = false,
                result = PhishingResult(
                    label = PhishingResult.Label.PHISHING,
                    reason = "금융기관 사칭 및 개인정보 요구 문구 탐지",
                    confidence = 0.91f
                )
            ),
            onTranscriptChange = {},
            onEvaluateClick = {}
        )
    }
}

@Preview(name = "Phishing Dark", showBackground = true)
@Composable
private fun PreviewPhishingDark() {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy()) {
        PhishingScreen(
            state = PhishingUiState(
                transcript = "",
                isLoading = true,
                result = null
            ),
            onTranscriptChange = {},
            onEvaluateClick = {}
        )
    }
}





package com.sajaguys.phishing.feature.callrecordingdirection.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.sajaguys.phishing.feature.callrecordingdirection.ui.screen.CallRecordingDirectionIntroScreen
import com.sajaguys.phishing.ui.theme.PhishingTheme

@Preview(name = "자동 통화 녹음 설정 - 1단계", showBackground = true, widthDp = 360)
@Composable
fun CallRecordingDirectionIntroScreenPreview() {
    PhishingTheme {
        CallRecordingDirectionIntroScreen(
            onNext = { /* Preview */ },
            onPrevious = { /* Preview */ }
        )
    }
}

@Preview(
    name = "자동 통화 녹음 설정 - 1단계 (Dark)",
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES,
    widthDp = 360
)
@Composable
fun CallRecordingDirectionIntroScreenPreviewDark() {
    PhishingTheme(darkTheme = true) {
        CallRecordingDirectionIntroScreen(
            onNext = { /* Preview */ },
            onPrevious = { /* Preview */ }
        )
    }
}

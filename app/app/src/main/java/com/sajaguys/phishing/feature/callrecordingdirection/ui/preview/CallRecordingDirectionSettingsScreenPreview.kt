package com.sajaguys.phishing.feature.callrecordingdirection.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.sajaguys.phishing.feature.callrecordingdirection.ui.screen.CallRecordingDirectionSettingsScreen
import com.sajaguys.phishing.ui.theme.PhishingTheme

@Preview(name = "자동 통화 녹음 설정 - 2단계", showBackground = true, widthDp = 360)
@Composable
fun CallRecordingDirectionSettingsScreenPreview() {
    PhishingTheme {
        CallRecordingDirectionSettingsScreen(
            onNext = {},
            onPrevious = {}
        )
    }
}

@Preview(
    name = "자동 통화 녹음 설정 - 2단계 (Dark)",
    showBackground = true,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES,
    widthDp = 360
)
@Composable
fun CallRecordingDirectionSettingsScreenPreviewDark() {
    PhishingTheme(darkTheme = true) {
        CallRecordingDirectionSettingsScreen(
            onNext = {},
            onPrevious = {}
        )
    }
}

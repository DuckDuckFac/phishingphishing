package com.sajaguys.phishing.feature.callrecordingdirection.ui.preview

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.NavigationButtons
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.NextButton
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.PreviousButton
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.StepIndicator
import com.sajaguys.phishing.ui.theme.PhishingTheme

@Preview(name = "STEP Indicator", widthDp = 360)
@Composable
fun StepIndicatorPreview() {
    PhishingTheme {
        StepIndicator(
            stepNumber = "1",
            stepTitle = "통화 페이지",
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(name = "다음 버튼", widthDp = 360)
@Composable
fun NextButtonPreview() {
    PhishingTheme {
        NextButton(
            onClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(name = "이전 버튼", widthDp = 360)
@Composable
fun PreviousButtonPreview() {
    PhishingTheme {
        PreviousButton(
            onClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(name = "이전/다음 버튼", widthDp = 360)
@Composable
fun NavigationButtonsPreview() {
    PhishingTheme {
        NavigationButtons(
            onPrevious = {},
            onNext = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}
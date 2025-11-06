package com.sajaguys.phishing.feature.settings.ui.screen

import androidx.compose.runtime.Composable

@Composable
fun SettingsRoute(
    onBackClick: () -> Unit,
    onNotificationMethodClick: () -> Unit = {},
    onAutoDetectionClick: () -> Unit = {},
    onAutoRecordingClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onLicenseClick: () -> Unit = {}
) {
    SettingsScreen(
        onBackClick = onBackClick,
        onNotificationMethodClick = onNotificationMethodClick,
        onAutoDetectionClick = onAutoDetectionClick,
        onAutoRecordingClick = onAutoRecordingClick,
        onTermsClick = onTermsClick,
        onLicenseClick = onLicenseClick
    )
}


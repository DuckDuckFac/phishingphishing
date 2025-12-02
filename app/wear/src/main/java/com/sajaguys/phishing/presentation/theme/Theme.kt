package com.sajaguys.phishing.presentation.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.ui.theme.GreenNormal
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.RedNormal

/**
 * Wear OS용 컬러 스킴
 */
private val wearColorPalette = Colors(
    primary = BlueNormal,
    secondary = GreenNormal,
    error = RedNormal,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    onError = androidx.compose.ui.graphics.Color.White
)

@Composable
fun PhishingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colors = wearColorPalette,
        content = content
    )
}
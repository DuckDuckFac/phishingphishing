package com.sajaguys.phishing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sajaguys.phishing.app.navigation.AppNavHost
import com.sajaguys.phishing.app.permission.PermissionRequester
import com.sajaguys.phishing.ui.theme.PhishingTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * 앱의 메인 진입점
 * 배선(Composition Root)만 담당
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            PhishingTheme {
                PermissionRequester {
                    AppNavHost()
                }
            }
        }
    }
}

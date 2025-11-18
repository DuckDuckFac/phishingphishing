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
    
    companion object {
        const val EXTRA_NAVIGATE_TO = "navigate_to"
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        val initialRoute = intent.getStringExtra(EXTRA_NAVIGATE_TO)
        
        setContent {
            PhishingTheme {
                PermissionRequester {
                    AppNavHost(initialRoute = initialRoute)
                }
            }
        }
    }
}

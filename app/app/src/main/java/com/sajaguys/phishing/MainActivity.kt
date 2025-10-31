package com.sajaguys.phishing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sajaguys.phishing.app.navigation.AppNavHost
import com.sajaguys.phishing.app.permission.PermissionRequester
import com.sajaguys.phishing.ui.theme.PhishingTheme
import dagger.hilt.android.AndroidEntryPoint
import com.sajaguys.phishing.platform.notification.OngoingNotificationService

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

    // 진단용 강제 시작 제거: 백그라운드 시작 제한 회피 및 정상 트리거 확인을 위해 비활성화
}

/**
 * 앱의 루트 Composable
 */
@androidx.compose.runtime.Composable
fun App() {
    PhishingTheme {
        AppNavHost()
    }
}
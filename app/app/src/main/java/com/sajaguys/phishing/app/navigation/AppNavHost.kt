package com.sajaguys.phishing.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sajaguys.phishing.core.session.SessionManager
import com.sajaguys.phishing.core.session.SessionState
import com.sajaguys.phishing.core.session.rememberSessionState
import com.sajaguys.phishing.feature.auth.ui.screen.LoginRoute
import com.sajaguys.phishing.feature.callrecordingdirection.ui.screen.CallRecordingDirectionIntroScreen
import com.sajaguys.phishing.feature.common.ui.screen.WelcomeScreen
import com.sajaguys.phishing.feature.countermeasure.ui.screen.CountermeasureRoute
import com.sajaguys.phishing.feature.detectionhistory.ui.screen.DetectionHistoryRoute
import com.sajaguys.phishing.feature.detectionhistory.ui.screen.DetectionReportScreen
import com.sajaguys.phishing.feature.home.ui.screen.HomeScreen
import com.sajaguys.phishing.feature.phishingtypes.ui.screen.PhishingTypesRoute
import com.sajaguys.phishing.feature.phishing.ui.screen.PhishingDetectionScreen
import com.sajaguys.phishing.feature.settings.ui.screen.SettingsRoute
import com.sajaguys.phishing.feature.simulation.ui.screen.SimulationChatRoute
import com.sajaguys.phishing.feature.simulation.ui.screen.SimulationConsentRoute
import com.sajaguys.phishing.feature.stt.ui.screen.SttScreen
import com.sajaguys.phishing.feature.test.TestRealtimeRoute
import com.sajaguys.phishing.feature.test.WearTestScreen

/**
 * 앱의 네비게이션을 관리하는 NavHost
 */
@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val session = rememberSessionState()
    
    // 세션 상태가 변경되면 자동으로 네비게이션
    LaunchedEffect(session.isLoggedIn) {
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (session.isLoggedIn && currentRoute == "welcome") {
            navController.navigate("home") {
                popUpTo("welcome") { inclusive = true }
            }
        } else if (!session.isLoggedIn && currentRoute == "home") {
            navController.navigate("welcome") {
                popUpTo("home") { inclusive = true }
            }
        }
    }
    
    NavHost(
        navController = navController,
        startDestination = "welcome" // 항상 welcome부터 시작
    ) {
        composable("welcome") {
            WelcomeScreen(
                onStartRecording = { 
                    navController.navigate("recording-intro") 
                },
                onTestPhishing = { 
                    navController.navigate("phishing-test") 
                },
                onTestStt = {
                    navController.navigate("stt-test")
                },
                onTestRealtime = {
                    navController.navigate("realtime-test")
                },
                onTestWear = {
                    navController.navigate("wear-test")
                },
                onLogin = { 
                    navController.navigate("login") 
                },
                onNavigateToHome = {
                    navController.navigate("home")
                }
            )
        }
        
        composable("login") {
            LoginRoute(
                onSuccess = {
                    navController.navigate("home") {
                        popUpTo("welcome") { inclusive = true }
                    }
                }
            )
        }
        
        composable("recording-intro") {
            CallRecordingDirectionIntroScreen(
                onNext = {
                    // 완료 시 HomeScreen으로 이동
                    navController.navigate("home") {
                        popUpTo("recording-intro") { inclusive = true }
                    }
                },
                onPrevious = {
                    navController.popBackStack()
                }
            )
        }
        
        composable("phishing-test") {
            PhishingDetectionScreen()
        }
        
        composable("stt-test") {
            SttScreen()
        }
        
        composable("realtime-test") {
            TestRealtimeRoute()
        }
        
        composable("wear-test") {
            WearTestScreen()
        }
        
        composable("home") {
            HomeScreen(
                onNavigateToDetectionHistory = {
                    navController.navigate("detection-history")
                },
                onNavigateToSettings = {
                    navController.navigate("settings")
                },
                onNavigateToSimulation = {
                    navController.navigate("simulation-consent")
                },
                onNavigateToCountermeasure = {
                    navController.navigate("countermeasure")
                },
                onNavigateToPhishingTypes = {
                    navController.navigate("phishingtypes")
                }
            )
        }
        
        composable("countermeasure") {
            CountermeasureRoute(
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable("phishingtypes") {
            PhishingTypesRoute(
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable("settings") {
            SettingsRoute(
                onBackClick = {
                    navController.popBackStack()
                },
                onAutoRecordingClick = {
                    navController.navigate("recording-intro")
                }
            )
        }
        
        composable("detection-history") {
            DetectionHistoryRoute(
                onBackClick = {
                    navController.popBackStack()
                },
                onItemClick = { detectionId ->
                    navController.navigate("detection-report/$detectionId")
                }
            )
        }
        
        composable("detection-report/{detectionId}") { backStackEntry ->
            val detectionId = backStackEntry.arguments?.getString("detectionId") ?: ""
            DetectionReportScreen(
                detectionId = detectionId,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable("simulation-consent") {
            SimulationConsentRoute(
                onStartSimulation = { sessionId, openingLines ->
                    // Base64 인코딩하여 전달 (URL 안전)
                    val encodedOpeningLines = android.util.Base64.encodeToString(
                        openingLines.toByteArray(Charsets.UTF_8),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
                    )
                    navController.navigate("simulation-chat/$sessionId/$encodedOpeningLines") {
                        popUpTo("simulation-consent") { inclusive = true }
                    }
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable("simulation-chat/{sessionId}/{openingLines}") { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
            val encodedOpeningLines = backStackEntry.arguments?.getString("openingLines") ?: ""
            val openingLines = try {
                String(
                    android.util.Base64.decode(encodedOpeningLines, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP),
                    Charsets.UTF_8
                )
            } catch (e: Exception) {
                ""
            }
            
            SimulationChatRoute(
                sessionId = sessionId,
                openingLines = openingLines,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
    }
}


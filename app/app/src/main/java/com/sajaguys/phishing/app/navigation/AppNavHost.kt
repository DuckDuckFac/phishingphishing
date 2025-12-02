package com.sajaguys.phishing.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.EntryPointAccessors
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
import com.sajaguys.phishing.feature.phishing.ui.screen.PhishingRoute
import com.sajaguys.phishing.feature.settings.ui.screen.SettingsRoute
import com.sajaguys.phishing.feature.simulation.ui.screen.SimulationChatRoute
import com.sajaguys.phishing.feature.simulation.ui.screen.SimulationReportRoute
import com.sajaguys.phishing.feature.simulation.ui.screen.SimulationConsentRoute
import com.sajaguys.phishing.feature.stt.ui.screen.SttScreen
import com.sajaguys.phishing.feature.test.TestRealtimeRoute
import com.sajaguys.phishing.feature.test.WearTestScreen
import com.sajaguys.phishing.feature.realtime.ui.screen.RealtimeCallAnalysisScreen
import com.sajaguys.phishing.platform.call.CallAnalyzerEntryPoint

/**
 * 앱의 네비게이션을 관리하는 NavHost
 * @param initialRoute 초기 네비게이션 경로 (Intent에서 전달받은 경우)
 */
@Composable
fun AppNavHost(
    initialRoute: String? = null
) {
    val navController = rememberNavController()
    val session = rememberSessionState()
    val appContext = LocalContext.current.applicationContext
    val callAnalyzer = remember {
        EntryPointAccessors.fromApplication(
            appContext,
            CallAnalyzerEntryPoint::class.java
        ).callAnalyzer()
    }
    
    // Intent로 전달받은 route가 있으면 해당 화면으로 이동
    LaunchedEffect(initialRoute) {
        initialRoute?.let { route ->
            // realtime-call-analysis로 진입 시, 통화 중이 아니면 home으로 리다이렉트
            if (route == "realtime-call-analysis" && !callAnalyzer.isAnalyzing()) {
                android.util.Log.d("AppNavHost", "통화 중이 아님 - Home으로 리다이렉트")
                navController.navigate("home") {
                    popUpTo(0) { inclusive = true }
                }
            } else {
                navController.navigate(route) {
                    // 백스택을 모두 제거하고 해당 화면으로 이동
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }
    
    NavHost(
        navController = navController,
        startDestination = "home" // 앱 시작 시 바로 home 화면으로 이동
    ) {
        composable("welcome") {
            WelcomeScreen(
                onStartRecording = { 
                    navController.navigate("recording-intro") 
                },
                onTestPhishing = { 
                    navController.navigate("phishing") 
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
                    // 로그인 성공 시 home으로 이동
                    // home이 백스택에 있으면 popBackStack, 없으면 navigate
                    if (navController.previousBackStackEntry?.destination?.route == "home") {
                        navController.popBackStack()
                    } else {
                        navController.navigate("home") {
                            popUpTo("login") { inclusive = true }
                        }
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

        // 신설: LLM 기반 텍스트 판정 화면
        composable("phishing") {
            val vm = hiltViewModel<com.sajaguys.phishing.feature.phishing.ui.screen.PhishingViewModel>()
            PhishingRoute(viewModel = vm)
        }
        
        composable("stt-test") {
            SttScreen()
        }
        
        composable("realtime-test") {
            TestRealtimeRoute()
        }
        
        composable("realtime-call-analysis") {
            RealtimeCallAnalysisScreen(
                onFinished = {
                    navController.navigate("home") {
                        popUpTo("realtime-call-analysis") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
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
                },
                onNavigateToLogin = {
                    navController.navigate("login")
                },
                onNavigateToWelcome = {
                    navController.navigate("welcome")
                },
                onLoginSuccess = {
                    // 로그인 성공 시 home 화면에 그대로 유지 (이미 home에 있으므로)
                    // 세션 상태가 변경되면 자동으로 UI가 업데이트됨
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
            // 로그인 상태 확인
            LaunchedEffect(session.isLoggedIn) {
                if (!session.isLoggedIn) {
                    navController.navigate("login") {
                        popUpTo("simulation-consent") { inclusive = true }
                    }
                }
            }
            
            // 로그인되어 있을 때만 시뮬레이션 화면 표시
            if (session.isLoggedIn) {
                SimulationConsentRoute(
                    onStartSimulation = { sessionId, openingLines, scenarioTitle ->
                        // Base64 인코딩하여 전달 (URL 안전)
                        val encodedOpeningLines = android.util.Base64.encodeToString(
                            openingLines.toByteArray(Charsets.UTF_8),
                            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
                        )
                        val encodedScenarioTitle = android.util.Base64.encodeToString(
                            scenarioTitle.toByteArray(Charsets.UTF_8),
                            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
                        )
                        navController.navigate("simulation-chat/$sessionId/$encodedOpeningLines/$encodedScenarioTitle")
                    },
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }
        }
        
        composable("simulation-chat/{sessionId}/{openingLines}/{scenarioTitle}") { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
            val encodedOpeningLines = backStackEntry.arguments?.getString("openingLines") ?: ""
            val encodedScenarioTitle = backStackEntry.arguments?.getString("scenarioTitle") ?: ""
            val openingLines = try {
                String(
                    android.util.Base64.decode(encodedOpeningLines, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP),
                    Charsets.UTF_8
                )
            } catch (e: Exception) {
                ""
            }
            val scenarioTitle = try {
                String(
                    android.util.Base64.decode(encodedScenarioTitle, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP),
                    Charsets.UTF_8
                )
            } catch (e: Exception) {
                ""
            }

            SimulationChatRoute(
                sessionId = sessionId,
                openingLines = openingLines,
                scenarioTitle = scenarioTitle,
                onBackClick = {
                    navController.popBackStack()
                },
                onNavigateToReport = { reportSessionId ->
                    navController.navigate("simulation-report/$reportSessionId") {
                        // 채팅 화면을 백스택에서 제거하고 리포트 화면으로 이동
                        popUpTo("simulation-chat/$sessionId/$encodedOpeningLines/$encodedScenarioTitle") { inclusive = true }
                    }
                }
            )
        }
        
        composable("simulation-report/{sessionId}") { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
            SimulationReportRoute(
                sessionId = sessionId,
                onBackClick = {
                    navController.popBackStack()
                },
                onComplete = {
                    // 홈 화면으로 이동 (백스택 모두 제거)
                    navController.navigate("home") {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
    }
}



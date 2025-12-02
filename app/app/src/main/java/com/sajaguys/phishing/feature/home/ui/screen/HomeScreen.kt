package com.sajaguys.phishing.feature.home.ui.screen

import android.media.MediaMetadataRetriever
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.core.session.rememberSessionState
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.feature.auth.ui.viewmodel.LoginViewModel
import com.sajaguys.phishing.feature.home.ui.component.*
import com.sajaguys.phishing.feature.home.ui.viewmodel.HomeViewModel
import com.sajaguys.phishing.platform.call.RecordingSnapshotter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onNavigateToDetectionHistory: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToSimulation: () -> Unit = {},
    onNavigateToCountermeasure: () -> Unit = {},
    onNavigateToPhishingTypes: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToWelcome: () -> Unit = {},
    onLoginSuccess: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    loginViewModel: LoginViewModel = hiltViewModel()
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val session = rememberSessionState()
    var showLoginRequiredDialog by remember { mutableStateOf(false) }
    
    // 화면 재진입 시 데이터 새로고침
    LaunchedEffect(Unit) {
        android.util.Log.d("HomeScreen", "🏠 HomeScreen 진입 - 데이터 새로고침")
        viewModel.refreshData()
    }
    
    // 이미지 캐러셀용 페이저 상태 (나중에 실제 이미지 리스트로 교체)
    val pagerState = rememberPagerState(pageCount = { 3 }) // TODO: 실제 이미지 개수로 변경
    
    // 3초마다 자동으로 페이지 넘기기
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            if (pagerState.currentPage < pagerState.pageCount - 1) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            } else {
                pagerState.animateScrollToPage(0)
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 20.dp, vertical = 50.dp) // 상단 패딩 증가: 30 -> 50
    ) {
        // 헤더
        HomeHeader(
            isLoggedIn = session.isLoggedIn,
            onSettingsClick = onNavigateToSettings,
            onLoginClick = {
                // 로그인 화면을 거치지 않고 바로 카카오 로그인 처리
                loginViewModel.loginWithKakao(onSuccess = onLoginSuccess)
            },
            onLogoutClick = { viewModel.logout() },
            onWelcomeClick = onNavigateToWelcome,
            modifier = Modifier.padding(top = 24.dp, bottom = 32.dp) // 상단 패딩 증가: 16 -> 24, 하단 간격 증가: 24 -> 32
        )
        
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 통계 카드
            SuspiciousDetectionCard(
                callCount = uiState.suspiciousCallCount,
                messageCount = uiState.suspiciousMessageCount,
                onClick = onNavigateToDetectionHistory,
                modifier = Modifier.padding(bottom = 32.dp) // 간격 증가: 20 -> 32
            )
            
            // 캐러셀 카드
            PreventionCarouselCard(
                pagerState = pagerState,
                modifier = Modifier.padding(bottom = 40.dp) // 간격 증가: 32 -> 40
            )
            
            // 하단 버튼들
            ActionButtons(
                onResponsePlanClick = onNavigateToCountermeasure,
                onSimulationClick = {
                    if (session.isLoggedIn) {
                        onNavigateToSimulation()
                    } else {
                        showLoginRequiredDialog = true
                    }
                },
                onCaseHistoryClick = onNavigateToPhishingTypes,
                modifier = Modifier.padding(bottom = 32.dp)
            )
        }
        
        // 로그인 필요 다이얼로그
        if (showLoginRequiredDialog) {
            AlertDialog(
                onDismissRequest = { showLoginRequiredDialog = false },
                title = {
                    Text(
                        text = "로그인 필요",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    Text("로그인이 필요한 서비스입니다.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showLoginRequiredDialog = false
                            // 로그인 화면을 거치지 않고 바로 카카오 로그인 처리
                            loginViewModel.loginWithKakao(onSuccess = onLoginSuccess)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BlueNormal
                        )
                    ) {
                        Text("확인")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showLoginRequiredDialog = false }
                    ) {
                        Text("취소")
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Button(
            onClick = {
                testRecordingRecovery(context, coroutineScope)
            }
        ) {
            Text("녹음 파일 복구 테스트")
        }
    }
}

private fun testRecordingRecovery(context: android.content.Context, coroutineScope: CoroutineScope) {
    coroutineScope.launch {
        withContext(Dispatchers.IO) {
            val broken = File("/sdcard/REC_broken_trunc.m4a")
            val dir = context.filesDir.resolve("recordings")
            
            Log.i("REC-TEST", "=== 녹음 파일 복구 테스트 시작 ===")
            Log.i("REC-TEST", "원본 파일: ${broken.absolutePath}")
            Log.i("REC-TEST", "원본 존재: ${broken.exists()}")
            Log.i("REC-TEST", "원본 크기: ${broken.length()} bytes")
            
            if (!broken.exists()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "원본 파일이 없습니다: ${broken.absolutePath}", Toast.LENGTH_LONG).show()
                }
                Log.e("REC-TEST", "원본 파일 없음")
                return@withContext
            }
            
            runCatching {
                // 복구 실행
                val out = RecordingSnapshotter.snapshotAndFinalize(broken, dir, dir, context)
                
                Log.i("REC-TEST", "=== 복구 완료 ===")
                Log.i("REC-TEST", "출력 파일: ${out.absolutePath}")
                Log.i("REC-TEST", "출력 크기: ${out.length()} bytes")
                
                // 검증 1: 파일 크기 비교
                val sizeDiff = out.length() - broken.length()
                Log.i("REC-TEST", "크기 차이: $sizeDiff bytes")
                
                // 검증 2: MediaMetadataRetriever로 duration 확인
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(out.absolutePath)
                    val durationStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    val durationMs = durationStr?.toLongOrNull() ?: 0L
                    val durationSec = durationMs / 1000.0
                    
                    Log.i("REC-TEST", "=== 재생 가능성 검증 ===")
                    Log.i("REC-TEST", "Duration: ${durationMs}ms (${durationSec}초)")
                    
                    // 검증 3: 포맷 정보
                    val mimeType = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    val bitrate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    Log.i("REC-TEST", "MIME Type: $mimeType")
                    Log.i("REC-TEST", "Bitrate: $bitrate")
                    
                    if (durationMs > 0) {
                        Log.i("REC-TEST", "✅ 재생 가능한 완성본입니다!")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                "✅ 복구 성공!\n경로: ${out.name}\n길이: ${durationSec}초",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        Log.w("REC-TEST", "⚠️ Duration이 0입니다. 재생 불가능할 수 있습니다.")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                "⚠️ 복구 완료했지만 duration이 0입니다.\n경로: ${out.name}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("REC-TEST", "메타데이터 추출 실패", e)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "복구 완료했지만 메타데이터 확인 실패: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } finally {
                    mmr.release()
                }
                
                Log.i("REC-TEST", "=== 테스트 종료 ===")
                
            }.onFailure { e ->
                Log.e("REC-TEST", "복구 실패", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "복구 실패: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}


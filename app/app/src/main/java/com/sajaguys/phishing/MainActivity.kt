package com.sajaguys.phishing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.sajaguys.phishing.auth.TokenManager
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.user.UserApiClient
import com.kakao.sdk.common.KakaoSdk
import com.sajaguys.phishing.ui.theme.PhishingTheme
import android.util.Log
import com.kakao.sdk.common.util.Utility

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("KAKAO", "keyHash = ${Utility.getKeyHash(this)}")
        // 카카오 SDK 초기화
        KakaoSdk.init(this, BuildConfig.KAKAO_APP_KEY)
        
        enableEdgeToEdge()
        
        setContent {
            PhishingTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    LoginOrMainScreen()
                }
            }
        }
    }
}

@Composable
fun LoginOrMainScreen() {
    val context = LocalContext.current
    val tokenManager = remember { TokenManager(context) }
    val hasToken = remember { mutableStateOf(false) }
    val isLoading = remember { mutableStateOf(true) }
    
    // 토큰 확인
    LaunchedEffect(Unit) {
        val token = tokenManager.getAccessToken()
        hasToken.value = !token.isNullOrEmpty()
        isLoading.value = false
    }
    
    when {
        isLoading.value -> {
            // 로딩 화면
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        hasToken.value -> {
            // 로그인됨 - 메인 화면 (TODO: 추후 구현)
            MainScreen(tokenManager)
        }
        else -> {
            // 로그인 화면
            LoginScreen(
                tokenManager = tokenManager,
                onLoginSuccess = { hasToken.value = true }
            )
        }
    }
}

@Composable
fun LoginScreen(tokenManager: TokenManager, onLoginSuccess: () -> Unit) {
    val context = LocalContext.current
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "피싱 방어 앱",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = "카카오 계정으로 로그인하세요",
            fontSize = 16.sp
        )
        
        Spacer(modifier = Modifier.height(48.dp))
        
        Button(
            onClick = {
                // 카카오 로그인
                kakaoLogin(context, tokenManager, onLoginSuccess)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("카카오로 시작하기")
        }
    }
}

fun kakaoLogin(
    context: android.content.Context,
    tokenManager: TokenManager,
    onLoginSuccess: () -> Unit
) {
    // 카카오 로그인 콜백
    val callback: (OAuthToken?, Throwable?) -> Unit = { token, error ->
        if (error != null) {
            // 로그인 실패
            println("카카오 로그인 실패: $error")
        } else if (token != null) {
            // 로그인 성공
            println("카카오 로그인 성공: ${token.accessToken}")
            
            // 여기서 백엔드로 카카오 토큰 전달하고 JWT 받아야 함
            // TODO: 백엔드 API 호출 구현
            
            // 임시로 onLoginSuccess 호출
            onLoginSuccess()
        }
    }
    
    // 카카오 계정 로그인
    UserApiClient.instance.loginWithKakaoTalk(context) { token, error ->
        if (error != null) {
            // 카카오톡으로 로그인 실패 시 카카오계정으로 로그인
            UserApiClient.instance.loginWithKakaoAccount(context, callback = callback)
        } else if (token != null) {
            // 카카오톡 로그인 성공
            callback(token, null)
        }
    }
}

@Composable
fun MainScreen(tokenManager: TokenManager) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "로그인 성공!",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Button(
            onClick = {
                // 로그아웃
                coroutineScope.launch {
                    tokenManager.clearTokens()
                    // TODO: 화면 새로고침 필요
                }
            }
        ) {
            Text("로그아웃")
        }
    }
}
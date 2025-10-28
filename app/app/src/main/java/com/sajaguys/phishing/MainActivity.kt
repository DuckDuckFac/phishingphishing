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
import androidx.lifecycle.lifecycleScope
import com.sajaguys.phishing.auth.TokenManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    val context = androidx.compose.ui.platform.LocalContext.current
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
                // TODO: 카카오 로그인 구현
                // 1. 카카오 SDK로 로그인
                // 2. 백엔드 API 호출해서 JWT 받기
                // 3. TokenManager에 저장
                // 4. onLoginSuccess() 호출
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("카카오로 시작하기")
        }
    }
}

@Composable
fun MainScreen(tokenManager: TokenManager) {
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
                lifecycleScope.launch {
                    tokenManager.clearTokens()
                }
            }
        ) {
            Text("로그아웃")
        }
    }
}
package com.sajaguys.phishing.ui.login

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.data.repository.AuthRepository
import com.squareup.retrofit2.converter.gson.GsonConverterFactory
import retrofit2.Retrofit
import com.sajaguys.phishing.data.api.AuthApiService
import com.sajaguys.phishing.BuildConfig

/**
 * 카카오 소셜 로그인 화면
 */
@Composable
fun LoginScreen(onLoginSuccess: () -> Unit) {
    val context = LocalContext.current

    // Retrofit 설정
    val retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val apiService = retrofit.create(AuthApiService::class.java)
    val repository = AuthRepository(apiService)
    val tokenManager = TokenManager(context)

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

        // 카카오 로그인 버튼 (임시 - 추후 Kakao SDK로 변경)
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
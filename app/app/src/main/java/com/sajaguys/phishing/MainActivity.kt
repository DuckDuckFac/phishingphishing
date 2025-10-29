package com.sajaguys.phishing

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.sajaguys.phishing.feature.callrecordingdirection.ui.screen.CallRecordingDirectionIntroScreen
import com.sajaguys.phishing.ui.theme.PhishingTheme
import android.util.Log
import com.kakao.sdk.common.util.Utility

class MainActivity : ComponentActivity() {
    companion object {
        private const val CHANNEL_ID = "phishing_detection_channel"
        private const val NOTIFICATION_ID = 1
        private const val PHONE_PERMISSION_REQUEST_CODE = 100
        private const val NOTIFICATION_PERMISSION_REQUEST_CODE = 101
    }
    
    private var telephonyManager: TelephonyManager? = null
    private var phoneStateListener: PhoneStateListener? = null
    private var notificationManager: NotificationManager? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("KAKAO", "keyHash = ${Utility.getKeyHash(this)}")
        // 카카오 SDK 초기화
        KakaoSdk.init(this, BuildConfig.KAKAO_APP_KEY)
        
        
        // Notification channel 생성 및 NotificationManager 초기화
        createNotificationChannel()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        // 권한 확인 및 처리
        checkNotificationPermissions()
        
        enableEdgeToEdge()
        
        setContent {
            PhishingTheme {
                MainScreen()
            }
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            NOTIFICATION_PERMISSION_REQUEST_CODE -> {
                // 알림 권한이 승인되면 알림 표시
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    showOngoingNotification()
                }
            }
            PHONE_PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    setupPhoneStateListener()
                }
            }
        }
    }
    
    private fun checkNotificationPermissions() {
        // Android 13 이상에서는 POST_NOTIFICATIONS 권한 필요
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST_CODE)
            } else {
                // 권한이 이미 있으면 알림 표시
                showOngoingNotification()
            }
        } else {
            // Android 13 미만에서는 즉시 알림 표시
            showOngoingNotification()
        }
        
        // 전화 상태 리스너 설정
        checkPhonePermissionsAndSetUpListener()
    }
    
    private fun checkPhonePermissionsAndSetUpListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), PHONE_PERMISSION_REQUEST_CODE)
                return
            }
        }
        
        setupPhoneStateListener()
    }
    
    private fun setupPhoneStateListener() {
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        
        phoneStateListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                super.onCallStateChanged(state, phoneNumber)
                
                // 전화 상태 변화를 감지 (필요시 추가 로직 구현 가능)
                // 알림은 계속 유지됨
            }
        }
        
        telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // 리스너 해제
        phoneStateListener?.let { listener ->
            telephonyManager?.listen(listener, PhoneStateListener.LISTEN_NONE)
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "피싱 탐지"
            val descriptionText = "실시간 전화 탐지 알림"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun showOngoingNotification() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("피싱피싱 출동!")
            .setContentText("피싱피싱에서 실시간 전화를 탐지 중입니다.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        
        notificationManager?.notify(NOTIFICATION_ID, notification)
    }
    
    private fun hideNotification() {
        // 알림을 계속 유지하므로 제거하지 않음
        // 필요시 notificationManager?.cancel(NOTIFICATION_ID)로 제거 가능
    }
}

@Composable
fun MainScreen() {
    var showCallRecordingSetup by remember { mutableStateOf(false) }
    
    if (showCallRecordingSetup) {
        // Screen 안에서 State로 단계 관리
        CallRecordingDirectionIntroScreen(
            onNext = { showCallRecordingSetup = false },
            onPrevious = { showCallRecordingSetup = false },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        // 메인 화면 - 시작 버튼
        Greeting(
            onStartClick = { showCallRecordingSetup = true },
            modifier = Modifier.fillMaxSize()
        )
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

fun Greeting(
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "피싱피싱",
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = "실시간 피싱 탐지 앱",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 48.dp)
        )
        
        Button(
            onClick = onStartClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = "자동 통화 녹음 설정 시작",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    PhishingTheme {
        MainScreen()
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
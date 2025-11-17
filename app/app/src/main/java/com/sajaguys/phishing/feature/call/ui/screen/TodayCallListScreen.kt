package com.sajaguys.phishing.feature.call.ui.screen

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.call.ui.component.TodayCallRow
import com.sajaguys.phishing.feature.call.ui.viewmodel.TodayCallsViewModel

/**
 * 오늘 통화 내역 화면
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayCallListScreen(
    viewModel: TodayCallsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    
    // 권한 요청 Launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        android.util.Log.d("TodayCallListScreen", "권한 요청 결과: $isGranted")
        if (isGranted) {
            viewModel.refresh()
        }
    }
    
    // 화면 진입 시 권한 체크 및 요청
    LaunchedEffect(Unit) {
        android.util.Log.d("TodayCallListScreen", "화면 진입, 권한 체크 시작")
        val hasPermission = context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        
        android.util.Log.d("TodayCallListScreen", "현재 권한 상태: $hasPermission")
        
        if (!hasPermission) {
            android.util.Log.d("TodayCallListScreen", "권한 요청 시작")
            permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
        } else {
            android.util.Log.d("TodayCallListScreen", "권한 있음, 데이터 로드")
            viewModel.refresh()
        }
    }
    
    // 설정 화면으로 이동하는 Launcher
    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // 설정에서 돌아왔을 때 새로고침
        viewModel.refresh()
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "오늘의 통화",
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.date.isNotEmpty()) {
                            Text(
                                text = uiState.date,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "새로고침"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                // 로딩 중
                uiState.isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                
                // 권한 없음
                !uiState.hasPermission -> {
                    PermissionRequiredContent(
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                        },
                        onOpenSettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", it.packageName, null)
                            }
                            settingsLauncher.launch(intent)
                        }
                    )
                }
                
                // 에러
                uiState.error != null -> {
                    ErrorContent(
                        message = uiState.error ?: "알 수 없는 오류가 발생했습니다.",
                        onRetry = { viewModel.refresh() }
                    )
                }
                
                // 통화 내역 표시
                else -> {
                    if (uiState.calls.isEmpty()) {
                        EmptyContent()
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(uiState.calls) { call ->
                                TodayCallRow(call = call)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 권한 필요 안내 화면
 */
@Composable
private fun PermissionRequiredContent(
    onRequestPermission: () -> Unit,
    onOpenSettings: (android.content.Context) -> Unit
) {
    val context = LocalContext.current
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "통화 내역 읽기 권한 필요",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = "오늘의 통화 내역을 보려면\n통화 기록 읽기 권한이 필요합니다.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 24.dp)
        )
        
        Button(
            onClick = onRequestPermission,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("권한 허용")
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        TextButton(
            onClick = { onOpenSettings(context) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("설정에서 권한 허용")
        }
    }
}

/**
 * 에러 화면
 */
@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "오류 발생",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = message,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 24.dp)
        )
        
        Button(onClick = onRetry) {
            Text("다시 시도")
        }
    }
}

/**
 * 빈 목록 화면
 */
@Composable
private fun EmptyContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "오늘 통화 내역이 없습니다",
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


package com.sajaguys.phishing.feature.callrecording.ui.screen

import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sajaguys.phishing.feature.call.startCallMonitoringService

@Composable
fun CallRecordingSettingsRoute(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val requiredPermissions = remember { buildRequiredPermissions() }
    var hasPermission by remember { mutableStateOf(checkPermissions(context, requiredPermissions)) }
    val permissionsState = rememberUpdatedState(requiredPermissions)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkPermissions(context, permissionsState.value)
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(permissionsState.value)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            context.startCallMonitoringService()
        }
    }

    CallRecordingSettingsScreen(
        onBackClick = onBackClick,
        hasPermission = hasPermission,
        requiredPath = DEFAULT_RECORDING_PATH,
        onRequestPermission = {
            permissionLauncher.launch(permissionsState.value)
        },
        onStartMonitoringClick = {
            context.startCallMonitoringService()
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallRecordingSettingsScreen(
    onBackClick: () -> Unit,
    hasPermission: Boolean,
    requiredPath: String,
    onRequestPermission: () -> Unit,
    onStartMonitoringClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "통화 녹음 접근 설정") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "뒤로가기")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(text = "삼성 기기 통화 녹음은 기본 경로에 저장됩니다:")
            Text(
                text = requiredPath,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (hasPermission) {
                    "✅ 오디오/저장소 권한이 허용되었습니다."
                } else {
                    "⚠️ 오디오(또는 저장소) 권한이 필요합니다."
                }
            )

            Button(
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "권한 다시 요청")
            }

            Button(
                onClick = onStartMonitoringClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = hasPermission
            ) {
                Text(text = "통화 모니터링 서비스 시작")
            }
        }
    }
}

private fun buildRequiredPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            android.Manifest.permission.READ_MEDIA_AUDIO,
            android.Manifest.permission.READ_PHONE_STATE
        )
    } else {
        arrayOf(
            android.Manifest.permission.READ_EXTERNAL_STORAGE,
            android.Manifest.permission.READ_PHONE_STATE
        )
    }

private fun checkPermissions(context: Context, permissions: Array<String>): Boolean =
    permissions.all { permission ->
        ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

private const val DEFAULT_RECORDING_PATH = "/storage/emulated/0/Recordings/Call"

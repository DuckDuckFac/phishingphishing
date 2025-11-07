package com.sajaguys.phishing.feature.callrecording.ui.screen

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.call.CallMonitoringService
import com.sajaguys.phishing.feature.callrecording.state.CallRecordingSettingsUiState
import com.sajaguys.phishing.feature.callrecording.viewmodel.CallRecordingSettingsViewModel

@Composable
fun CallRecordingSettingsRoute(
    onBackClick: () -> Unit,
    viewModel: CallRecordingSettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            grantPersistablePermission(context, uri)
            viewModel.onFolderSelected(uri)
        }
    }

    CallRecordingSettingsScreen(
        state = state,
        onBackClick = onBackClick,
        onSelectFolderClick = { folderPickerLauncher.launch(null) },
        onClearClick = { viewModel.onClearFolder() },
        onStartMonitoringClick = {
            val intent = Intent(context, CallMonitoringService::class.java)
            context.startService(intent)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallRecordingSettingsScreen(
    state: CallRecordingSettingsUiState,
    onBackClick: () -> Unit,
    onSelectFolderClick: () -> Unit,
    onClearClick: () -> Unit,
    onStartMonitoringClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "통화 녹음 폴더 설정") },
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
            Text(text = "통화 녹음 파일이 저장되는 폴더를 선택해주세요.")
            Text(text = "예시: 내장 저장공간/Recordings/Call")

            Spacer(modifier = Modifier.height(8.dp))

            if (state.selectedFolderDisplay != null) {
                Text(
                    text = "선택된 폴더",
                    fontWeight = FontWeight.Bold
                )
                Text(text = state.selectedFolderDisplay)
            } else {
                Text(text = "아직 폴더가 선택되지 않았습니다.")
            }

            if (state.errorMessage != null) {
                Text(text = "오류: ${state.errorMessage}")
            }

            Button(
                onClick = onSelectFolderClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "폴더 선택")
            }

            Button(
                onClick = onClearClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.selectedFolderDisplay != null
            ) {
                Text(text = "선택 해제")
            }

            Button(
                onClick = onStartMonitoringClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.selectedFolderDisplay != null
            ) {
                Text(text = "통화 모니터링 서비스 시작")
            }
        }
    }
}

private fun grantPersistablePermission(context: Context, uri: Uri) {
    val contentResolver: ContentResolver = context.contentResolver
    val takeFlags = IntentFlags.READ_WRITE
    try {
        contentResolver.takePersistableUriPermission(uri, takeFlags)
    } catch (e: SecurityException) {
        // 이미 권한이 있을 경우 예외가 발생할 수 있음
    }
}

private object IntentFlags {
    val READ_WRITE: Int =
        IntentFlagsHelper.FLAG_GRANT_READ or IntentFlagsHelper.FLAG_GRANT_WRITE
}

private object IntentFlagsHelper {
    val FLAG_GRANT_READ: Int
        get() = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
    val FLAG_GRANT_WRITE: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        } else {
            0
        }
}

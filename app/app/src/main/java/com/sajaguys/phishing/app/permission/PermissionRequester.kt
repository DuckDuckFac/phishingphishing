package com.sajaguys.phishing.app.permission

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.sajaguys.phishing.platform.call.CallMonitor
import com.sajaguys.phishing.platform.permission.AppPermissionChecker

/**
 * 앱 시작 시 필요한 권한을 한 번만 요청하는 Composable
 * UI를 가지지 않으며, children을 그대로 렌더링
 */
@Composable
fun PermissionRequester(content: @Composable () -> Unit) {
    val context = LocalContext.current

    var requested by remember { mutableStateOf(false) }
    var overlayRequested by remember { mutableStateOf(false) }
    var storageRequested by remember { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissionsResult ->
            // 권한이 부여된 후 CallMonitor 시작
            if (permissionsResult[Manifest.permission.READ_PHONE_STATE] == true) {
                CallMonitor.start(context)
                android.util.Log.d("PermissionRequester", "READ_PHONE_STATE granted, CallMonitor started")
            }
        }
    )

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { /* 오버레이 권한 설정 화면에서 돌아옴 */ }
    )
    
    val storageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { 
            // MANAGE_EXTERNAL_STORAGE 권한 설정 화면에서 돌아옴
            val hasPermission = AppPermissionChecker.hasManageExternalStoragePermission(context)
            android.util.Log.d("PermissionRequester", "MANAGE_EXTERNAL_STORAGE permission: $hasPermission")
        }
    )

    LaunchedEffect(Unit) {
        val hasPhone = AppPermissionChecker.hasReadPhoneState(context)
        val hasNotif = AppPermissionChecker.hasPostNotifications(context)
        
        // 권한이 이미 있으면 CallMonitor 시작
        if (hasPhone) {
            CallMonitor.start(context)
            android.util.Log.d("PermissionRequester", "READ_PHONE_STATE already granted, CallMonitor started")
        } else if (!requested) {
            requested = true
            launcher.launch(permissions)
        }
        
        // 오버레이 권한 체크 및 요청
        if (!overlayRequested && !AppPermissionChecker.hasOverlayPermission(context)) {
            overlayRequested = true
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            overlayLauncher.launch(intent)
        }
        
        // MANAGE_EXTERNAL_STORAGE 권한 체크 및 요청 (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!storageRequested && !AppPermissionChecker.hasManageExternalStoragePermission(context)) {
                storageRequested = true
                
                try {
                    // 방법 1: 앱별 설정 화면으로 이동
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    
                    android.util.Log.d("PermissionRequester", "📱 MANAGE_EXTERNAL_STORAGE 권한 요청 시작")
                    android.util.Log.d("PermissionRequester", "   └─ Intent: ${intent.action}")
                    android.util.Log.d("PermissionRequester", "   └─ Package: ${context.packageName}")
                    
                    storageLauncher.launch(intent)
                    android.util.Log.d("PermissionRequester", "✅ 설정 화면으로 이동 성공")
                    
                } catch (e: Exception) {
                    // 방법 2: 실패 시 일반 저장소 설정 화면으로 이동
                    android.util.Log.e("PermissionRequester", "❌ 앱별 설정 화면 이동 실패, 대체 방법 시도", e)
                    
                    try {
                        val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        storageLauncher.launch(fallbackIntent)
                        android.util.Log.d("PermissionRequester", "✅ 일반 저장소 설정 화면으로 이동")
                    } catch (e2: Exception) {
                        android.util.Log.e("PermissionRequester", "❌ 모든 권한 요청 방법 실패", e2)
                    }
                }
            }
        }
    }

    content()
}



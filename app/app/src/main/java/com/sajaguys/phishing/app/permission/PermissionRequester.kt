package com.sajaguys.phishing.app.permission

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.sajaguys.phishing.platform.permission.AppPermissionChecker

/**
 * 앱 시작 시 필요한 권한을 한 번만 요청하는 Composable
 * UI를 가지지 않으며, children을 그대로 렌더링
 */
@Composable
fun PermissionRequester(content: @Composable () -> Unit) {
    val context = LocalContext.current

    var requested by remember { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { /* no-op; NotificationsInitializer가 권한 반영 상태에서 동작 */ }
    )

    LaunchedEffect(Unit) {
        val hasPhone = AppPermissionChecker.hasReadPhoneState(context)
        val hasNotif = AppPermissionChecker.hasPostNotifications(context)
        if (!requested && (!hasPhone || !hasNotif)) {
            requested = true
            launcher.launch(permissions)
        }
    }

    content()
}



package com.sajaguys.phishing.platform.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * 권한 체크 전용 유틸 (UI 비포함)
 */
object AppPermissionChecker {
    fun hasReadPhoneState(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    fun needsPostNotifications(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasPostNotifications(context: Context): Boolean =
        if (!needsPostNotifications()) true else
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    
    /**
     * 오버레이 권한 체크
     */
    fun hasOverlayPermission(context: Context): Boolean =
        Settings.canDrawOverlays(context)
}



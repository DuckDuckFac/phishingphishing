package com.sajaguys.phishing.platform.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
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
    
    /**
     * 외부 저장소 읽기 권한 체크
     * Android 13+: READ_MEDIA_AUDIO
     * Android 11-12: READ_EXTERNAL_STORAGE
     * Android 10 이하: READ_EXTERNAL_STORAGE
     */
    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            // Android 12 이하
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    /**
     * 모든 파일 접근 권한 체크 (MANAGE_EXTERNAL_STORAGE)
     * Android 11+ (API 30+)에서 필요
     * 통화 녹음 파일에 직접 접근하기 위해 필요
     */
    fun hasManageExternalStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            // Android 10 이하는 READ_EXTERNAL_STORAGE만 있으면 됨
            hasStoragePermission(context)
        }
    }
}



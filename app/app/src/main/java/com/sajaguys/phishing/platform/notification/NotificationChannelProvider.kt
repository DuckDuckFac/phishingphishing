package com.sajaguys.phishing.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * 알림 채널을 생성하고 관리하는 클래스
 */
class NotificationChannelProvider(private val context: Context) {
    
    companion object {
        const val CHANNEL_ID = "phishing_alert_high" // 새 채널로 중요도 재설정
        private const val CHANNEL_NAME = "피싱 탐지 경보"
        private const val CHANNEL_DESCRIPTION = "실시간 전화 탐지 및 경보 알림"
    }
    
    /**
     * Android O 이상에서 알림 채널 생성
     */
    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            
            val notificationManager = ContextCompat.getSystemService(
                context,
                NotificationManager::class.java
            )
            
            notificationManager?.createNotificationChannel(channel)
        }
    }
}

